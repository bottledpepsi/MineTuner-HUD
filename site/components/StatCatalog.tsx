'use client';

import Link from 'next/link';
import { useMemo, useState } from 'react';
import { Check, Search, X } from 'lucide-react';
import {
  ALL_STATS,
  CATEGORY_LABELS,
  filterStats,
  REPO_LINKS,
  type StatCategory,
  type StatEntry,
} from '@/lib/minetuner-data';

const FILTER_TABS: ('all' | StatCategory)[] = [
  'all',
  'performance',
  'player',
  'world',
  'position',
];

const TAB_COUNTS = new Map(
  FILTER_TABS.map((cat) => [
    cat,
    cat === 'all' ? ALL_STATS.length : ALL_STATS.filter((s) => s.category === cat).length,
  ])
);

function StatGroup({
  title,
  items,
  copiedToken,
  onCopy,
}: {
  title: string;
  items: StatEntry[];
  copiedToken: string | null;
  onCopy: (token: string) => void;
}) {
  if (items.length === 0) return null;

  return (
    <div>
      <div className="flex items-baseline justify-between border-b border-hairline-strong pb-2">
        <h3 className="font-display text-sm font-semibold text-ink">{title}</h3>
        <span className="font-mono text-[11px] text-ink-subtle tabular-nums">{items.length}</span>
      </div>
      <ul className="divide-y divide-hairline-soft">
        {items.map((stat) => {
          const isCopied = copiedToken === stat.token;
          return (
            <li key={stat.id}>
              <button
                type="button"
                onClick={() => onCopy(stat.token)}
                title={stat.notes}
                aria-label={`Copy token {${stat.token}} for ${stat.label}`}
                className="group flex w-full items-center justify-between gap-3 rounded px-2 py-1.5 -mx-2 text-left transition-colors duration-150 hover:bg-hover-wash focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent"
              >
                <span className="flex min-w-0 items-baseline gap-2">
                  <span className="truncate text-[13px] text-ink-secondary group-hover:text-ink">
                    {stat.label}
                  </span>
                  {(stat.graph || stat.optIn) && (
                    <span className="shrink-0 text-[10px] text-ink-subtle">
                      {[stat.graph ? 'graph' : null, stat.optIn ? 'GPU' : null]
                        .filter(Boolean)
                        .join(', ')}
                    </span>
                  )}
                </span>
                <span
                  className={`inline-flex shrink-0 items-center gap-1 font-mono text-xs transition-colors ${
                    isCopied
                      ? 'text-accent'
                      : 'text-ink-muted group-hover:text-accent'
                  }`}
                >
                  {isCopied ? (
                    <>
                      <Check className="h-3 w-3" />
                      Copied
                    </>
                  ) : (
                    `{${stat.token}}`
                  )}
                </span>
              </button>
            </li>
          );
        })}
      </ul>
    </div>
  );
}

