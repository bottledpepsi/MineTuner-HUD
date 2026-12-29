'use client';

import { useMemo } from 'react';
import type { GraphColorMode } from '@/lib/minetuner-data';
import { thresholdColor } from '@/lib/template-engine';

interface SparklineGraphProps {
  values: number[];
  width?: number;
  height?: number;
  colorMode: GraphColorMode;
  accentColor?: string;
  goodMin?: number;
  warnMin?: number;
  lowerIsBetter?: boolean;
  showGridlines?: boolean;
  showPeakMarkers?: boolean;
  showPanelBackground?: boolean;
  smoothing?: number;
  label?: string;
  ariaLabel?: string;
  fluid?: boolean;
  variant?: 'themed' | 'ingame';
}

function applySmoothing(values: number[], windowSize: number): number[] {
  if (windowSize <= 1 || values.length < 2) return values;
  const out: number[] = [];
  for (let i = 0; i < values.length; i++) {
    const start = Math.max(0, i - windowSize + 1);
    let sum = 0;
    for (let j = start; j <= i; j++) sum += values[j];
    out.push(sum / (i - start + 1));
  }
  return out;
}

function gradientRampColor(ratio: number, isThemed: boolean): string {
  const t = Math.max(0, Math.min(1, ratio));
  if (t < 0.33) return isThemed ? 'var(--mt-chart-blue)' : '#60A5FA';
  if (t < 0.66) return isThemed ? 'var(--mt-chart-good)' : '#55FF55';
  if (t < 0.85) return isThemed ? 'var(--mt-chart-warn)' : '#F5C542';
  return isThemed ? 'var(--mt-chart-bad)' : '#FF5555';
}

function themedThresholdColor(
  value: number,
  goodMin: number,
  warnMin: number,
  lowerIsBetter = false
): string {
  if (lowerIsBetter) {
    if (value <= goodMin) return 'var(--mt-chart-good)';
    if (value <= warnMin) return 'var(--mt-chart-warn)';
    return 'var(--mt-chart-bad)';
  }
  if (value >= goodMin) return 'var(--mt-chart-good)';
  if (value >= warnMin) return 'var(--mt-chart-warn)';
  return 'var(--mt-chart-bad)';
}

