import type { Metadata } from 'next';
import Link from 'next/link';
import { ALL_STATS, CATEGORY_LABELS, type StatCategory } from '@/lib/minetuner-data';
import {
  DocsCallout,
  DocsHeader,
  DocsInlineCode,
  DocsSection,
  DocsTable,
} from '@/components/DocsPrimitives';

export const metadata: Metadata = {
  title: 'Stats reference | MineTuner HUD',
  description: 'All 52 stats registered in MineTuner HUD with tokens, capabilities, and threshold defaults.',
};

const ORDER: StatCategory[] = ['performance', 'player', 'world', 'position'];

export default function StatsDocsPage() {
  return (
    <>
      <DocsHeader
        title="Stats reference"
        summary="MineTuner HUD registers 52 stats in StatRegistry.java. Every token below works in Template Mode, and every enum name matches minetuner.json."
      />

      <DocsCallout>
        Stats with threshold defaults color text green, yellow, or red. For higher-is-better stats,
        values at or above Good are green and values at or above Warn are yellow. For
        lower-is-better stats, values at or below Good are green and values at or below Warn are
        yellow.
      </DocsCallout>

      {ORDER.map((category) => {
        const items = ALL_STATS.filter((s) => s.category === category);
        return (
          <DocsSection
            key={category}
            id={category}
            title={`${CATEGORY_LABELS[category]} (${items.length})`}
          >
            <DocsTable
              headers={['Stat', 'Token', 'Config enum', 'Support', 'Threshold defaults']}
              rows={items.map((stat) => {
                const flags = [
                  stat.decimals ? 'decimals' : null,
                  stat.graph ? 'graph' : null,
                  stat.threshold ? 'threshold' : null,
                  stat.optIn ? 'opt-in GPU' : null,
                ]
                  .filter(Boolean)
                  .join(', ');

                const thresholdText = stat.threshold
                  ? `${stat.lowerIsBetter ? 'lower is better' : 'higher is better'}, good ${stat.goodMin}, warn ${stat.warnMin}`
                  : 'None';

                return [
                  <span key={`${stat.id}-lbl`} className="font-medium text-ink">
                    {stat.label}
                  </span>,
                  <DocsInlineCode key={`${stat.id}-tok`}>{`{${stat.token}}`}</DocsInlineCode>,
                  <DocsInlineCode key={`${stat.id}-en`}>{stat.enumName}</DocsInlineCode>,
                  flags || 'Text only',
                  thresholdText,
                ];
              })}
            />
          </DocsSection>
        );
      })}

      <DocsSection title="Hardware sensor stats">
        <p>
          The four GPU and VRAM stats (<DocsInlineCode>gpu_temp</DocsInlineCode>,{' '}
          <DocsInlineCode>gpu_clock</DocsInlineCode>, <DocsInlineCode>gpu_usage</DocsInlineCode>,
          and <DocsInlineCode>vram_used</DocsInlineCode>) are disabled by default. When sensors are
          off or unreachable, those lines stay hidden. See{' '}
          <Link href="/docs/sensors" className="text-accent hover:underline">
            Hardware sensors
          </Link>{' '}
          for setup.
        </p>
      </DocsSection>
    </>
  );
}
