import type { Metadata } from 'next';
import Link from 'next/link';
import {
  DocsCodeBlock,
  DocsHeader,
  DocsInlineCode,
  DocsSection,
  DocsTable,
} from '@/components/DocsPrimitives';

export const metadata: Metadata = {
  title: 'Usage | MineTuner HUD',
  description: 'Controls, themes, config screen, template mode, and benchmark mode for MineTuner HUD.',
};

export default function UsageDocsPage() {
  return (
    <>
      <DocsHeader
        title="Usage"
        summary="How to edit HUD lists, apply themes, write template lines, toggle the overlay, and run performance benchmarks in Minecraft."
      />

      <DocsSection id="editor" title="Editing the HUD">
        <p>
          Press <DocsInlineCode>H</DocsInlineCode> in a world, or run{' '}
          <DocsInlineCode>/minetuner gui</DocsInlineCode>, to open the editor. Press{' '}
          <DocsInlineCode>Escape</DocsInlineCode> to close it and flush pending config changes to
          disk. You can rebind the editor key in Minecraft Controls settings.
        </p>
        <DocsTable
          headers={['Action', 'Result']}
          rows={[
            ['Left-drag a list', 'Move the list. It snaps near screen edges and center lines.'],
            ['Right-click a list', 'Open the context menu for that list.'],
            ['Right-click empty space', 'Add a new list at that position, or open the full config screen.'],
            ['Escape', 'Close the editor and save pending changes.'],
          ]}
        />
        <p>Each list context menu has four actions:</p>
        <ul className="list-disc space-y-2 pl-5">
          <li>
            <strong>Edit Stats.</strong> Opens a searchable panel grouped by performance, player,
            world, and position. Toggle stats, reorder them, and set label prefixes, decimals, graph
            mode, and custom thresholds. When Template Mode is active, this action opens Edit
            Template Lines instead.
          </li>
          <li>
            <strong>Appearance.</strong> Controls rename, background, text shadow, custom text
            color, text scale from 0.5 to 2.0, Theme selection, Template Mode toggle, and horizontal
            or vertical snap.
          </li>
          <li>
            <strong>Duplicate.</strong> Copies the list with its stats and settings.
          </li>
          <li>
            <strong>Delete.</strong> Removes the list after confirmation.
          </li>
        </ul>
      </DocsSection>

      <DocsSection id="themes" title="List themes">
        <p>
          A theme stores appearance fields: background visibility, text shadow, custom color, text
          scale, padding, outline color, fill color, and graph styling. It does not store enabled
          stats, stat order, list name, or screen position. Applying a theme never moves a list or
          removes stats.
        </p>
        <p>Open Appearance, then Theme, to manage themes:</p>
        <ul className="list-disc space-y-2 pl-5">
          <li>Click any theme name to apply it to the selected list.</li>
          <li>
            Click + Save as new theme, type a name, and press Enter. Reusing an existing user theme
            name updates that theme in place.
          </li>
          <li>
            Click the delete button next to a user theme to remove it. Built-in themes cannot be
            deleted, renamed, or overwritten.
          </li>
        </ul>
        <DocsTable
          headers={['Built-in theme', 'Appearance']}
          rows={[
            ['Classic', 'Semi-transparent dark fill (0xB8141820), slate outline (0x5E9BA9BE), padding 6 by 5, white text.'],
            ['Minimal', 'Semi-transparent dark fill (0xB8141820), no outline, padding 3 by 3, white text.'],
            ['High Contrast', 'Solid black fill, white outline, padding 6 by 5, yellow text (0xFFFFFF00).'],
          ]}
        />
        <p>
          The Default List Theme setting in the full config screen applies to newly created lists.
          Changing it does not modify existing lists.
        </p>
      </DocsSection>

      <DocsSection id="overlay" title="Toggling the overlay">
        <p>
          The Toggle Overlay keybind is unbound by default. Bind it in Controls settings to hide or
          show the HUD without opening the editor. The editor still previews your lists when the
          overlay is hidden.
        </p>
      </DocsSection>

      <DocsSection id="config" title="Settings screen and config file">
        <p>
          Open the Cloth Config screen with <DocsInlineCode>/minetuner config</DocsInlineCode>,
          through ModMenu if installed, or by right-clicking empty space in the editor and choosing
          Open Full Config.
        </p>
        <p>
          Settings save atomically to{' '}
          <DocsInlineCode>.minecraft/config/minetuner.json</DocsInlineCode>. Rapid edits inside the
          editor debounce for 1000 ms before writing. Closing the editor, disconnecting, or shutting
          down flushes pending writes immediately. If the JSON fails to parse on load, MineTuner HUD
          copies the broken file to{' '}
          <DocsInlineCode>minetuner.json.bak-&lt;timestamp&gt;</DocsInlineCode> and loads defaults.
          See{' '}
          <Link href="/docs/config" className="text-accent hover:underline">
            Config schema
          </Link>{' '}
          for every field.
        </p>
      </DocsSection>

      <DocsSection id="templates" title="Template mode">
        <p>
          Template Mode lets you write custom lines with stat tokens in place of one line per stat.
          Enable it in Appearance, then edit lines in Edit Template Lines.
        </p>
        <DocsCodeBlock code="FPS: {fps} | TPS: {tps:2} | {ping}ms" caption="Example template line" />
        <p>
          Modifiers follow a colon: <DocsInlineCode>:N</DocsInlineCode> sets decimal places,{' '}
          <DocsInlineCode>graph=true</DocsInlineCode> draws a rolling graph, and{' '}
          <DocsInlineCode>color=#RRGGBB</DocsInlineCode> sets the token color. Double braces{' '}
          <DocsInlineCode>{'{{'}</DocsInlineCode> and <DocsInlineCode>{'}}'}</DocsInlineCode>{' '}
          output literal braces. Unknown or invalid tokens print verbatim and log one warning per
          list. Read{' '}
          <Link href="/docs/template" className="text-accent hover:underline">
            Template mode
          </Link>{' '}
          for the full grammar and{' '}
          <Link href="/docs/stats" className="text-accent hover:underline">
            Stats
          </Link>{' '}
          for token names.
        </p>
      </DocsSection>

      <DocsSection id="benchmark" title="Benchmark mode">
        <p>
          Benchmark mode runs a start and stop performance capture separate from the HUD rolling
          stats. Start a run, play, then stop to freeze the result until you start another run.
          Starting while a result is shown discards the old result. Stopping while idle does
          nothing.
        </p>
        <p>A stopped run reports these metrics:</p>
        <ul className="list-disc space-y-2 pl-5">
          <li>Avg FPS calculated as total frames divided by total elapsed time.</li>
          <li>
            1% Low and 0.1% Low calculated with the same percentile routine as{' '}
            <DocsInlineCode>{'{fps_1low}'}</DocsInlineCode> and{' '}
            <DocsInlineCode>{'{fps_01low}'}</DocsInlineCode>. Short runs show N/A if fewer than 200
            frames exist for 1% Low or 2000 frames for 0.1% Low.
          </li>
          <li>Frametime series with average, minimum, and maximum milliseconds.</li>
          <li>
            Process CPU from JVM <DocsInlineCode>getProcessCpuLoad</DocsInlineCode>, normalized
            across CPU cores. This number measures the game process, not total system CPU.
          </li>
          <li>
            GPU usage percentage if{' '}
            <Link href="/docs/sensors" className="text-accent hover:underline">
              hardware sensors
            </Link>{' '}
            are enabled and reachable, otherwise N/A.
          </li>
          <li>Elapsed duration and total captured frame count.</li>
        </ul>
        <p>
          Capture stops automatically at 432,000 frames, which is 30 minutes at 240 FPS. Saving
          writes <DocsInlineCode>summary.txt</DocsInlineCode> and{' '}
          <DocsInlineCode>samples.csv</DocsInlineCode> on a background thread into{' '}
          <DocsInlineCode>.minecraft/minetuner/benchmarks/</DocsInlineCode>.
        </p>
        <DocsTable
          headers={['Command', 'Action']}
          rows={[
            [<DocsInlineCode key="b">/minetuner benchmark</DocsInlineCode>, 'Open the benchmark screen.'],
            [<DocsInlineCode key="bs">/minetuner benchmark start</DocsInlineCode>, 'Start a new run and discard any previous frozen result.'],
            [<DocsInlineCode key="bp">/minetuner benchmark stop</DocsInlineCode>, 'Stop the active run and freeze its result.'],
            [<DocsInlineCode key="bv">/minetuner benchmark save</DocsInlineCode>, 'Save the frozen result to disk asynchronously.'],
          ]}
        />
        <p>
          Three benchmark keybinds also exist in Controls settings, all unbound by default: Start
          and Reset, Stop and Freeze, and Open benchmark screen. Start and Stop work during gameplay
          without opening the screen.
        </p>
      </DocsSection>

      <DocsSection id="compatibility" title="Compatibility">
        <ul className="list-disc space-y-2 pl-5">
          <li>Client-side only. Works on vanilla, Paper, Fabric, and other multiplayer servers.</li>
          <li>MSPT is available only in singleplayer and LAN worlds. It hides on remote servers.</li>
          <li>
            GPU and VRAM stats are off by default and require LibreHardwareMonitor Remote Web
            Server. See{' '}
            <Link href="/docs/sensors" className="text-accent hover:underline">
              Hardware sensors
            </Link>
            .
          </li>
          <li>
            The HUD registers through Fabric API{' '}
            <DocsInlineCode>HudElementRegistry.attachElementBefore</DocsInlineCode> directly
            before the chat element.
          </li>
          <li>
            Sampling runs on client ticks, throttled to 500 ms for slow metrics, and only runs
            sources needed by visible lists or an active benchmark.
          </li>
        </ul>
      </DocsSection>
    </>
  );
}
