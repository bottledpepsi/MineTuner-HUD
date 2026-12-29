package bottled.minetuner.sample;

import bottled.minetuner.MineTunerMod;
import bottled.minetuner.config.MineTunerConfig;
import bottled.minetuner.core.GpuCardMatcher;
import bottled.minetuner.core.GpuReading;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Optional, opt-in bridge to LibreHardwareMonitor's (LHM) built-in "Remote Web
 * Server" plugin (default {@code http://localhost:8085/data.json}), which exposes
 * live GPU/VRAM sensor readings as JSON. Polls on its own daemon thread so a slow
 * or hung request never blocks the render thread.
 */
public final class HardwareSensorPoller {

    /**
     * Hard ceiling on how much of a /data.json response body will be buffered.
     * LHM's real tree is a few hundred KB at worst; the cap only exists to bound
     * the damage of pointing hardwareSensorBaseUrl at something huge.
     */
    static final int MAX_RESPONSE_BYTES = 8 * 1024 * 1024;
    /**
     * Conservative default cadence for hardware sensors.
     */
    private static final long POLL_INTERVAL_MS_DEFAULT = 1500;
    /**
     * Conservative default per-request timeout.
     */
    private static final Duration REQUEST_TIMEOUT_DEFAULT = Duration.ofMillis(300);
    /** Time allowed for the body, on top of the request timeout. */
    private static final long BODY_GRACE_MS = 1000;
    private static volatile HardwareSensorPoller RUNNING;
    private final Thread thread;
    private final String baseUrl;
    private HttpRequest lastRequest;
    /**
     * Snapshot of the request timeout in effect when this poller (and its
     * underlying HttpClient) was constructed — see {@link #reconcileWithConfig}
     * for why a config change to the timeout requires a fresh poller instance
     * rather than being read live like the poll interval is.
     */
    private final HttpClient client;
    private volatile boolean stopRequested = false;
    private boolean warnedThisOutage = false;

    private HardwareSensorPoller(String baseUrl, Duration connectTimeout) {
        this.baseUrl = baseUrl;
        this.client = HttpClient.newBuilder()
                .connectTimeout(connectTimeout)
                .build();
        this.thread = new Thread(this::runLoop, "minetuner-hardware-sensor-poller");
        this.thread.setDaemon(true); // never keep the JVM alive on its own.
    }

    /**
     * Starts the poller if the config uses LibreHardwareMonitor and it isn't
     * already running (a no-op call if either condition isn't met, so callers
     * don't need to check state themselves before calling this).
     */
    public static synchronized void startIfEnabled() {
        MineTunerConfig cfg = MineTunerConfig.getInstance();
        if (!cfg.usesLhm()) return;
        if (RUNNING != null) return;
        HardwareSensorPoller poller = new HardwareSensorPoller(
                normalizeBaseUrl(cfg.hardwareSensorBaseUrl), requestTimeout(cfg));
        RUNNING = poller;
        poller.thread.start();
    }

    /**
     * Stops the background thread, if running.
     */
    public static synchronized void stop() {
        if (RUNNING == null) return;
        HardwareSensorPoller stopping = RUNNING;
        RUNNING = null;
        stopping.stopRequested = true;
        stopping.thread.interrupt();
        // No join, as this runs on the render thread. publish() ignores a poller
        // that is no longer RUNNING, so a slow one can't overwrite a newer one.
    }

    /**
     * Call after saving a config change to {@code hardwareSensorsEnabled},
     * {@code gpuSource}, {@code hardwareSensorBaseUrl}, or {@code hardwareSensorRequestTimeoutMs} —
     * starts, stops, or restarts the poller as needed to pick up the new settings.
     */
    public static synchronized void reconcileWithConfig() {
        MineTunerConfig cfg = MineTunerConfig.getInstance();
        if (!cfg.usesLhm()) {
            stop();
            GpuSensors.offerLhm(null);
            return;
        }
        String normalized = normalizeBaseUrl(cfg.hardwareSensorBaseUrl);
        Duration expectedTimeout = requestTimeout(cfg);
        if (RUNNING == null) {
            startIfEnabled();
        } else if (!RUNNING.baseUrl.equals(normalized)
                || RUNNING.client.connectTimeout().map(t -> !t.equals(expectedTimeout)).orElse(true)) {
            // Either the base URL moved, or the connect timeout baked into
            // the running poller's HttpClient no longer matches config. The
            // simplest correct fix for the latter is a clean restart rather
            // than trying to swap the HttpClient out from under the thread.
            stop();
            startIfEnabled();
        }
    }

