package bottled.minetuner.config;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Keeps share codes short: a list is sent as its differences from a brand-new one. */
final class ShareDiff {

    private static final String ORDER = "statOrder", MOVES = "moves";

    private ShareDiff() {
    }

    static JsonObject diff(JsonObject defaults, JsonObject actual) {
        JsonObject out = changes(defaults, actual);
        List<String> from = names(defaults.get(ORDER)), to = names(actual.get(ORDER));
        // Reordering a few of 50-odd stats should cost a few entries, not the whole list.
        if (out.has(ORDER) && from.size() == to.size() && new HashSet<>(from).equals(new HashSet<>(to))) {
            out.remove(ORDER);
            Set<String> stay = longestInOrder(from, to);
            JsonArray moves = new JsonArray();
            for (int i = 0; i < to.size(); i++) {
                if (stay.contains(to.get(i))) continue;
                JsonArray move = new JsonArray();
                move.add(to.get(i));
                move.add(i);
                moves.add(move);
            }
            out.add(MOVES, moves);
        }
        return out;
    }

    /** The full list again. Throws an unchecked exception on a patch that doesn't fit. */
    static JsonObject apply(JsonObject defaults, JsonObject patch) {
        JsonObject out = merge(defaults, patch);
        JsonElement moves = out.remove(MOVES);
        if (moves != null) {
            List<String> order = names(out.get(ORDER));
            for (JsonElement move : moves.getAsJsonArray()) order.remove(move.getAsJsonArray().get(0).getAsString());
            // Ascending target positions, as written, so each lands where it was.
            for (JsonElement move : moves.getAsJsonArray()) {
                JsonArray pair = move.getAsJsonArray();
                int at = Math.max(0, Math.min(order.size(), pair.get(1).getAsInt()));
                order.add(at, pair.get(0).getAsString());
            }
            JsonArray array = new JsonArray();
            order.forEach(array::add);
            out.add(ORDER, array);
        }
        return out;
    }

    private static JsonObject changes(JsonObject defaults, JsonObject actual) {
        JsonObject out = new JsonObject();
        for (var entry : actual.entrySet()) {
            JsonElement was = defaults.get(entry.getKey()), now = entry.getValue();
            if (was != null && was.isJsonObject() && now.isJsonObject()) {
                JsonObject inner = changes(was.getAsJsonObject(), now.getAsJsonObject());
                if (inner.size() > 0) out.add(entry.getKey(), inner);
            } else if (!now.equals(was)) {
                out.add(entry.getKey(), now);
            }
        }
        return out;
    }

    private static JsonObject merge(JsonObject defaults, JsonObject patch) {
        JsonObject out = defaults.deepCopy();
        for (var entry : patch.entrySet()) {
            JsonElement was = out.get(entry.getKey()), now = entry.getValue();
            out.add(entry.getKey(), was != null && was.isJsonObject() && now.isJsonObject()
                    ? merge(was.getAsJsonObject(), now.getAsJsonObject()) : now);
        }
        return out;
    }

    private static List<String> names(JsonElement array) {
        List<String> out = new ArrayList<>();
        if (array != null && array.isJsonArray()) {
            for (JsonElement e : array.getAsJsonArray()) out.add(e.getAsString());
        }
        return out;
    }

    /** The most names that already stand in the right relative order (longest increasing subsequence). */
    private static Set<String> longestInOrder(List<String> from, List<String> to) {
        int n = to.size();
        int[] rank = new int[n], length = new int[n], previous = new int[n];
        int best = -1;
        for (int i = 0; i < n; i++) {
            rank[i] = from.indexOf(to.get(i));
            length[i] = 1;
            previous[i] = -1;
            for (int j = 0; j < i; j++) {
                if (rank[j] < rank[i] && length[j] >= length[i]) {
                    length[i] = length[j] + 1;
                    previous[i] = j;
                }
            }
            if (best < 0 || length[i] > length[best]) best = i;
        }
        Set<String> out = new HashSet<>();
        for (int i = best; i >= 0; i = previous[i]) out.add(to.get(i));
        return out;
    }
}
