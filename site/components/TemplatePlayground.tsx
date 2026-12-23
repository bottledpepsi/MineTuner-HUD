'use client';

import Link from 'next/link';
import { useMemo, useState } from 'react';
import { Check, Copy } from 'lucide-react';
import { REPO_LINKS } from '@/lib/minetuner-data';
import { parseTemplateLine, renderRuns } from '@/lib/template-engine';
import { SparklineGraph } from './SparklineGraph';

const PRESETS = [
  {
    id: 'compact',
    label: 'Compact bar',
    lines: 'FPS {fps:color=#5f5} · TPS {tps:2} · {ping}ms',
  },
  {
    id: 'coords',
    label: 'Coordinates',
    lines: '{coords} ({facing}) · {biome}',
  },
  {
    id: 'graph',
    label: 'With graph',
    lines: 'FPS {fps:color=#55FF55} · 1% Low {fps_1low:1}\n{fps:graph=true}',
  },
  {
    id: 'invalid',
    label: 'Invalid token',
    lines: 'TPS {tps:2} · {biome:graph=true}',
  },
];

const SYNTAX_HELP = [
  {
    title: 'Decimals',
    snippet: '{tps:2}',
    description: 'Set 0 to 6 decimal places on numeric stats.',
  },
  {
    title: 'Color',
    snippet: '{fps:color=#5F5}',
    description: 'Override text color with a #RGB or #RRGGBB hex value.',
  },
  {
    title: 'Inline graph',
    snippet: '{fps:graph=true}',
    description: 'Render a live sparkline for any graphable stat.',
  },
  {
    title: 'Combine modifiers',
    snippet: '{tps:1,color=#FF0}',
    description: 'Separate options with commas. Use {{ or }} for literal braces.',
  },
];

const MINI_FPS = [138, 141, 145, 143, 128, 134, 144, 146, 140, 142, 139, 145, 147, 144];