export function StatCatalog() {
  const [category, setCategory] = useState<'all' | StatCategory>('all');
  const [query, setQuery] = useState('');
  const [onlyGraph, setOnlyGraph] = useState(false);
  const [copiedToken, setCopiedToken] = useState<string | null>(null);

  const filtered = useMemo(
    () =>
      filterStats(ALL_STATS, {
        category,
        query,
        onlyGraph,
        onlyThreshold: false,
        onlyDecimals: false,
      }),
    [category, query, onlyGraph]
  );

  const grouped = useMemo(() => {
    const map: Record<StatCategory, StatEntry[]> = {
      performance: [],
      player: [],
      world: [],
      position: [],
    };
    for (const stat of filtered) {
      map[stat.category].push(stat);
    }
    return map;
  }, [filtered]);

  const copyToken = async (token: string) => {
    const text = `{${token}}`;
    try {
      await navigator.clipboard.writeText(text);
      setCopiedToken(token);
      window.setTimeout(() => {
        setCopiedToken((prev) => (prev === token ? null : prev));
      }, 1400);
    } catch {
      setCopiedToken(null);
    }
  };

  const showAllLayout = category === 'all';

  return (
    <section
      id="stats"
      className="scroll-mt-16 border-b border-hairline py-14 md:py-16"
    >
      <div className="mx-auto max-w-[1200px] px-6">
        <div className="flex flex-col gap-3 md:flex-row md:items-end md:justify-between">
          <div>
            <h2
              className="font-display font-bold text-ink"
              style={{ fontSize: 'clamp(1.75rem, 3vw, 2.4rem)', textWrap: 'balance' }}
            >
              80 stats included
            </h2>
            <p className="mt-2 max-w-[54ch] text-sm leading-relaxed text-ink-muted md:text-base">
              Click any row to copy its Template Mode token. Hover over a row to read its
              description.
            </p>
          </div>
          <Link
            href={REPO_LINKS.docsStats}
            className="text-sm font-medium text-accent whitespace-nowrap hover:underline"
          >
            Stat reference docs
          </Link>
        </div>

        {/* Minimal underline filter bar + search */}
        <div className="mt-7 flex flex-col gap-3 border-b border-hairline pb-3 sm:flex-row sm:items-center sm:justify-between">
          <div role="tablist" aria-label="Stat categories" className="flex flex-wrap items-center gap-x-5 gap-y-2">
            {FILTER_TABS.map((cat) => {
              const count = TAB_COUNTS.get(cat);
              const active = cat === category;
              return (
                <button
                  key={cat}
                  type="button"
                  role="tab"
                  aria-selected={active}
                  onClick={() => setCategory(cat)}
                  className={`border-b-2 pb-1 text-xs font-medium whitespace-nowrap transition-colors ${
                    active
                      ? 'border-accent text-ink'
                      : 'border-transparent text-ink-muted hover:text-ink-secondary'
                  }`}
                >
                  {CATEGORY_LABELS[cat]}{' '}
                  <span className="ml-0.5 text-ink-subtle tabular-nums">{count}</span>
                </button>
              );
            })}
          </div>

          <div className="flex flex-wrap items-center gap-4">
            <label className="inline-flex items-center gap-1.5 text-xs text-ink-muted whitespace-nowrap">
              <input
                type="checkbox"
                checked={onlyGraph}
                onChange={(e) => setOnlyGraph(e.target.checked)}
                className="h-3.5 w-3.5 accent-accent-bg"
              />
              Graphable only
            </label>
            <div className="relative w-48 sm:w-52">
              <Search className="pointer-events-none absolute left-2.5 top-1/2 h-3.5 w-3.5 -translate-y-1/2 text-ink-subtle" />
              <input
                type="search"
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                aria-label="Search stats"
                placeholder="Search stats"
                className="w-full rounded-md border border-hairline-strong bg-surface py-1.5 pl-8 pr-7 text-xs text-ink placeholder:text-ink-subtle focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent"
              />
              {query && (
                <button
                  type="button"
                  onClick={() => setQuery('')}
                  aria-label="Clear search"
                  className="absolute right-2 top-1/2 -translate-y-1/2 text-ink-subtle hover:text-ink"
                >
                  <X className="h-3.5 w-3.5" />
                </button>
              )}
            </div>
          </div>
        </div>

        {/* Clean grouped reference directory — zero heavy bordered cards */}
        {filtered.length === 0 ? (
          <div className="py-12 text-center">
            <p className="text-sm font-medium text-ink">
              No stats match &quot;{query}&quot;
            </p>
            <button
              type="button"
              onClick={() => {
                setCategory('all');
                setQuery('');
                setOnlyGraph(false);
              }}
              className="mt-3 text-xs font-medium text-accent hover:underline"
            >
              Reset filters and show all 80 stats
            </button>
          </div>
        ) : showAllLayout ? (
          <div className="mt-7 grid grid-cols-1 gap-x-10 gap-y-8 md:grid-cols-2 lg:grid-cols-3">
            <StatGroup
              title="Performance"
              items={grouped.performance}
              copiedToken={copiedToken}
              onCopy={copyToken}
            />
            <div className="space-y-8">
              <StatGroup
                title="Player"
                items={grouped.player}
                copiedToken={copiedToken}
                onCopy={copyToken}
              />
              <p className="text-xs leading-relaxed text-ink-subtle">
                Stats labeled <span className="font-medium text-ink-muted">graph</span> can render
                as rolling sparklines. Stats labeled{' '}
                <span className="font-medium text-ink-muted">GPU</span> need a{' '}
                <Link
                  href={REPO_LINKS.docsSensors}
                  className="text-ink-secondary underline decoration-hairline-strong underline-offset-2 hover:text-accent"
                >
                  GPU source
                </Link>{' '}
                turned on.
              </p>
            </div>
            <div className="space-y-8 md:col-span-2 lg:col-span-1">
              <StatGroup
                title="World"
                items={grouped.world}
                copiedToken={copiedToken}
                onCopy={copyToken}
              />
              <StatGroup
                title="Position"
                items={grouped.position}
                copiedToken={copiedToken}
                onCopy={copyToken}
              />
            </div>
          </div>
        ) : (
          <div className="mt-7 grid grid-cols-1 gap-x-10 gap-y-1 sm:grid-cols-2 lg:grid-cols-3">
            {filtered.map((stat) => {
              const isCopied = copiedToken === stat.token;
              return (
                <button
                  key={stat.id}
                  type="button"
                  onClick={() => copyToken(stat.token)}
                  title={stat.notes}
                  aria-label={`Copy token {${stat.token}} for ${stat.label}`}
                  className="group flex items-center justify-between gap-3 border-b border-hairline-soft px-2 py-2 text-left transition-colors duration-150 hover:bg-hover-wash focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent"
                >
                  <span className="flex min-w-0 items-baseline gap-2">
                    <span className="truncate text-[13px] text-ink-secondary group-hover:text-ink">
                      {stat.label}
                    </span>
                    {(stat.graph || stat.optIn) && (
                      <span className="shrink-0 text-[10px] text-ink-subtle">
                        {[stat.graph ? 'graph' : null, stat.optIn ? 'GPU' : null]
                          .filter(Boolean)
                          .join(', ')}
                      </span>
                    )}
                  </span>
                  <span
                    className={`inline-flex shrink-0 items-center gap-1 font-mono text-xs transition-colors ${
                      isCopied
                        ? 'text-accent'
                        : 'text-ink-muted group-hover:text-accent'
                    }`}
                  >
                    {isCopied ? (
                      <>
                        <Check className="h-3 w-3" />
                        Copied
                      </>
                    ) : (
                      `{${stat.token}}`
                    )}
                  </span>
                </button>
              );
            })}
          </div>
        )}
      </div>
    </section>
  );
}
