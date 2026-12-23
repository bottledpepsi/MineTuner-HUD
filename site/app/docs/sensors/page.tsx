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
  description: 'Set up optional GPU and VRAM readings using LibreHardwareMonitor.',
};

export default function SensorsDocsPage() {
  return (
    <>
      <DocsHeader
        title="Hardware sensors"
        summary="MineTuner HUD reads optional GPU temperature, GPU clock, GPU usage, and VRAM usage from LibreHardwareMonitor. Polling is disabled by default."
      />

      <DocsSection id="setup" title="Setup">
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
            In Minecraft, run <DocsInlineCode>/minetuner config</DocsInlineCode>, open Hardware
            Sensors, enable polling, and verify that the base URL matches LibreHardwareMonitor.
          </li>
        </ol>
      </DocsSection>

      <DocsSection id="behavior" title="How polling works">
        <p>
          <DocsInlineCode>HardwareSensorPoller</DocsInlineCode> runs on a dedicated daemon thread
          named <DocsInlineCode>minetuner-hardware-sensor-poller</DocsInlineCode>. Slow or failed
          HTTP requests never block the Minecraft render thread.
        </p>
        <DocsTable
          headers={['Setting', 'Default', 'Details']}
          rows={[
            [<DocsInlineCode key="h1">hardwareSensorsEnabled</DocsInlineCode>, 'false', 'Starts the daemon thread only when true.'],
            [<DocsInlineCode key="h2">hardwareSensorBaseUrl</DocsInlineCode>, 'http://localhost:8085', 'Polls /data.json relative to this base URL. Trailing slashes are removed.'],
            [<DocsInlineCode key="h3">hardwareSensorPollIntervalMs</DocsInlineCode>, '1500 ms', 'Time between consecutive sensor requests.'],
            [<DocsInlineCode key="h4">hardwareSensorRequestTimeoutMs</DocsInlineCode>, '300 ms', 'HTTP connect timeout. Changing this restarts the poller thread.'],
            ['Response size limit', '8 MB', 'Hard cap in MAX_RESPONSE_BYTES to protect memory.'],
          ]}
        />
        <p>
          When polling fails or returns unreadable JSON, the poller sets all five published sensor
          fields to <DocsInlineCode>-1.0</DocsInlineCode> and marks{' '}
          <DocsInlineCode>hardwareSensorsReachable</DocsInlineCode> as false. The GPU and VRAM stat
          rows treat <DocsInlineCode>-1.0</DocsInlineCode> as unavailable and hide themselves rather
          than drawing an error string.
        </p>
      </DocsSection>

      <DocsSection id="troubleshooting" title="Troubleshooting">
        <DocsCallout>
          If GPU or VRAM stats stay hidden, check each item below in order.
        </DocsCallout>
        <ul className="list-disc space-y-2 pl-5">
          <li>Confirm <DocsInlineCode>hardwareSensorsEnabled</DocsInlineCode> is set to true.</li>
          <li>Check that the Remote Web Server is running inside LibreHardwareMonitor.</li>
          <li>Verify that <DocsInlineCode>hardwareSensorBaseUrl</DocsInlineCode> uses the right port.</li>
          <li>Confirm no firewall or security software blocks loopback traffic to localhost.</li>
        </ul>
      </DocsSection>
    </>
  );
}
