import type { Metadata } from 'next';
import Link from 'next/link';
import {
  DocsCallout,
  DocsCodeBlock,
  DocsHeader,
  DocsInlineCode,
  DocsSection,
} from '@/components/DocsPrimitives';

export const metadata: Metadata = {
  title: 'Architecture | MineTuner HUD',
  description: 'Dataflow, source sets, sampling, registry, rendering, config writes, and mixin design.',
};

const RENDER_FLOW = `LineCache.getCachedLines(listCfg)
  standard mode: LineBuilder builds ColoredRun rows in statOrder
  template mode: TemplateEngine.getParsedLines() then renderRuns()
MineTunerRenderer.drawRows() draws TEXT and GRAPH rows
GraphRenderer.drawGraph() draws sparklines`;

const MIXIN_CODE = `@Inject(method = "handleTickingState", at = @At("TAIL"))
private void minetuner$onTickingState(
    ClientboundTickingStatePacket packet,
    CallbackInfo ci
) {
    MineTunerDataHolder.tickRate = packet.tickRate();
}`;

export default function ArchitectureDocsPage() {
  return (
    <>
      <DocsHeader
        title="Architecture"
        summary="How MineTuner HUD samples data, renders HUD lists, stores configuration, and stays isolated from server code."
      />

      <DocsSection id="sourcesets" title="Source sets">
        <p>
          The Gradle build enables Loom <DocsInlineCode>splitEnvironmentSourceSets()</DocsInlineCode>
          . Pure math helpers and the logger live in <DocsInlineCode>src/main</DocsInlineCode> with
          zero Minecraft imports so JUnit 5 tests can run them without launching the game. All
          rendering, GUI panels, config screens, and sampling code live in{' '}
          <DocsInlineCode>src/client</DocsInlineCode>.
        </p>
        <p>
          <DocsInlineCode>fabric.mod.json</DocsInlineCode> sets{' '}
          <DocsInlineCode>&quot;environment&quot;: &quot;client&quot;</DocsInlineCode>, so Fabric
          loads the mod only on clients.
        </p>
      </DocsSection>

      <DocsSection id="sampling" title="Demand-gated sampling">
        <p>
          <DocsInlineCode>SamplingDriver</DocsInlineCode> drives 13 registered{' '}
          <DocsInlineCode>StatSource</DocsInlineCode> implementations in{' '}
          <DocsInlineCode>SourceRegistry</DocsInlineCode>. Sampling runs on client ticks while
          connected to a world or server, never inside the render loop.
        </p>
        <p>
          Before running a source, <DocsInlineCode>DemandTracker</DocsInlineCode> checks which stats
          are requested by visible HUD lists, template tokens, or an active benchmark. Sources that
          nothing needs are skipped. Slow metrics and percentile lows use a throttled cadence spaced
          at least 500 ms apart (<DocsInlineCode>THROTTLE_NANOS = 500_000_000L</DocsInlineCode>).
        </p>
        <p>
          Two values arrive by event push instead of tick polling. Server tick rate arrives from{' '}
          <DocsInlineCode>ClientPacketListenerMixin</DocsInlineCode>. GPU and VRAM readings arrive
          from <DocsInlineCode>HardwareSensorPoller</DocsInlineCode> on its background thread.
        </p>
      </DocsSection>

      <DocsSection id="registry" title="Stat registry">
        <p>
          Each stat implements <DocsInlineCode>StatDefinition</DocsInlineCode> in its own file under{' '}
          <DocsInlineCode>stat/stats/</DocsInlineCode>. Formatting, decimal support, graph support,
          and threshold colors all live on that class. <DocsInlineCode>StatRegistry</DocsInlineCode>{' '}
          registers all 52 implementations by hand into two maps: one keyed by{' '}
          <DocsInlineCode>MineTunerConfig.Stat</DocsInlineCode> and one keyed by lowercase template
          token.
        </p>
        <p>
          Registering a duplicate key or token throws an{' '}
          <DocsInlineCode>IllegalStateException</DocsInlineCode> immediately so copy-paste bugs
          cannot shadow an existing stat.
        </p>
        <DocsCallout>
          Most methods on <DocsInlineCode>StatDefinition</DocsInlineCode> default to false, zero, or
          identity. A plain-text stat such as <DocsInlineCode>EntitiesStat</DocsInlineCode>{' '}
          overrides only a few methods.
        </DocsCallout>
      </DocsSection>

      <DocsSection id="render" title="Render pipeline">
        <DocsCodeBlock code={RENDER_FLOW} caption="Per-frame HUD render flow" />
        <p>
          <DocsInlineCode>MineTunerClient</DocsInlineCode> attaches{' '}
          <DocsInlineCode>MineTunerRenderer</DocsInlineCode> through Fabric API{' '}
          <DocsInlineCode>HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT, ...)</DocsInlineCode>
          . Using this ordered slot prevents conflicts with other HUD mods.
        </p>
        <p>
          Per-list scaling applies a pose matrix transform when{' '}
          <DocsInlineCode>textScale</DocsInlineCode> differs from 1.0 instead of scaling each draw
          coordinate individually. Rendering exits early when{' '}
          <DocsInlineCode>overlayEnabled</DocsInlineCode> is false, when the vanilla F3 screen is
          open, when disconnected, or while <DocsInlineCode>MineTunerGuiScreen</DocsInlineCode> is
          open so the live overlay does not double-draw beneath the editor preview.
        </p>
      </DocsSection>

      <DocsSection id="config-lifecycle" title="Config lifecycle">
        <p>
          On load, a missing <DocsInlineCode>minetuner.json</DocsInlineCode> creates default
          settings with one empty list and writes them to disk. If an existing file parses,
          MineTuner HUD clamps GUI tuning bounds, migrates legacy{' '}
          <DocsInlineCode>anchorDx</DocsInlineCode> and <DocsInlineCode>anchorDy</DocsInlineCode>{' '}
          offsets, and backfills missing map keys. If parsing fails, it copies the broken file to{' '}
          <DocsInlineCode>minetuner.json.bak-&lt;timestamp&gt;</DocsInlineCode> and loads defaults.
        </p>
        <p>
          Saves run through <DocsInlineCode>requestSave()</DocsInlineCode> with a 1000 ms debounce
          flushed on client ticks via <DocsInlineCode>tickSave()</DocsInlineCode>. Screen close,
          disconnect, and shutdown call <DocsInlineCode>flushSave()</DocsInlineCode> immediately.
          Each write goes to <DocsInlineCode>minetuner.json.tmp</DocsInlineCode> and replaces the
          target with an atomic move, falling back to a non-atomic replace when the filesystem
          rejects atomic moves.
        </p>
      </DocsSection>

      <DocsSection id="mixin" title="Client mixin">
        <p>
          <DocsInlineCode>ClientPacketListenerMixin</DocsInlineCode> is the only mixin in the mod.
          It listens to <DocsInlineCode>handleTickingState</DocsInlineCode> so TPS stays accurate on
          remote multiplayer servers without server-side polling.
        </p>
        <DocsCodeBlock code={MIXIN_CODE} caption="mixin/ClientPacketListenerMixin.java" />
      </DocsSection>

      <DocsSection id="adding-a-stat" title="Adding a stat">
        <ol className="list-decimal space-y-2 pl-5">
          <li>Add an enum constant to <DocsInlineCode>MineTunerConfig.Stat</DocsInlineCode>.</li>
          <li>
            Implement <DocsInlineCode>StatDefinition</DocsInlineCode> in{' '}
            <DocsInlineCode>stat/stats/</DocsInlineCode>. Copy{' '}
            <DocsInlineCode>EntitiesStat</DocsInlineCode> for plain text or{' '}
            <DocsInlineCode>PingStat</DocsInlineCode> for graph and threshold support.
          </li>
          <li>Register the new instance inside <DocsInlineCode>StatRegistry</DocsInlineCode>.</li>
          <li>Add language keys to <DocsInlineCode>en_us.json</DocsInlineCode>.</li>
          <li>
            Add sampling code to a <DocsInlineCode>StatSource</DocsInlineCode> in{' '}
            <DocsInlineCode>sample/sources/</DocsInlineCode> if it reads live game or JVM state.
          </li>
          <li>
            Add its entry to the{' '}
            <Link href="/docs/stats" className="text-accent hover:underline">
              Stats
            </Link>{' '}
            table.
          </li>
        </ol>
      </DocsSection>
    </>
  );
}
