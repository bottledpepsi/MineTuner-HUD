import type { Metadata } from 'next';
import { REPO_LINKS } from '@/lib/minetuner-data';
import {
  DocsCallout,
  DocsHeader,
  DocsInlineCode,
  DocsSection,
  DocsTable,
} from '@/components/DocsPrimitives';

export const metadata: Metadata = {
  title: 'Hardware sensors | MineTuner HUD',
  description: 'Turn on optional GPU and VRAM readings, built in or through LibreHardwareMonitor.',
};

export default function SensorsDocsPage() {
  return (
    <>
      <DocsHeader
        title="Hardware sensors"
        summary="MineTuner HUD reads GPU temperature, clock, usage, and VRAM with the OSHI library that Minecraft ships. LibreHardwareMonitor is an optional fallback. The GPU source is off by default."
      />

      <DocsSection id="setup" title="Setup">
        <p>
          Run <DocsInlineCode>/minetuner config</DocsInlineCode> and set{' '}
          <DocsInlineCode>GPU source</DocsInlineCode>. You don&rsquo;t need to install anything.
        </p>
        <DocsTable
          headers={['GPU source', 'What it reads']}
          rows={[
            ['Off', 'Nothing. This is the default.'],
            ['Auto', 'OSHI first. With LHM fallback on, LibreHardwareMonitor fills the values OSHI cannot read.'],
            ['Built-in', 'OSHI only.'],
            ['LHM', 'LibreHardwareMonitor only.'],
          ]}
        />
        <p>
          If you had hardware sensors enabled before this setting existed, your source is Auto.
        </p>
      </DocsSection>

      <DocsSection id="platforms" title="Platform limits">
        <ul className="list-disc space-y-2 pl-5">
          <li>A value that your card or driver does not report stays hidden.</li>
          <li>
            On Linux with an Intel GPU, OSHI&rsquo;s usage figure is an estimate: the current clock
            divided by the maximum clock.
          </li>
          <li>On macOS there is no GPU clock.</li>
          <li>
            On Windows, OSHI reads temperature and clock through NVIDIA&rsquo;s or AMD&rsquo;s driver
            library. An Intel GPU gets usage and VRAM only, unless you use LibreHardwareMonitor.
          </li>
          <li>
            On Windows, OSHI can itself read LibreHardwareMonitor if it is running.
          </li>
        </ul>
      </DocsSection>

      <DocsSection id="lhm" title="LibreHardwareMonitor fallback">
        <ol className="list-decimal space-y-2.5 pl-5">
          <li>
            Install and launch{' '}
            <a
              href={REPO_LINKS.lhm}
              target="_blank"
              rel="noreferrer"
              className="text-accent hover:underline"
            >
              LibreHardwareMonitor
            </a>
            .
          </li>
          <li>
            Open Options, select Remote Web Server, and click Run. The default server listens at{' '}
            <DocsInlineCode>http://localhost:8085/data.json</DocsInlineCode>.
          </li>
          <li>
            In the settings, set GPU source to Auto, turn on LHM fallback, and check the base URL.
          </li>
        </ol>
      </DocsSection>

      <DocsSection id="behavior" title="How polling works">
        <p>
          OSHI and LibreHardwareMonitor each have their own background thread, so a slow read never
          blocks the render thread. Both read only while a GPU stat is in one of your lists or a
          benchmark is running. Values are merged one by one, so one source failing does not clear
          the other&rsquo;s. A reading that is not refreshed for at least 5 seconds is dropped.
        </p>
        <DocsTable
          headers={['Setting', 'Default', 'Details']}
          rows={[
            [<DocsInlineCode key="h0">gpuSource</DocsInlineCode>, 'OFF', 'AUTO, OSHI, LHM, or OFF.'],
            [<DocsInlineCode key="h5">gpuName</DocsInlineCode>, 'blank', 'Part of a card name, if OSHI picks the wrong card or none.'],
            [<DocsInlineCode key="h1">hardwareSensorsEnabled</DocsInlineCode>, 'false', 'Turns on the LHM fallback in AUTO.'],
            [<DocsInlineCode key="h2">hardwareSensorBaseUrl</DocsInlineCode>, 'http://localhost:8085', 'LHM is polled at /data.json under this URL.'],
            [<DocsInlineCode key="h3">hardwareSensorPollIntervalMs</DocsInlineCode>, '1500 ms', 'Time between readings, for both sources.'],
            [<DocsInlineCode key="h4">hardwareSensorRequestTimeoutMs</DocsInlineCode>, '300 ms', 'LHM connect and request timeout.'],
          ]}
        />
      </DocsSection>

      <DocsSection id="troubleshooting" title="Troubleshooting">
        <DocsCallout>
          If GPU or VRAM stats stay hidden, check each item below in order.
        </DocsCallout>
        <ul className="list-disc space-y-2 pl-5">
          <li>Confirm the GPU source is not Off.</li>
          <li>
            Search <DocsInlineCode>latest.log</DocsInlineCode> for &ldquo;GPU&rdquo;. If MineTuner
            could not tell your cards apart, the log lists their names. Enter part of one as GPU
            name.
          </li>
          <li>For LHM, check that its Remote Web Server is running and the port matches.</li>
          <li>
            LHM reads the first GPU it lists. On a computer with two GPUs, its fallback values can
            come from the other card.
          </li>
        </ul>
      </DocsSection>
    </>
  );
}