export function SparklineGraph({
  values,
  width = 128,
  height = 30,
  colorMode,
  accentColor,
  goodMin = 60,
  warnMin = 30,
  lowerIsBetter = false,
  showGridlines = true,
  showPeakMarkers = true,
  showPanelBackground = true,
  smoothing = 0,
  label,
  ariaLabel,
  fluid = false,
  variant = 'themed',
}: SparklineGraphProps) {
  const isThemed = variant === 'themed';
  const data = useMemo(() => {
    const smoothed = applySmoothing(values, smoothing);
    if (smoothed.length < 2) return null;
    let min = smoothed[0];
    let max = smoothed[0];
    let minIdx = 0;
    let maxIdx = 0;
    for (let i = 1; i < smoothed.length; i++) {
      if (smoothed[i] < min) {
        min = smoothed[i];
        minIdx = i;
      }
      if (smoothed[i] > max) {
        max = smoothed[i];
        maxIdx = i;
      }
    }
    const span = max - min || 1;
    const padY = 3;
    const usableH = height - padY * 2;
    const pts = smoothed.map((val, idx) => {
      const x = (idx / (smoothed.length - 1)) * width;
      const y = padY + (1 - (val - min) / span) * usableH;
      return { x, y, val };
    });
    const latest = smoothed[smoothed.length - 1];
    return { pts, min, max, minIdx, maxIdx, latest };
  }, [values, width, height, smoothing]);

  if (!data) return null;

  const fallbackAccent = isThemed ? 'var(--mt-chart-good)' : '#55FF55';
  const resolveThreshold = isThemed ? themedThresholdColor : thresholdColor;
  const currentColor =
    colorMode === 'fixed_accent'
      ? (accentColor ?? fallbackAccent)
      : resolveThreshold(data.latest, goodMin, warnMin, lowerIsBetter);

  // Per-segment mode draws one path per colour; the other modes draw a single polyline.
  const segmentPaths = new Map<string, string>();
  let polyline = '';
  if (colorMode === 'per_segment_threshold') {
    for (let i = 1; i < data.pts.length; i++) {
      const prev = data.pts[i - 1];
      const pt = data.pts[i];
      const color = resolveThreshold(pt.val, goodMin, warnMin, lowerIsBetter);
      const segment = `M${prev.x.toFixed(1)} ${prev.y.toFixed(1)}L${pt.x.toFixed(1)} ${pt.y.toFixed(1)}`;
      segmentPaths.set(color, (segmentPaths.get(color) ?? '') + segment);
    }
  } else {
    polyline = data.pts.map((p) => `${p.x.toFixed(1)},${p.y.toFixed(1)}`).join(' ');
  }
  const gradId = `mt-grad-${(label ?? 'plot').replace(/[^a-zA-Z0-9]/g, '')}`;

  const panelBg = showPanelBackground
    ? isThemed
      ? 'var(--mt-chart-bg)'
      : '#0F141C'
    : 'transparent';
  const panelBorder = showPanelBackground
    ? isThemed
      ? '1px solid var(--mt-chart-border)'
      : '1px solid rgba(155, 169, 190, 0.22)'
    : 'none';
  const gridStroke = isThemed ? 'var(--mt-chart-grid)' : 'rgba(155, 169, 190, 0.16)';

  return (
    <div
      className="relative shrink-0 overflow-hidden rounded"
      style={{
        width: fluid ? '100%' : width,
        height,
        backgroundColor: panelBg,
        border: panelBorder,
      }}
    >
      <svg
        width={fluid ? '100%' : width}
        height={height}
        viewBox={`0 0 ${width} ${height}`}
        preserveAspectRatio={fluid ? 'none' : undefined}
        role="img"
        aria-label={ariaLabel ?? `${label ?? 'Performance'} rolling sparkline`}
        className="block"
      >
        {colorMode === 'gradient' && (
          <defs>
            <linearGradient id={gradId} x1="0%" y1="100%" x2="0%" y2="0%">
              <stop offset="0%" stopColor={isThemed ? 'var(--mt-chart-blue)' : '#60A5FA'} />
              <stop offset="38%" stopColor={isThemed ? 'var(--mt-chart-good)' : '#55FF55'} />
              <stop offset="72%" stopColor={isThemed ? 'var(--mt-chart-warn)' : '#F5C542'} />
              <stop offset="100%" stopColor={isThemed ? 'var(--mt-chart-bad)' : '#FF5555'} />
            </linearGradient>
          </defs>
        )}

        {showGridlines && (
          <g stroke={gridStroke} strokeWidth="1" strokeDasharray="2 2">
            <line x1="0" y1={height * 0.25} x2={width} y2={height * 0.25} />
            <line x1="0" y1={height * 0.5} x2={width} y2={height * 0.5} />
            <line x1="0" y1={height * 0.75} x2={width} y2={height * 0.75} />
          </g>
        )}

        {colorMode === 'per_segment_threshold' ? (
          <g fill="none" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round">
            {Array.from(segmentPaths, ([color, d]) => (
              <path key={color} d={d} stroke={color} />
            ))}
          </g>
        ) : colorMode === 'gradient' ? (
          <polyline
            fill="none"
            stroke={`url(#${gradId})`}
            strokeWidth="1.5"
            strokeLinecap="round"
            strokeLinejoin="round"
            points={polyline}
          />
        ) : (
          <polyline
            fill="none"
            stroke={currentColor}
            strokeWidth="1.5"
            strokeLinecap="round"
            strokeLinejoin="round"
            points={polyline}
          />
        )}

        {showPeakMarkers && (
          <g>
            <circle
              cx={data.pts[data.maxIdx].x}
              cy={data.pts[data.maxIdx].y}
              r="2"
              fill={
                colorMode === 'gradient'
                  ? gradientRampColor(1, isThemed)
                  : lowerIsBetter
                    ? isThemed
                      ? 'var(--mt-chart-bad)'
                      : '#FF5555'
                    : isThemed
                      ? 'var(--mt-chart-good)'
                      : '#55FF55'
              }
            />
            <circle
              cx={data.pts[data.minIdx].x}
              cy={data.pts[data.minIdx].y}
              r="2"
              fill={
                colorMode === 'gradient'
                  ? gradientRampColor(0, isThemed)
                  : lowerIsBetter
                    ? isThemed
                      ? 'var(--mt-chart-good)'
                      : '#55FF55'
                    : isThemed
                      ? 'var(--mt-chart-warn)'
                      : '#F5C542'
              }
            />
          </g>
        )}
      </svg>
    </div>
  );
}
