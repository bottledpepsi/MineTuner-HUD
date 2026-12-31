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
            ['Click a list', 'Open the sidebar for it.'],
            ['Left-drag a list', 'Move the list. It snaps to the screen center lines.'],
            ['Click empty space', 'Close the sidebar.'],
            ['Click the list name in the sidebar', 'Rename it. Enter or a click elsewhere saves, Escape cancels.'],
            ['Click the switch beside the name', 'Turn that list off or on. A list that is off stays editable here.'],
            ['Escape', 'Close the editor and save pending changes.'],
          ]}
        />
        <p>
          The bar above the hotbar holds New list, Profiles, Stutters, Benchmarks and More (settings).
        </p>
        <p>The sidebar has three tabs, with Duplicate and Delete above them:</p>
        <ul className="list-disc space-y-2 pl-5">
          <li>
            <strong>Stats.</strong> Search, toggle and drag stats into order. The cog on a stat sets
            its label prefix, decimals, graph and custom limits.
          </li>
          <li>
            <strong>Look.</strong> Style, background, text shadow, size, graph time, custom color,
            themes, template mode with its lines, and share codes.
          </li>
          <li>
            <strong>Smart.</strong> When the list shows. See Smart Lists below.
          </li>
        </ul>
      </DocsSection>

      <DocsSection id="smart" title="Smart Lists">
        <p>
          A Smart List shows only when its conditions hold: in the Overworld, Nether or End; in
          multiplayer; while holding a tool in your main hand; or while FPS is below a number you
          type. With several conditions, choose whether all of them must be true (the default) or
          any one. With none, the list always shows.
        </p>
        <p>
          The FPS condition waits for the drop to last a moment, and keeps the list up for a few
          seconds after FPS recovers, so it does not flicker. A list you switch off stays off
          whatever its conditions say. The editor shows every list and marks the ones hidden right now.
        </p>
      </DocsSection>

      <DocsSection id="profiles" title="Profiles">
        <p>
          A profile is a complete set of lists. Open Profiles in the editor, click a profile to
          switch to it, or click the current one&rsquo;s name to rename it. Copy, delete and New
          profile are on the same screen. Your existing lists are the first profile. Settings and
          saved themes are shared by all of them. Switching is always by hand.
        </p>
      </DocsSection>

      <DocsSection id="alerts" title="Hardware alerts">
        <p>
          Under Alerts in the settings screen you can ask for a warning when the GPU is hot, or Java
          memory or video memory is nearly full, each with its own limit and an optional sound. All
          are off until you turn them on. A warning is a short banner at the top of the screen, shown
          even with the overlay hidden. It takes a few seconds of high readings, and does not repeat
          until the reading has come back down. The GPU alerts need a GPU source; turning an alert on
          does not choose one for you.
        </p>
      </DocsSection>

      <DocsSection id="commands" title="Commands">
        <DocsTable
          headers={['Command', 'Action']}
          rows={[
            [<DocsInlineCode key="g">/minetuner gui</DocsInlineCode>, 'Open the editor.'],
            [<DocsInlineCode key="c">/minetuner config</DocsInlineCode>, 'Open the settings screen.'],
            [<DocsInlineCode key="w">/minetuner whatif</DocsInlineCode>, 'Open What-If.'],
            [<DocsInlineCode key="t">/minetuner toggle</DocsInlineCode>, 'Show or hide the overlay.'],
            [<DocsInlineCode key="tl">{'/minetuner toggle <list>'}</DocsInlineCode>, 'Show or hide one list, by name.'],
            [<DocsInlineCode key="pl">/minetuner profile</DocsInlineCode>, 'List your profiles.'],
            [<DocsInlineCode key="p">{'/minetuner profile <name>'}</DocsInlineCode>, 'Switch profile.'],
            [<DocsInlineCode key="b">/minetuner benchmark start 60</DocsInlineCode>, 'Start a 60 second run.'],
          ]}
        />
      </DocsSection>

      <DocsSection id="themes" title="List themes">
        <p>
          A theme stores appearance fields: background visibility, text shadow, custom color, text
          scale, padding, outline color, fill color, and graph styling. It does not store enabled
          stats, stat order, list name, or screen position. Applying a theme never moves a list or
          removes stats.
        </p>
        <p>Themes are in the sidebar&rsquo;s Look tab:</p>
        <ul className="list-disc space-y-2 pl-5">
          <li>Click any theme name to apply it to the selected list.</li>
          <li>
            Click Save as theme, type a name, and press Enter. Reusing an existing user theme name
            updates that theme in place.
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
          show the HUD without opening the editor. Show lists in the editor&rsquo;s bottom bar does the
          same; hidden lists are hidden in the editor too.
        </p>
      </DocsSection>

      <DocsSection id="config" title="Settings screen and config file">
        <p>
          Open the global settings with More in the editor, with <DocsInlineCode>/minetuner config</DocsInlineCode> or
          through ModMenu if installed.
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
        <p>
          Type a number of seconds in the box on the benchmark screen and the run stops itself; you
          can still stop it early. Leave it blank to run until you press Stop. The longest run is
          1800 seconds. While recording, a pill at the top of the screen shows the time left or
          elapsed, even with the overlay hidden.
        </p>
        <p>
          On the Compare screen, click a run&rsquo;s name to rename it, or press the cross twice to
          delete it. Renaming does not change the order of runs.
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
              a GPU source
            </Link>{' '}
            is on and can read it, otherwise N/A.
          </li>
          <li>Elapsed duration and total captured frame count.</li>
        </ul>
        <p>
          Capture stops automatically after 30 minutes, or 1,800,000 frames if that comes first. Saving
          writes <DocsInlineCode>summary.txt</DocsInlineCode> and{' '}
          <DocsInlineCode>samples.csv</DocsInlineCode> on a background thread into{' '}
          <DocsInlineCode>.minecraft/minetuner/benchmarks/</DocsInlineCode>.
        </p>
        <DocsTable
          headers={['Command', 'Action']}
          rows={[
            [<DocsInlineCode key="b">/minetuner benchmark</DocsInlineCode>, 'Open the benchmark screen.'],
            [<DocsInlineCode key="bs">/minetuner benchmark start</DocsInlineCode>, 'Start a new run and discard any previous frozen result. Add a number of seconds for a timed run.'],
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
            GPU and VRAM stats are off by default. They work without extra software, with
            LibreHardwareMonitor as an optional fallback. See{' '}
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
            sources needed by your lists, alerts or an active benchmark.
          </li>
        </ul>
      </DocsSection>
    </>
  );
}
