import type { Metadata } from 'next';
import Link from 'next/link';
import {
  DocsCallout,
  DocsCodeBlock,
  DocsHeader,
  DocsInlineCode,
  DocsSection,
  DocsTable,
} from '@/components/DocsPrimitives';

export const metadata: Metadata = {
  title: 'Documentation | MineTuner HUD',
  description: 'Technical documentation and guides for MineTuner HUD.',
};

const REPO_LAYOUT = `src/
  main/java/bottled/minetuner/
    MineTunerMod.java          Logger entry point. Server environment does nothing.
    core/                      Pure math helpers with no Minecraft imports.
  client/java/bottled/minetuner/
    MineTunerClient.java       Keybinds, HUD attach, command registration, tick hook.
    MineTunerDataHolder.java   Latest sampled values and ring buffers.
    benchmark/                 BenchmarkSession start, stop, capture, and CSV/text export.
    sample/                    StatSource, Cadence, SamplingDriver, SourceRegistry, HardwareSensorPoller.
    stat/                      StatDefinition, StatRegistry, and 52 stat implementations.
    hud/                       MineTunerRenderer, LineBuilder, LineCache, GraphRenderer, TemplateEngine.
    gui/                       MineTunerGuiScreen, BenchmarkGuiScreen, and editor panels.
    config/                    MineTunerConfig model, atomic save/load, and Cloth Config screen.
    command/                   MineTunerCommand for /minetuner subcommands.
    mixin/                     ClientPacketListenerMixin for server tick rate packets.
  test/java/bottled/minetuner/ JUnit 5 tests for core math, config, parsing, and sampling.`;

export default function DocsIndexPage() {
  return (
    <>
      <DocsHeader
        title="MineTuner HUD documentation"
        summary="MineTuner HUD is a client-side Fabric mod for Minecraft 26.3 and newer. It replaces the F3 screen with movable stat lists, themes, template lines, and frame benchmarks."
      />

      <DocsSection title="What is in these docs">
        <DocsTable
          headers={['Page', 'Contents']}
          rows={[
            [
              <Link key="usage" href="/docs/usage" className="font-medium text-accent hover:underline">
                Usage
              </Link>,
              'Controls, list themes, overlay toggle, config screen, template mode, and benchmark runs.',
            ],
            [
              <Link key="stats" href="/docs/stats" className="font-medium text-accent hover:underline">
                Stats
              </Link>,
              'All 52 registered stats with their template tokens, decimal support, graph support, and threshold defaults.',
            ],
            [
              <Link key="template" href="/docs/template" className="font-medium text-accent hover:underline">
                Template mode
              </Link>,
              'Exact parser grammar, modifiers, escaping rules, error handling, and line caching.',
            ],
            [
              <Link key="config" href="/docs/config" className="font-medium text-accent hover:underline">
                Config schema
              </Link>,
              'Every field, type, and default in minetuner.json, plus graph and threshold objects.',
            ],
            [
              <Link key="sensors" href="/docs/sensors" className="font-medium text-accent hover:underline">
                Hardware sensors
              </Link>,
              'Setup and behavior of the optional LibreHardwareMonitor GPU and VRAM poller.',
            ],
            [
              <Link key="architecture" href="/docs/architecture" className="font-medium text-accent hover:underline">
                Architecture
              </Link>,
              'Source sets, demand-gated sampling, stat registry, render pipeline, config writes, and the mixin.',
            ],
            [
              <Link key="building" href="/docs/building" className="font-medium text-accent hover:underline">
                Building
              </Link>,
              'Local Gradle build, JDK 25 toolchain, pinned versions in gradle.properties, and CI jobs.',
            ],
          ]}
        />
      </DocsSection>

      <DocsSection title="Current versions">
        <p>
          Version 1.5.0 targets Minecraft <DocsInlineCode>26.4.1</DocsInlineCode> in{' '}
          <DocsInlineCode>gradle.properties</DocsInlineCode>. The declared minimum in{' '}
          <DocsInlineCode>fabric.mod.json</DocsInlineCode> is Minecraft{' '}
          <DocsInlineCode>&gt;=26.3</DocsInlineCode>, Fabric Loader{' '}
          <DocsInlineCode>&gt;=0.19.5</DocsInlineCode>, Java{' '}
          <DocsInlineCode>&gt;=25</DocsInlineCode>, Fabric API, and Cloth Config{' '}
          <DocsInlineCode>&gt;=26.3.158</DocsInlineCode>. ModMenu is optional.
        </p>
        <DocsCallout>
          These pages are verified against the repository source code. If a page disagrees with the
          code, the code is the source of truth.
        </DocsCallout>
      </DocsSection>

      <DocsSection title="Source layout">
        <DocsCodeBlock code={REPO_LAYOUT} caption="MineTuner-HUD/src/" />
        <p>
          Read{' '}
          <Link href="/docs/architecture" className="text-accent hover:underline">
            Architecture
          </Link>{' '}
          for how data moves between these packages.
        </p>
      </DocsSection>
    </>
  );
}