export function TemplatePlayground() {
  const [source, setSource] = useState(PRESETS[0].lines);
  const [copied, setCopied] = useState(false);

  const parsedLines = useMemo(
    () =>
      source.split('\n').map((rawLine) => {
        const parsed = parseTemplateLine(rawLine);
        return {
          runs: renderRuns(parsed.tokens, 'BASE'),
          warnings: parsed.warnings,
        };
      }),
    [source]
  );

  const allWarnings = useMemo(
    () => parsedLines.flatMap((line) => line.warnings),
    [parsedLines]
  );

  const handleCopy = async () => {
    try {
      await navigator.clipboard.writeText(source);
      setCopied(true);
      window.setTimeout(() => setCopied(false), 1500);
    } catch {
      setCopied(false);
    }
  };

  const appendSnippet = (snippet: string) => {
    setSource((prev) => {
      if (!prev.trim()) return snippet;
      const separator = prev.endsWith('\n') || prev.endsWith(' ') ? '' : ' · ';
      return `${prev}${separator}${snippet}`;
    });
  };

  return (
    <section
      id="template"
      className="scroll-mt-16 border-b border-hairline py-14 md:py-16"
    >
      <div className="mx-auto max-w-[1200px] px-6">
        <div className="flex flex-col gap-3 md:flex-row md:items-end md:justify-between">
          <div>
            <h2
              className="font-display font-bold text-ink"
              style={{ fontSize: 'clamp(1.75rem, 3vw, 2.4rem)', textWrap: 'balance' }}
            >
              Write your own HUD lines
            </h2>
            <p className="mt-2 max-w-[58ch] text-sm leading-relaxed text-ink-muted md:text-base">
              Turn on Template Mode to write custom lines with live stat tokens, hex colors,
              decimals, or inline graphs.
            </p>
          </div>
          <Link
            href={REPO_LINKS.docsTemplate}
            className="text-sm font-medium text-accent whitespace-nowrap hover:underline"
          >
            Syntax guide
          </Link>
        </div>

        <div className="mt-7 overflow-hidden rounded-xl border border-hairline bg-surface">
          <div className="flex flex-wrap items-center justify-between gap-3 border-b border-hairline px-5 py-3">
            <div className="flex flex-wrap items-center gap-1.5">
              {PRESETS.map((preset) => (
                <button
                  key={preset.id}
                  type="button"
                  onClick={() => setSource(preset.lines)}
                  className={`rounded-md px-3 py-1 text-xs font-medium whitespace-nowrap transition-colors ${
                    source === preset.lines
                      ? 'bg-accent-bg text-accent-ink'
                      : 'text-ink-muted hover:bg-hover-wash hover:text-ink'
                  }`}
                >
                  {preset.label}
                </button>
              ))}
            </div>
            <button
              type="button"
              onClick={handleCopy}
              className="inline-flex items-center gap-1.5 text-xs font-medium text-ink-muted transition-colors hover:text-ink"
            >
              {copied ? (
                <Check className="h-3.5 w-3.5 text-accent" />
              ) : (
                <Copy className="h-3.5 w-3.5" />
              )}
              {copied ? 'Copied' : 'Copy'}
            </button>
          </div>

          <div className="grid grid-cols-1 divide-y divide-hairline md:grid-cols-2 md:divide-x md:divide-y-0">
            <div className="p-5">
              <label htmlFor="template-input" className="block text-xs font-medium text-ink-muted">
                Template text, one row per line
              </label>
              <textarea
                id="template-input"
                value={source}
                onChange={(e) => setSource(e.target.value)}
                rows={3}
                spellCheck={false}
                className="mt-2 w-full resize-none rounded-md border border-hairline-strong bg-surface-well p-3 font-mono text-sm leading-relaxed text-ink focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent"
              />
            </div>

            <div data-testid="template-output" className="flex flex-col justify-between bg-surface-alt p-5">
              <div>
                <p className="text-xs font-medium text-ink-muted">In-game preview</p>
                <div className="mt-2 min-h-[84px] rounded-md border border-hairline-strong bg-surface-well px-4 py-3 font-mono text-sm leading-relaxed text-ink tabular-nums">
                  {source.trim() === '' ? (
                    <span className="text-xs text-ink-subtle">Type a line to preview.</span>
                  ) : (
                    parsedLines.map((line, i) => (
                      <div key={i} className="whitespace-pre-wrap break-words">
                        {line.runs.map((run, rIdx) =>
                          run.isGraph ? (
                            <div key={rIdx} className="pt-1.5">
                              <SparklineGraph
                                values={MINI_FPS}
                                width={180}
                                height={26}
                                colorMode="current_threshold"
                                goodMin={120}
                                warnMin={90}
                                label={`tpl-${i}-${rIdx}`}
                              />
                            </div>
                          ) : run.color === 'BASE' ? (
                            <span key={rIdx} className="text-ink">
                              {run.text}
                            </span>
                          ) : (
                            <span
                              key={rIdx}
                              className="tpl-run-color"
                              style={{ '--tpl-color': run.color } as React.CSSProperties}
                            >
                              {run.text}
                            </span>
                          )
                        )}
                      </div>
                    ))
                  )}
                </div>
              </div>

              {allWarnings.length > 0 && (
                <p role="status" className="mt-3 text-xs text-warn">
                  {allWarnings.map((w) => `${w.raw}: ${w.reason}`).join(' ')}
                </p>
              )}
            </div>
          </div>

          <div className="border-t border-hairline bg-surface-alt px-5 py-4">
            <div className="flex flex-wrap items-baseline justify-between gap-2 pb-3">
              <p className="text-xs font-medium text-ink-secondary">
                Quick reference. Click any example to append it.
              </p>
              <a href="#stats" className="text-xs text-accent hover:underline">
                Browse all 52 tokens
              </a>
            </div>
            <div className="grid grid-cols-1 gap-x-6 gap-y-3 sm:grid-cols-2 lg:grid-cols-4">
              {SYNTAX_HELP.map((item) => (
                <div key={item.title} className="min-w-0">
                  <div className="flex items-baseline gap-2">
                    <span className="text-xs font-medium text-ink">{item.title}</span>
                    <button
                      type="button"
                      onClick={() => appendSnippet(item.snippet)}
                      aria-label={`Append ${item.snippet} to template editor`}
                      className="font-mono text-xs text-accent transition-opacity hover:underline focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent"
                    >
                      {item.snippet}
                    </button>
                  </div>
                  <p className="mt-0.5 text-xs leading-relaxed text-ink-muted">
                    {item.description}
                  </p>
                </div>
              ))}
            </div>
            <p className="mt-3 border-t border-hairline-soft pt-2.5 text-[11px] text-ink-subtle">
              Plain text prints around tokens as written. Invalid tokens or modifiers show a
              warning above and leave the rest of the line intact.
            </p>
          </div>
        </div>
      </div>
    </section>
  );
}