    /** The one timeout for connecting and for requests. */
    private static Duration requestTimeout(MineTunerConfig cfg) {
        int ms = cfg.hardwareSensorRequestTimeoutMs;
        return ms > 0 ? Duration.ofMillis(Math.max(50, ms)) : REQUEST_TIMEOUT_DEFAULT;
    }

    private static String normalizeBaseUrl(String raw) {
        String url = (raw == null || raw.isBlank()) ? "http://localhost:8085" : raw.trim();
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    private static String getString(JsonObject obj, String key) {
        JsonElement el = obj.get(key);
        return (el != null && el.isJsonPrimitive()) ? el.getAsString() : null;
    }

    /**
     * SensorId looks like { /gpu-nvidia/0/temperature/0}. Package-private for HardwareSensorParserTest.
     */
    static String sensorTypeFromId(String sensorId) {
        if (sensorId == null || sensorId.isEmpty()) return null;
        int end = sensorId.length();
        while (end > 0 && sensorId.charAt(end - 1) == '/') end--;
        // Expect at least ./<type>/<index>.
        int last = sensorId.lastIndexOf('/', end - 1);
        if (last < 0) return null;
        return sensorId.substring(sensorId.lastIndexOf('/', last - 1) + 1, last);
    }

    /**
     * LHM formats Value as e.g. "45.2 °C" or "1234 MHz" — a leading number (optionally
     * with a comma as the decimal separator, per some locales) followed by a unit
     * suffix this method ignores, returning just the numeric part.
     * Package-private for HardwareSensorParserTest.
     */
    static Double parseLeadingNumber(String raw) {
        if (raw == null) return null;
        String trimmed = raw.trim();
        int i = 0;
        int len = trimmed.length();
        StringBuilder num = new StringBuilder();
        if (i < len && (trimmed.charAt(i) == '-' || trimmed.charAt(i) == '+')) {
            num.append(trimmed.charAt(i));
            i++;
        }
        boolean sawDigit = false;
        while (i < len && (Character.isDigit(trimmed.charAt(i)) || trimmed.charAt(i) == '.' || trimmed.charAt(i) == ',')) {
            char c = trimmed.charAt(i);
            if (Character.isDigit(c)) sawDigit = true;
            // Normalize a comma decimal separator to '.'; a comma as a thousands
            // separator isn't a concern here since LHM's sensor values are always
            // small (temperatures, clock speeds, percentages) and never need grouping.
            num.append(c == ',' ? '.' : c);
            i++;
        }
        if (!sawDigit) return null;
        try {
            return Double.parseDouble(num.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Collects a body in memory, but completes with null once more than
     * {@code maxBytes} have been received — bounds what a misconfigured base URL can
     * make the poller buffer. Package-private for HardwareSensorPollerLiveTest.
     */
    static final class CappedBody implements HttpResponse.BodySubscriber<byte[]> {
        private final int maxBytes;
        private final ByteArrayOutputStream out = new ByteArrayOutputStream();
        private final CompletableFuture<byte[]> body = new CompletableFuture<>();
        private Flow.Subscription subscription;

        CappedBody(int maxBytes) {
            this.maxBytes = maxBytes;
        }

        @Override
        public CompletionStage<byte[]> getBody() {
            return body;
        }

        @Override
        public void onSubscribe(Flow.Subscription s) {
            subscription = s;
            s.request(Long.MAX_VALUE);
        }

        @Override
        public void onNext(List<ByteBuffer> buffers) {
            for (ByteBuffer buffer : buffers) {
                if (body.isDone()) return;
                if (out.size() + buffer.remaining() > maxBytes) {
                    subscription.cancel();
                    body.complete(null);
                    return;
                }
                byte[] chunk = new byte[buffer.remaining()];
                buffer.get(chunk);
                out.write(chunk, 0, chunk.length);
            }
        }

        @Override
        public void onError(Throwable failure) {
            body.completeExceptionally(failure);
        }

        @Override
        public void onComplete() {
            body.complete(out.toByteArray());
        }
    }

    private void runLoop() {
        try {
            pollUntilStopped();
        } finally {
            client.shutdownNow(); // each restart makes a new client with its own threads
        }
    }

    private void pollUntilStopped() {
        while (!stopRequested) {
            try {
                if (GpuSensors.wanted()) pollOnce();
                else publish(null);
            } catch (Throwable t) {
                // Belt-and-suspenders: pollOnce() already catches every failure mode
                // it knows how to (see its own catch blocks above), but this loop must
                // survive literally anything — including an Error subtype, or a bug in
                // code pollOnce() doesn't wrap in its own try — so one bad response
                // never silently kills the thread and leaves stats stuck at their
                // last value forever.
                logOutageOnce("unexpected error: " + t);
                publish(null);
            }
            if (stopRequested) return;
            try {
                // Read live every cycle (not cached at thread-start) so a
                // settings change to hardwareSensorPollIntervalMs takes
                // effect on the very next sleep, no poller restart needed —
                // unlike the request timeout below, which is baked into the
                // HttpClient at construction (see reconcileWithConfig).
                long intervalMs = MineTunerConfig.getInstance().hardwareSensorPollIntervalMs;
                Thread.sleep(intervalMs > 0 ? intervalMs : POLL_INTERVAL_MS_DEFAULT);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return; // stop() interrupts us to exit promptly.
            }
        }
    }

    /** The same request every poll, rebuilt only if the timeout setting changes. Poller thread only. */
    private HttpRequest request(Duration timeout) {
        if (lastRequest == null || !timeout.equals(lastRequest.timeout().orElse(null))) {
            lastRequest = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/data.json"))
                    .timeout(timeout)
                    .GET()
                    .build();
        }
        return lastRequest;
    }

    private void pollOnce() {
        HttpRequest request;
        Duration requestTimeout = requestTimeout(MineTunerConfig.getInstance());
        try {
            request = request(requestTimeout);
        } catch (IllegalArgumentException badUrl) {
            // Malformed base URL from the config file. Caught separately (rather
            // than falling through to the generic network-failure catch below) so
            // this specific outage gets a "invalid base URL" message instead of a
            // vague "could not reach" one, even though the end result — logging
            // the outage once and marking sensors unavailable — is the same either way.
            logOutageOnce("invalid base URL \"" + baseUrl + "\": " + badUrl.getMessage());
            publish(null);
            return;
        }

        // The request timeout only covers the wait for headers, so the whole exchange
        // gets its own deadline: a stalled body must not hang the poller.
        CompletableFuture<HttpResponse<byte[]>> pending = client.sendAsync(request,
                info -> new CappedBody(MAX_RESPONSE_BYTES));
        HttpResponse<byte[]> response;
        try {
            response = pending.get(requestTimeout.toMillis() + BODY_GRACE_MS, TimeUnit.MILLISECONDS);
        } catch (InterruptedException interrupted) {
            // stop() interrupts us to exit promptly; that isn't an outage.
            pending.cancel(true);
            Thread.currentThread().interrupt();
            return;
        } catch (ExecutionException | TimeoutException failure) {
            pending.cancel(true);
            logOutageOnce("could not reach " + baseUrl + ": " + failure);
            publish(null);
            return;
        }

        if (response.statusCode() != 200) {
            logOutageOnce("unexpected HTTP " + response.statusCode() + " from " + baseUrl);
            publish(null);
            return;
        }
        byte[] body = response.body();
        if (body == null) {
            logOutageOnce("data.json from " + baseUrl + " exceeded " + MAX_RESPONSE_BYTES
                    + " bytes; ignoring it (check hardwareSensorBaseUrl)");
            publish(null);
            return;
        }

        JsonObject root;
        try {
            root = JsonParser.parseReader(new InputStreamReader(new ByteArrayInputStream(body),
                    StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (Exception parseFailure) {
            // Malformed/unexpected JSON shape — e.g. LHM returned an HTML error
            // page instead of JSON, or a future LHM version has since
            // changed the tree format.
            logOutageOnce("could not parse data.json: " + parseFailure);
            publish(null);
            return;
        }

        publish(extractReadings(root));
        warnedThisOutage = false; // recovered.
    }

    /** Null clears only LHM's share; see {@link GpuSensors}. */
    private void publish(GpuReading reading) {
        synchronized (HardwareSensorPoller.class) {
            if (RUNNING == this) GpuSensors.offerLhm(reading);
        }
    }

    /**
     * Logs only the first failure of a new outage, not every 1.5s.
     */
    private void logOutageOnce(String message) {
        if (warnedThisOutage) return;
        warnedThisOutage = true;
        MineTunerMod.LOGGER.warn("LibreHardwareMonitor poller: {} — its values will be unavailable "
                + "until this recovers.", message);
    }

    /**
     * LHM's tree is a node with a "Children" array, recursively, down to the leaves:
     * hardware, then sensor kind, then sensor. One breadth-first walk collects the
     * sensors per piece of hardware, so readings from two cards are never mixed, and
     * then one card is picked the same way the OSHI source picks it. The walk is
     * iterative and capped at MAX_NODES so a huge tree can't stall a poll.
     */
    private GpuReading extractReadings(JsonObject root) {
        final int MAX_NODES = 20_000;
        Deque<Node> queue = new ArrayDeque<>();
        queue.add(new Node(root, null, null));
        int visited = 0;
        // Keyed by the SensorId without "/<type>/<index>", e.g. "/gpu-nvidia/0".
        Map<String, Gpu> gpus = new LinkedHashMap<>();

        while (!queue.isEmpty() && visited < MAX_NODES) {
            Node entry = queue.poll();
            JsonObject node = entry.json();
            visited++;

            JsonElement sensorIdEl = node.get("SensorId");
            if (sensorIdEl != null && sensorIdEl.isJsonPrimitive()) {
                String id = sensorIdEl.getAsString();
                String type = sensorTypeFromId(id);
                String text = getString(node, "Text");
                if (type != null && text != null && isReadType(type)) {
                    int slot = slot(type, text.toLowerCase(Locale.ROOT));
                    Double value = slot < 0 ? null : parseLeadingNumber(getString(node, "Value"));
                    if (value != null) {
                        String hardware = id.substring(0, Math.max(0, id.lastIndexOf('/', id.lastIndexOf('/') - 1)));
                        Gpu gpu = gpus.computeIfAbsent(hardware, k -> new Gpu(
                                entry.grandparent() == null ? k : entry.grandparent(), k));
                        if (gpu.values[slot] < 0) gpu.values[slot] = value;
                    }
                }
            }

            JsonElement childrenEl = node.get("Children");
            if (childrenEl != null && childrenEl.isJsonArray()) {
                String name = getString(node, "Text");
                for (JsonElement child : childrenEl.getAsJsonArray()) {
                    if (child.isJsonObject()) queue.add(new Node(child.getAsJsonObject(), name, entry.parent()));
                }
            }
        }

        if (gpus.isEmpty()) return GpuReading.NONE;
        List<Gpu> found = new ArrayList<>(gpus.values());
        List<GpuCardMatcher.Card> cards = found.stream()
                .map(g -> new GpuCardMatcher.Card(g.name, g.id)).toList();
        int index = GpuCardMatcher.pick(GpuSensors.renderer(), GpuSensors.rendererVendor(), cards,
                MineTunerConfig.getInstance().gpuName);
        if (index < 0) return GpuReading.NONE;
        double[] v = found.get(index).values;
        return new GpuReading(v[0], v[1], v[2], v[3], v[4]);
    }

    /** Where a sensor goes in a reading, or -1 if it isn't one MineTuner shows. */
    /** Whether {@link #slot} has any use for sensors of this type. */
    private static boolean isReadType(String type) {
        return type.equalsIgnoreCase("temperature") || type.equalsIgnoreCase("clock")
                || type.equalsIgnoreCase("load") || type.equalsIgnoreCase("smalldata");
    }

    private static int slot(String type, String text) {
        if (text.contains("gpu core")) {
            if (type.equalsIgnoreCase("temperature")) return 0;
            if (type.equalsIgnoreCase("clock")) return 1;
            if (type.equalsIgnoreCase("load")) return 2;
        }
        if (type.equalsIgnoreCase("smalldata")) {
            if (text.contains("gpu memory used")) return 3;
            if (text.contains("gpu memory total")) return 4;
        }
        return -1;
    }

    private record Node(JsonObject json, String parent, String grandparent) {
    }

    private static final class Gpu {
        final String name, id;
        final double[] values = {-1, -1, -1, -1, -1};

        Gpu(String name, String id) {
            this.name = name;
            this.id = id;
        }
    }
}
