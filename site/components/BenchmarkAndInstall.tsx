'use client';

import Link from 'next/link';
import { useState } from 'react';
import { ArrowUpRight, Check, Copy } from 'lucide-react';
import { MOD_META, REPO_LINKS, SAMPLE_BENCHMARK } from '@/lib/minetuner-data';
import { SparklineGraph } from './SparklineGraph';

type BenchView = 'plot' | 'summary' | 'csv';

const extLinkClass =
  'text-ink underline decoration-hairline-strong underline-offset-4 transition-colors hover:text-accent hover:decoration-accent';

export function BenchmarkAndInstall() {
  const [benchView, setBenchView] = useState<BenchView>('plot');
  const [copied, setCopied] = useState<'summary' | 'csv' | null>(null);

  const handleCopy = (kind: 'summary' | 'csv') => {
    const text = kind === 'summary' ? SAMPLE_BENCHMARK.summaryText : SAMPLE_BENCHMARK.csvPreview;
    if (typeof navigator !== 'undefined' && navigator.clipboard) {
      navigator.clipboard.writeText(text).catch(() => {});
    }
    setCopied(kind);
    window.setTimeout(() => setCopied((prev) => (prev === kind ? null : prev)), 1600);
  };

  return (
    <>
      {/* Benchmark Mode */}
      <section
        id="benchmark"
        className="scroll-mt-16 border-b border-hairline py-14 md:py-16"
      >
        <div className="mx-auto max-w-[1200px] px-6">
          <div className="grid grid-cols-1 gap-10 lg:grid-cols-12 lg:items-start">
            {/* Left: How it works, controls, and practical limits */}
            <div className="lg:col-span-5">
              <h2
                className="font-display font-bold text-ink"
                style={{ fontSize: 'clamp(1.75rem, 3vw, 2.4rem)', textWrap: 'balance' }}
              >
                Benchmark your game
              </h2>
              <p className="mt-3 text-sm leading-relaxed text-ink-muted md:text-base">
                Run a standalone performance test to measure how a shader, mod, or setting changes
                FPS. Results stay frozen after you stop a run, so you can read them without rolling
                HUD updates.
              </p>

              {/* Real controls from docs/usage */}
              <dl className="mt-6 divide-y divide-hairline border-y border-hairline text-sm">
                <div className="flex flex-col gap-1 py-3 sm:flex-row sm:items-baseline sm:justify-between sm:gap-4">
                  <dt className="font-medium text-ink">Open screen</dt>
                  <dd className="font-mono text-xs text-accent">/minetuner benchmark</dd>
                </div>
                <div className="flex flex-col gap-1 py-3 sm:flex-row sm:items-baseline sm:justify-between sm:gap-4">
                  <dt className="font-medium text-ink">Start or stop</dt>
                  <dd className="text-xs text-ink-muted sm:text-right">
                    On-screen buttons or optional keybinds
                  </dd>
                </div>
                <div className="flex flex-col gap-1 py-3 sm:flex-row sm:items-baseline sm:justify-between sm:gap-4">
                  <dt className="font-medium text-ink">Save folder</dt>
                  <dd className="font-mono text-xs text-ink-secondary sm:text-right">
                    minetuner/benchmarks/
                  </dd>
                </div>
              </dl>

              {/* Real caveats from BenchmarkSession.java */}
              <ul className="mt-5 space-y-2 text-xs leading-relaxed text-ink-muted">
                <li>
                  <span className="font-medium text-ink-secondary">Low percentiles.</span> 1% Low
                  requires 200 frames, and 0.1% Low requires 2,000 frames. Shorter runs display
                  N/A.
                </li>
                <li>
                  <span className="font-medium text-ink-secondary">CPU and GPU readings.</span> CPU
                  reports normalized JVM process load, which differs from Task Manager totals. GPU
                  readings require{' '}
                  <Link
                    href={REPO_LINKS.docsSensors}
                    className={extLinkClass}
                  >
                    LibreHardwareMonitor
                  </Link>
                  .
                </li>
                <li>
                  <span className="font-medium text-ink-secondary">Long runs.</span> Samples save in
                  the background. A run stops on its own at 432,000 frames, which is about 30
                  minutes at 240 FPS.
                </li>
              </ul>

              <div className="mt-5">
                <Link
                  href={`${REPO_LINKS.docsUsage}#benchmark`}
                  className="inline-flex items-center gap-1.5 text-sm font-medium text-accent transition-opacity hover:opacity-80"
                >
                  Benchmark guide
                  <ArrowUpRight className="h-3.5 w-3.5" />
                </Link>
              </div>
            </div>

            {/* Right: Real BenchmarkGuiScreen result preview (Charts / summary.txt / samples.csv) */}
            <div className="overflow-hidden rounded-xl border border-hairline bg-surface lg:col-span-7">
              <div className="flex flex-wrap items-center justify-between gap-2 border-b border-hairline px-4 py-2.5">
                <div
                  role="tablist"
                  aria-label="Example benchmark output"
                  className="flex items-center gap-1"
                >
                  {(
                    [
                      { id: 'plot', label: 'Charts' },
                      { id: 'summary', label: 'summary.txt' },
                      { id: 'csv', label: 'samples.csv' },
                    ] as const
                  ).map((tab) => (
                    <button
                      key={tab.id}
                      type="button"
                      role="tab"
                      aria-selected={benchView === tab.id}
                      onClick={() => setBenchView(tab.id)}
                      className={`rounded px-3 py-1 text-xs font-medium whitespace-nowrap transition-colors ${
                        benchView === tab.id
                          ? 'bg-accent-bg text-accent-ink'
                          : 'text-ink-muted hover:text-ink'
                      }`}
                    >
                      {tab.label}
                    </button>
                  ))}
                </div>
                <span className="font-mono text-[11px] text-ink-subtle tabular-nums">
                  Example, {SAMPLE_BENCHMARK.duration}, {SAMPLE_BENCHMARK.samples.toLocaleString()}{' '}
                  frames
                </span>
              </div>

              {/* Headline metrics strip matching BenchmarkReport.writeSummary */}
              <dl className="grid grid-cols-2 gap-4 border-b border-hairline-soft px-5 py-4 tabular-nums sm:grid-cols-4">
                <div>
                  <dt className="text-[11px] text-ink-muted">Average FPS</dt>
                  <dd className="mt-0.5 font-display text-xl font-bold text-accent">
                    {SAMPLE_BENCHMARK.avgFps}
                  </dd>
                </div>
                <div>
                  <dt className="text-[11px] text-ink-muted">1% Low</dt>
                  <dd className="mt-0.5 font-display text-xl font-bold text-ink">
                    {SAMPLE_BENCHMARK.low1Fps}
                  </dd>
                </div>
                <div>
                  <dt className="text-[11px] text-ink-muted">0.1% Low</dt>
                  <dd className="mt-0.5 font-display text-xl font-bold text-ink">
                    {SAMPLE_BENCHMARK.low01Fps}
                  </dd>
                </div>
                <div>
                  <dt className="text-[11px] text-ink-muted">CPU and GPU</dt>
                  <dd className="mt-0.5 font-mono text-sm font-semibold">
                    <span className="text-cpu">{SAMPLE_BENCHMARK.avgCpu}</span>
                    <span className="mx-1 text-ink-subtle">/</span>
                    <span className="text-gpu">{SAMPLE_BENCHMARK.avgGpu}</span>
                  </dd>
                </div>
              </dl>

              <div className="p-5">
                {benchView === 'plot' && (
                  <div className="space-y-4">
                    <div>
                      <div className="flex flex-wrap items-center justify-between gap-2 pb-1.5 text-xs tabular-nums">
                        <span className="font-medium text-ink-secondary">
                          Frametime, <span className="font-normal text-ink-subtle">lower is smoother</span>
                        </span>
                        <span className="font-mono text-[11px] text-ink-muted">
                          average {SAMPLE_BENCHMARK.avgFrametimeMs} ms, range{' '}
                          {SAMPLE_BENCHMARK.minFrametimeMs} to {SAMPLE_BENCHMARK.maxFrametimeMs} ms
                        </span>
                      </div>
                      <SparklineGraph
                        values={SAMPLE_BENCHMARK.frametimeSeries}
                        width={620}
                        height={88}
                        fluid
                        colorMode="per_segment_threshold"
                        goodMin={8.0}
                        warnMin={10.5}
                        lowerIsBetter
                        showGridlines
                        showPeakMarkers
                        label="benchmark-ft"
                        ariaLabel="Example benchmark frametime chart"
                      />
                    </div>

                    <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
                      <div>
                        <div className="flex items-center justify-between gap-2 pb-1.5 text-xs tabular-nums">
                          <span className="font-medium text-ink-secondary">Process CPU</span>
                          <span className="font-mono text-[11px] text-cpu">
                            {SAMPLE_BENCHMARK.avgCpu} average
                          </span>
                        </div>
                        <SparklineGraph
                          values={SAMPLE_BENCHMARK.cpuSeries}
                          width={300}
                          height={64}
                          fluid
                          colorMode="fixed_accent"
                          accentColor="var(--mt-chart-cpu)"
                          showGridlines
                          showPeakMarkers={false}
                          label="benchmark-cpu"
                          ariaLabel="Example benchmark process CPU chart"
                        />
                      </div>

                      <div>
                        <div className="flex items-center justify-between gap-2 pb-1.5 text-xs tabular-nums">
                          <span className="font-medium text-ink-secondary">GPU Usage</span>
                          <span className="font-mono text-[11px] text-gpu">
                            {SAMPLE_BENCHMARK.avgGpu} average
                          </span>
                        </div>
                        <SparklineGraph
                          values={SAMPLE_BENCHMARK.gpuSeries}
                          width={300}
                          height={64}
                          fluid
                          colorMode="fixed_accent"
                          accentColor="var(--mt-chart-gpu)"
                          showGridlines
                          showPeakMarkers={false}
                          label="benchmark-gpu"
                          ariaLabel="Example benchmark GPU usage chart"
                        />
                      </div>
                    </div>
                  </div>
                )}

                {benchView === 'summary' && (
                  <div>
                    <div className="mb-2 flex items-center justify-between gap-2">
                      <span className="font-mono text-[11px] text-ink-subtle">
                        .minecraft/minetuner/benchmarks/{SAMPLE_BENCHMARK.folderName}/summary.txt
                      </span>
                      <button
                        type="button"
                        onClick={() => handleCopy('summary')}
                        className="inline-flex items-center gap-1 rounded px-2 py-1 text-[11px] text-ink-muted transition-colors hover:bg-hover-wash hover:text-ink"
                      >
                        {copied === 'summary' ? (
                          <Check className="h-3 w-3 text-accent" />
                        ) : (
                          <Copy className="h-3 w-3" />
                        )}
                        {copied === 'summary' ? 'Copied' : 'Copy'}
                      </button>
                    </div>
                    <pre className="overflow-x-auto rounded-md border border-hairline bg-surface-well p-4 font-mono text-xs leading-relaxed text-ink-secondary">
                      {SAMPLE_BENCHMARK.summaryText}
                    </pre>
                  </div>
                )}

                {benchView === 'csv' && (
                  <div>
                    <div className="mb-2 flex items-center justify-between gap-2">
                      <span className="font-mono text-[11px] text-ink-subtle">
                        .minecraft/minetuner/benchmarks/{SAMPLE_BENCHMARK.folderName}/samples.csv
                      </span>
                      <button
                        type="button"
                        onClick={() => handleCopy('csv')}
                        className="inline-flex items-center gap-1 rounded px-2 py-1 text-[11px] text-ink-muted transition-colors hover:bg-hover-wash hover:text-ink"
                      >
                        {copied === 'csv' ? (
                          <Check className="h-3 w-3 text-accent" />
                        ) : (
                          <Copy className="h-3 w-3" />
                        )}
                        {copied === 'csv' ? 'Copied' : 'Copy'}
                      </button>
                    </div>
                    <pre className="overflow-x-auto rounded-md border border-hairline bg-surface-well p-4 font-mono text-xs leading-relaxed text-ink-secondary">
                      {SAMPLE_BENCHMARK.csvPreview}
                    </pre>
                    <p className="mt-2.5 text-[11px] text-ink-subtle">
                      Each row records one rendered frame. Blank CPU and GPU cells mean no reading
                      was available, so spreadsheet averages skip them instead of counting zero.
                    </p>
                  </div>
                )}
              </div>
            </div>
          </div>
        </div>
      </section>

      {/* Getting started — clean 2-column split with dependency hyperlinks */}
      <section id="install" className="scroll-mt-16 py-14 md:py-16">
        <div className="mx-auto max-w-[1200px] px-6">
          <div className="grid grid-cols-1 gap-10 lg:grid-cols-12 lg:items-start">
            <div className="lg:col-span-5">
              <h2
                className="font-display font-bold text-ink"
                style={{ fontSize: 'clamp(1.75rem, 3vw, 2.4rem)', textWrap: 'balance' }}
              >
                Getting started
              </h2>
              <p className="mt-2.5 text-sm leading-relaxed text-ink-muted md:text-base">
                Built for Minecraft {MOD_META.minecraftMin} on Fabric. Tested on Minecraft{' '}
                {MOD_META.minecraftTarget}.
              </p>

              <div className="mt-6 flex flex-wrap items-center gap-2.5">
                <a
                  href={REPO_LINKS.modrinth}
                  target="_blank"
                  rel="noreferrer"
                  className="inline-flex min-h-[40px] items-center gap-1.5 rounded-md bg-accent-bg px-4 py-2 text-sm font-semibold text-accent-ink whitespace-nowrap transition-opacity hover:opacity-90"
                >
                  Modrinth
                  <ArrowUpRight className="h-4 w-4" />
                </a>
                <a
                  href={REPO_LINKS.curseforge}
                  target="_blank"
                  rel="noreferrer"
                  className="inline-flex min-h-[40px] items-center gap-1.5 rounded-md border border-hairline-strong bg-surface px-4 py-2 text-sm font-medium text-ink whitespace-nowrap transition-colors hover:border-ink-subtle"
                >
                  CurseForge
                  <ArrowUpRight className="h-3.5 w-3.5" />
                </a>
                <a
                  href={REPO_LINKS.releases}
                  target="_blank"
                  rel="noreferrer"
                  className="inline-flex min-h-[40px] items-center gap-1.5 rounded-md border border-hairline-strong bg-surface px-4 py-2 text-sm font-medium text-ink whitespace-nowrap transition-colors hover:border-ink-subtle"
                >
                  GitHub
                  <ArrowUpRight className="h-3.5 w-3.5" />
                </a>
              </div>
            </div>

            <ol className="divide-y divide-hairline border-y border-hairline lg:col-span-7">
              <li className="flex gap-4 py-5">
                <span className="mt-0.5 font-mono text-xs text-accent tabular-nums">01</span>
                <div className="min-w-0">
                  <h3 className="font-display text-base font-semibold text-ink">
                    Install requirements
                  </h3>
                  <p className="mt-1.5 text-sm leading-relaxed text-ink-muted">
                    Install{' '}
                    <a
                      href={REPO_LINKS.fabricLoader}
                      target="_blank"
                      rel="noreferrer"
                      className={extLinkClass}
                    >
                      Fabric Loader
                    </a>{' '}
                    {MOD_META.loaderMin},{' '}
                    <a
                      href={REPO_LINKS.fabricApi}
                      target="_blank"
                      rel="noreferrer"
                      className={extLinkClass}
                    >
                      Fabric API
                    </a>
                    ,{' '}
                    <a
                      href={REPO_LINKS.clothConfig}
                      target="_blank"
                      rel="noreferrer"
                      className={extLinkClass}
                    >
                      Cloth Config API
                    </a>
                    , and{' '}
                    <a
                      href={REPO_LINKS.javaDownload}
                      target="_blank"
                      rel="noreferrer"
                      className={extLinkClass}
                    >
                      Java {MOD_META.javaMin}
                    </a>
                    .{' '}
                    <a
                      href={REPO_LINKS.modMenu}
                      target="_blank"
                      rel="noreferrer"
                      className={extLinkClass}
                    >
                      ModMenu
                    </a>{' '}
                    is optional.
                  </p>
                </div>
              </li>

              <li className="flex gap-4 py-5">
                <span className="mt-0.5 font-mono text-xs text-accent tabular-nums">02</span>
                <div className="min-w-0">
                  <h3 className="font-display text-base font-semibold text-ink">
                    Add the mod
                  </h3>
                  <p className="mt-1.5 text-sm leading-relaxed text-ink-muted">
                    Download the mod jar from{' '}
                    <a
                      href={REPO_LINKS.modrinth}
                      target="_blank"
                      rel="noreferrer"
                      className={extLinkClass}
                    >
                      Modrinth
                    </a>
                    ,{' '}
                    <a
                      href={REPO_LINKS.curseforge}
                      target="_blank"
                      rel="noreferrer"
                      className={extLinkClass}
                    >
                      CurseForge
                    </a>
                    , or{' '}
                    <a
                      href={REPO_LINKS.releases}
                      target="_blank"
                      rel="noreferrer"
                      className={extLinkClass}
                    >
                      GitHub Releases
                    </a>
                    . Place it in{' '}
                    <code className="font-mono text-xs text-ink-secondary">.minecraft/mods</code>, or
                    install it through a mod launcher.
                  </p>
                </div>
              </li>

              <li className="flex gap-4 py-5">
                <span className="mt-0.5 font-mono text-xs text-accent tabular-nums">03</span>
                <div className="min-w-0">
                  <h3 className="font-display text-base font-semibold text-ink">
                    Press H in-game
                  </h3>
                  <p className="mt-1.5 text-sm leading-relaxed text-ink-muted">
                    Drag stat lists where you want them, right-click a list to change its stats or
                    theme, and press Esc to save.
                  </p>
                </div>
              </li>
            </ol>
          </div>
        </div>
      </section>
    </>
  );
}
