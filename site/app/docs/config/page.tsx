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
  "hardwareSensorsEnabled": false,
  "hardwareSensorBaseUrl": "http://localhost:8085"
}`;

export default function ConfigDocsPage() {
  return (
    <>
      <DocsHeader
        title="Config schema"
        summary="MineTunerConfig saves settings to .minecraft/config/minetuner.json using pretty-printed Gson. You can edit every field from the Cloth Config screen without touching JSON."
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
            [<DocsInlineCode key="f6">hardwareSensorsEnabled</DocsInlineCode>, 'boolean', 'false', 'Enables polling LibreHardwareMonitor.'],
            [<DocsInlineCode key="f7">hardwareSensorBaseUrl</DocsInlineCode>, 'string', '"http://localhost:8085"', 'Base URL for /data.json requests. Trailing slashes are trimmed.'],
            [<DocsInlineCode key="f8">hardwareSensorPollIntervalMs</DocsInlineCode>, 'int', '1500', 'Milliseconds between sensor polls.'],
            [<DocsInlineCode key="f9">hardwareSensorRequestTimeoutMs</DocsInlineCode>, 'int', '300', 'HTTP connect timeout in milliseconds. Non-positive values fall back to 300.'],
            [<DocsInlineCode key="f10">reorderPanelMaxVisibleRows</DocsInlineCode>, 'int', '16', 'Maximum visible rows before scrolling in the stat picker.'],
            [<DocsInlineCode key="f11">panelRowHeight</DocsInlineCode>, 'int (px)', '13', 'Row height used across editor panels.'],
            [<DocsInlineCode key="f12">panelWidth</DocsInlineCode>, 'int (px)', '160', 'Standard editor panel width.'],
            [<DocsInlineCode key="f13">widePanelWidth</DocsInlineCode>, 'int (px)', '216', 'Width of the Edit Stats panel.'],
            [<DocsInlineCode key="f14">panelPadding</DocsInlineCode>, 'int (px)', '4', 'Inner padding inside editor panels.'],
            [<DocsInlineCode key="f15">dragSnapThresholdPx</DocsInlineCode>, 'int (px)', '6', 'Snap distance to screen edges and center lines while dragging.'],
            [<DocsInlineCode key="f16">textScaleMin</DocsInlineCode>, 'float', '0.5', 'Minimum text scale offered by editor controls. Clamped to at least 0.1.'],
            [<DocsInlineCode key="f17">textScaleMax</DocsInlineCode>, 'float', '2.0', 'Maximum text scale offered by editor controls. Clamped to at least textScaleMin.'],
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
