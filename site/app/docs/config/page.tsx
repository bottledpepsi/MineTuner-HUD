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
  title: 'Config schema | MineTuner HUD',
  description: 'Schema, types, and defaults for minetuner.json.',
};

const EXAMPLE_JSON = `{
  "nextId": 1,
  "lists": [
    {
      "id": 0,
      "name": "List 0",
      "statEnabled": { "TPS": true, "FPS": true },
      "statOrder": ["TPS", "FPS"],
      "statSettings": {},
      "statThresholds": {},
      "anchorCorner": "TOP_LEFT",
      "anchorFracX": 0.01,
      "anchorFracY": 0.01,
      "showBackground": true,
      "textShadow": false,
      "useCustomColor": false,
      "overrideColor": -1,
      "textScale": 1.0,
      "snapX": "NONE",
      "snapY": "NONE",
      "useTemplate": false,
      "templateLines": []
    }
  ],
  "overlayEnabled": true,
  "defaultThemeName": "Classic",
  "gpuSource": "OFF",
  "gpuName": "",
  "hardwareSensorsEnabled": false,
  "hardwareSensorBaseUrl": "http://localhost:8085"
}`;

export default function ConfigDocsPage() {
  return (
    <>
      <DocsHeader
        title="Config schema"
        summary="MineTunerConfig saves settings to .minecraft/config/minetuner.json using pretty-printed Gson. You can change settings in game without touching JSON."
      />

      <DocsSection id="root" title="Top-level fields">
        <DocsTable
          headers={['Field', 'Type', 'Default', 'Notes']}
          rows={[
            [<DocsInlineCode key="f1">nextId</DocsInlineCode>, 'int', '1', 'Counter assigned to newly created lists.'],
            [<DocsInlineCode key="f2">lists</DocsInlineCode>, 'StatListConfig[]', 'One empty list', 'All configured HUD panels.'],
            [<DocsInlineCode key="f3">overlayEnabled</DocsInlineCode>, 'boolean', 'true', 'Global switch for showing or hiding the HUD.'],
            [<DocsInlineCode key="f4">themes</DocsInlineCode>, 'Map<string, ListTheme>', 'Classic, Minimal, High Contrast', 'Named appearance presets shared by all lists.'],
            [<DocsInlineCode key="f5">defaultThemeName</DocsInlineCode>, 'string', '"Classic"', 'Theme applied when creating a new list. Falls back to Classic if missing.'],
            [<DocsInlineCode key="f6">hardwareSensorsEnabled</DocsInlineCode>, 'boolean', 'false', 'LibreHardwareMonitor fallback in AUTO.'],
            [<DocsInlineCode key="g1">gpuSource</DocsInlineCode>, 'string', '"OFF"', 'AUTO, OSHI, LHM, or OFF. Configs without it that had LHM on move to AUTO.'],
            [<DocsInlineCode key="g2">gpuName</DocsInlineCode>, 'string', '""', 'Part of a card name, to override which GPU OSHI reads.'],
            [<DocsInlineCode key="f7">hardwareSensorBaseUrl</DocsInlineCode>, 'string', '"http://localhost:8085"', 'Base URL for /data.json requests. Trailing slashes are trimmed.'],
            [<DocsInlineCode key="f8">hardwareSensorPollIntervalMs</DocsInlineCode>, 'int', '1500', 'Milliseconds between sensor polls.'],
            [<DocsInlineCode key="f9">hardwareSensorRequestTimeoutMs</DocsInlineCode>, 'int', '300', 'HTTP connect timeout in milliseconds. Non-positive values fall back to 300.'],
            [<DocsInlineCode key="f10">reorderPanelMaxVisibleRows</DocsInlineCode>, 'int', '16', 'Maximum visible rows before scrolling in the stat picker.'],
            [<DocsInlineCode key="f11">panelRowHeight</DocsInlineCode>, 'int (px)', '13', 'Row height used across editor panels.'],
            [<DocsInlineCode key="f12">panelWidth</DocsInlineCode>, 'int (px)', '160', 'Standard editor panel width.'],
            [<DocsInlineCode key="f13">widePanelWidth</DocsInlineCode>, 'int (px)', '216', 'Width of the Edit Stats panel.'],
            [<DocsInlineCode key="f14">panelPadding</DocsInlineCode>, 'int (px)', '4', 'Inner padding inside editor panels.'],
            [<DocsInlineCode key="n1">profiles</DocsInlineCode>, 'Profile[]', 'One, "Main"', 'Each has a name and lists. The one in use keeps its lists in the top-level lists.'],
            [<DocsInlineCode key="n2">activeProfile</DocsInlineCode>, 'int', '0', 'Position of the profile in use.'],
            [<DocsInlineCode key="n3">twelveHourClock</DocsInlineCode>, 'boolean', 'false', 'Clock and in-game time on the 12-hour clock.'],
            [<DocsInlineCode key="n4">alertGpuTemp, alertHeap, alertVram</DocsInlineCode>, 'boolean', 'false', 'Which hardware alerts are on.'],
            [<DocsInlineCode key="n5">alertGpuTempC</DocsInlineCode>, 'int', '85', 'GPU temperature limit, 40 to 120.'],
            [<DocsInlineCode key="n6">alertHeapPercent, alertVramPercent</DocsInlineCode>, 'int', '90', 'Memory limits, 50 to 99.'],
            [<DocsInlineCode key="n7">alertSound</DocsInlineCode>, 'boolean', 'false', 'Play a sound with an alert.'],
          ]}
        />
      </DocsSection>

      <DocsSection id="list" title="StatListConfig fields">
        <p>Each entry in <DocsInlineCode>lists</DocsInlineCode> configures one HUD panel.</p>
        <DocsTable
          headers={['Field', 'Type', 'Default', 'Notes']}
          rows={[
            [<DocsInlineCode key="l1">id</DocsInlineCode>, 'int', 'Assigned', 'Stable panel ID used as the cache key in TemplateEngine.'],
            [<DocsInlineCode key="l2">name</DocsInlineCode>, 'string', '"List <id>"', 'Display name inside the editor.'],
            [<DocsInlineCode key="l3">statEnabled</DocsInlineCode>, 'Map<Stat, boolean>', 'All false', 'New lists start with every stat disabled.'],
            [<DocsInlineCode key="l4">statOrder</DocsInlineCode>, 'string[]', 'Enum order', 'Display order for standard mode.'],
            [<DocsInlineCode key="l5">statSettings</DocsInlineCode>, 'Map<Stat, StatSettings>', 'Empty', 'Created lazily when a stat setting changes.'],
            [<DocsInlineCode key="l6">statThresholds</DocsInlineCode>, 'Map<Stat, ThresholdSettings>', 'Stat defaults', 'Present only for stats that support thresholds.'],
            [<DocsInlineCode key="l7">anchorCorner</DocsInlineCode>, 'enum', '"TOP_LEFT"', 'TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, or BOTTOM_RIGHT.'],
            [<DocsInlineCode key="l8">anchorFracX, anchorFracY</DocsInlineCode>, 'double', '0.01, 0.01', 'Offset from the anchor corner as a fraction of screen width and height.'],
            [<DocsInlineCode key="l9">anchorDx, anchorDy</DocsInlineCode>, 'Integer?', 'null', 'Legacy pixel offsets migrated into anchorFracX and anchorFracY on load.'],
            [<DocsInlineCode key="l10">showBackground</DocsInlineCode>, 'boolean', 'true', 'Draws the panel backdrop box.'],
            [<DocsInlineCode key="l11">textShadow</DocsInlineCode>, 'boolean', 'false', 'Draws vanilla drop shadows behind HUD text.'],
            [<DocsInlineCode key="l12">useCustomColor</DocsInlineCode>, 'boolean', 'false', 'Overrides normal and threshold colors with overrideColor.'],
            [<DocsInlineCode key="l13">overrideColor</DocsInlineCode>, 'int (ARGB)', '-1', 'Signed 32-bit ARGB int. -1 equals 0xFFFFFFFF (white).'],
            [<DocsInlineCode key="l14">textScale</DocsInlineCode>, 'float', '1.0', 'Per-list scale factor.'],
            [<DocsInlineCode key="l15">snapX</DocsInlineCode>, 'enum', '"NONE"', 'NONE, LEFT_ON_CENTER, CENTER_ON_CENTER, or RIGHT_ON_CENTER.'],
            [<DocsInlineCode key="l16">snapY</DocsInlineCode>, 'enum', '"NONE"', 'NONE, TOP_ON_CENTER, CENTER_ON_CENTER, or BOTTOM_ON_CENTER.'],
            [<DocsInlineCode key="l17">useTemplate</DocsInlineCode>, 'boolean', 'false', 'False uses one stat per line. True renders templateLines.'],
            [<DocsInlineCode key="l18">templateLines</DocsInlineCode>, 'string[]', '[]', 'Lines parsed by TemplateEngine when useTemplate is true.'],
            [<DocsInlineCode key="v1">visible</DocsInlineCode>, 'boolean', 'true', "The list's own on/off switch."],
            [<DocsInlineCode key="v2">smart</DocsInlineCode>, 'SmartRules', 'No conditions', 'inDimension, dimension, multiplayer, holdingTool, lowFps, fpsBelow and matchAny.'],
          ]}
        />
      </DocsSection>

      <DocsSection id="statsettings" title="StatSettings fields">
        <DocsTable
          headers={['Field', 'Type', 'Default', 'Notes']}
          rows={[
            [<DocsInlineCode key="s1">showPrefix</DocsInlineCode>, 'boolean', 'true', 'Shows the label prefix before the value in standard mode.'],
            [<DocsInlineCode key="s2">decimals</DocsInlineCode>, 'int', '1', 'Ignored if supportsDecimals() is false.'],
            [<DocsInlineCode key="s3">renderAsGraph</DocsInlineCode>, 'boolean', 'false', 'Ignored if supportsGraph() is false.'],
            [<DocsInlineCode key="s4">graphStyle</DocsInlineCode>, 'GraphStyle', 'Defaults below', 'Used when renderAsGraph is true.'],
          ]}
        />
      </DocsSection>

      <DocsSection id="graphstyle" title="GraphStyle fields">
        <DocsTable
          headers={['Field', 'Type', 'Default', 'Notes']}
          rows={[
            [<DocsInlineCode key="g1">showPanelBackground</DocsInlineCode>, 'boolean', 'true', 'Draws the dark backing behind the sparkline.'],
            [<DocsInlineCode key="g2">showGridlines</DocsInlineCode>, 'boolean', 'true', 'Draws horizontal guide lines.'],
            [<DocsInlineCode key="g3">showPeakMarkers</DocsInlineCode>, 'boolean', 'true', 'Marks the highest and lowest visible samples.'],
            [<DocsInlineCode key="g4">valueDisplay</DocsInlineCode>, 'enum', '"CURRENT"', 'NONE, CURRENT, or MIN_CURRENT_MAX.'],
            [<DocsInlineCode key="g5">smoothing</DocsInlineCode>, 'int', '0', '0 disables smoothing. Higher integers set the moving-average window.'],
            [<DocsInlineCode key="g6">autoScale</DocsInlineCode>, 'boolean', 'true', 'When false, uses fixedMin and fixedMax.'],
            [<DocsInlineCode key="g7">fixedMin, fixedMax</DocsInlineCode>, 'float', '0, 100', 'Manual vertical bounds used when autoScale is false.'],
            [<DocsInlineCode key="g8">width, height</DocsInlineCode>, 'int (px)', '80, 28', 'Graph dimensions in GUI pixels.'],
            [<DocsInlineCode key="g9">colorMode</DocsInlineCode>, 'enum', '"CURRENT_THRESHOLD"', 'CURRENT_THRESHOLD, PER_SEGMENT_THRESHOLD, FIXED_ACCENT, or GRADIENT.'],
            [<DocsInlineCode key="g10">accentColor</DocsInlineCode>, 'int (ARGB)', '0xFF55FF55', 'Used only when colorMode is FIXED_ACCENT.'],
          ]}
        />
      </DocsSection>

      <DocsSection id="thresholds" title="ThresholdSettings fields">
        <DocsTable
          headers={['Field', 'Type', 'Default', 'Notes']}
          rows={[
            [<DocsInlineCode key="t1">enabled</DocsInlineCode>, 'boolean', 'false', 'When false, MineTuner HUD uses the stat default cutoffs instead of goodMin and warnMin.'],
            [<DocsInlineCode key="t2">goodMin</DocsInlineCode>, 'float', 'Stat default', 'Boundary for the green band. Direction depends on the stat.'],
            [<DocsInlineCode key="t3">warnMin</DocsInlineCode>, 'float', 'Stat default', 'Boundary between yellow and red bands.'],
          ]}
        />
        <p>
          See{' '}
          <Link href="/docs/stats" className="text-accent hover:underline">
            Stats
          </Link>{' '}
          for each stat default threshold and direction.
        </p>
      </DocsSection>

      <DocsSection id="example" title="Minimal example">
        <DocsCodeBlock code={EXAMPLE_JSON} caption=".minecraft/config/minetuner.json" />
        <p>
          Gson writes ARGB colors as signed 32-bit integers, not hex strings. The value{' '}
          <DocsInlineCode>-1</DocsInlineCode> represents <DocsInlineCode>0xFFFFFFFF</DocsInlineCode>.
        </p>
      </DocsSection>
    </>
  );
}
