'use client';

import { useEffect, useRef } from 'react';
import type { GraphColorMode } from '@/lib/minetuner-data';

export type GraphValueDisplay = 'none' | 'current' | 'min_current_max';

interface AuthenticHudGraphProps {
  values: number[];
  /** Logical Minecraft GUI pixels (default 80x28 in MineTunerConfig.GraphStyle). */
  mcWidth?: number;
  mcHeight?: number;
  /** Integer pixel magnification (default 2 = crisp 2x GUI scale look). */
  guiScale?: number;
  label: string;
  currentColor: string;
  colorMode: GraphColorMode;
  accentColor?: string;
  scaleMin: number;
  scaleMax: number;
  goodCutoff: number;
  warnCutoff: number;
  lowerIsBetter?: boolean;
  showPanelBackground?: boolean;
  showGridlines?: boolean;
  showPeakMarkers?: boolean;
  valueDisplay?: GraphValueDisplay;
  formatAxis?: (v: number) => string;
  textShadow?: boolean;
  ariaLabel?: string;
}

const GRADIENT_STOPS: [number, number, number][] = [
  [0x40, 0x80, 0xff],
  [0x55, 0xff, 0x55],
  [0xff, 0xff, 0x55],
  [0xff, 0x55, 0x55],
];

const GRIDLINES = [0.25, 0.5, 0.75];

function hexToRgb(hex: string): [number, number, number] {
  const clean = hex.replace('#', '');
  const full = clean.length === 3 ? clean.split('').map((c) => c + c).join('') : clean;
  const n = Number.parseInt(full, 16);
  if (Number.isNaN(n)) return [0x55, 0xff, 0x55];
  return [(n >> 16) & 0xff, (n >> 8) & 0xff, n & 0xff];
}

/** Exact port of ColorMath.brighten (+35% toward white). */
function brightenRgb([r, g, b]: [number, number, number]): [number, number, number] {
  return [
    Math.min(255, r + Math.floor(((255 - r) * 35) / 100)),
    Math.min(255, g + Math.floor(((255 - g) * 35) / 100)),
    Math.min(255, b + Math.floor(((255 - b) * 35) / 100)),
  ];
}

function rgba([r, g, b]: [number, number, number], alphaByte: number): string {
  return `rgba(${r}, ${g}, ${b}, ${(alphaByte / 255).toFixed(3)})`;
}

function thresholdHex(
  value: number,
  goodCutoff: number,
  warnCutoff: number,
  lowerIsBetter: boolean
): string {
  if (lowerIsBetter) {
    if (value <= goodCutoff) return '#55FF55';
    if (value <= warnCutoff) return '#FFFF55';
    return '#FF5555';
  }
  if (value >= goodCutoff) return '#55FF55';
  if (value >= warnCutoff) return '#FFFF55';
  return '#FF5555';
}

function gradientRgb(value: number, scaleMin: number, scaleMax: number): [number, number, number] {
  const range = scaleMax - scaleMin;
  const rawT = range > 1e-4 ? (value - scaleMin) / range : 0.5;
  const t = Math.max(0, Math.min(1, rawT));
  const scaled = t * (GRADIENT_STOPS.length - 1);
  const idx = Math.min(GRADIENT_STOPS.length - 2, Math.floor(scaled));
  const localT = scaled - idx;
  const a = GRADIENT_STOPS[idx];
  const b = GRADIENT_STOPS[idx + 1];
  return [
    Math.round(a[0] + (b[0] - a[0]) * localT),
    Math.round(a[1] + (b[1] - a[1]) * localT),
    Math.round(a[2] + (b[2] - a[2]) * localT),
  ];
}

export function AuthenticHudGraph({
  values,
  mcWidth = 96,
  mcHeight = 28,
  guiScale = 2,
  label,
  currentColor,
  colorMode,
  accentColor = '#55FF55',
  scaleMin,
  scaleMax,
  goodCutoff,
  warnCutoff,
  lowerIsBetter = false,
  showPanelBackground = true,
  showGridlines = true,
  showPeakMarkers = true,
  valueDisplay = 'current',
  formatAxis = (v) => String(Math.round(v)),
  textShadow = false,
  ariaLabel,
}: AuthenticHudGraphProps) {
  const canvasRef = useRef<HTMLCanvasElement>(null);

  useEffect(() => {
    const canvas = canvasRef.current;
    if (!canvas) return;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;

    const w = Math.max(20, Math.round(mcWidth));
    const h = Math.max(10, Math.round(mcHeight));
    if (canvas.width !== w) canvas.width = w;
    if (canvas.height !== h) canvas.height = h;
    ctx.imageSmoothingEnabled = false;
    ctx.clearRect(0, 0, w, h);

    // Frame fill & 1px outline (exact GraphRenderer.drawGraph colors)
    if (showPanelBackground) {
      ctx.fillStyle = 'rgba(255, 255, 255, 0.188)'; // 0x30FFFFFF
      ctx.fillRect(0, 0, w, h);
      ctx.fillStyle = 'rgba(255, 255, 255, 0.376)'; // 0x60FFFFFF
    } else {
      ctx.fillStyle = 'rgba(255, 255, 255, 0.251)'; // 0x40FFFFFF
    }
    ctx.fillRect(0, 0, w, 1);
    ctx.fillRect(0, h - 1, w, 1);
    ctx.fillRect(0, 1, 1, h - 2);
    ctx.fillRect(w - 1, 1, 1, h - 2);

    const plotX = 1;
    const plotY = 1;
    const plotW = w - 2;
    const plotH = h - 2;
    const n = values.length;
    if (plotW <= 0 || plotH <= 0 || n === 0) return;

    // Dotted horizontal gridlines at 25%, 50%, 75% (1px dot every 3px, 0x25FFFFFF)
    if (showGridlines && plotH >= 12) {
      ctx.fillStyle = 'rgba(255, 255, 255, 0.145)';
      for (const frac of GRIDLINES) {
        const gy = plotY + Math.round(plotH * (1 - frac));
        for (let dx = 0; dx < plotW; dx += 3) {
          ctx.fillRect(plotX + dx, gy, 1, 1);
        }
      }
    }

    const range = Math.max(1e-4, scaleMax - scaleMin);
    const colTopY = new Array<number>(plotW);
    const colRgb = new Array<[number, number, number]>(plotW);

    // These two modes use one colour for every column, so convert it and build its styles once.
    const flatRgb =
      colorMode === 'current_threshold'
        ? hexToRgb(currentColor)
        : colorMode === 'fixed_accent'
          ? hexToRgb(accentColor)
          : null;
    const flatStyles = flatRgb && {
      top: rgba(flatRgb, 0xc8),
      bottom: rgba(flatRgb, 0x60),
      cap: rgba(brightenRgb(flatRgb), 0xff),
    };

    for (let col = 0; col < plotW; col++) {
      const t = n <= 1 ? 0 : (col / Math.max(1, plotW - 1)) * (n - 1);
      const i0 = Math.floor(t);
      const i1 = Math.min(n - 1, i0 + 1);
      const frac = t - i0;
      const v = values[i0] + (values[i1] - values[i0]) * frac;
      const norm = Math.max(0, Math.min(1, (v - scaleMin) / range));
      const barH = Math.max(1, Math.round(norm * (plotH - 1)));
      colTopY[col] = plotY + plotH - barH;

      const sIdx = Math.round(t);
      const sv = values[Math.max(0, Math.min(n - 1, sIdx))];
      if (flatRgb) {
        colRgb[col] = flatRgb;
      } else if (colorMode === 'per_segment_threshold') {
        colRgb[col] = hexToRgb(thresholdHex(sv, goodCutoff, warnCutoff, lowerIsBetter));
      } else {
        colRgb[col] = gradientRgb(sv, scaleMin, scaleMax);
      }
    }

    // Pass 1: Two-tone vertical split fill (top half 0xC8, bottom half 0x60)
    const baseY = plotY + plotH;
    for (let col = 0; col < plotW; col++) {
      const topY = colTopY[col];
      const bandH = baseY - topY;
      if (bandH <= 0) continue;
      const split = topY + Math.max(1, Math.floor(bandH / 2));
      ctx.fillStyle = flatStyles?.top ?? rgba(colRgb[col], 0xc8);
      ctx.fillRect(plotX + col, topY, 1, Math.min(split, baseY) - topY);
      if (split < baseY) {
        ctx.fillStyle = flatStyles?.bottom ?? rgba(colRgb[col], 0x60);
        ctx.fillRect(plotX + col, split, 1, baseY - split);
      }
    }

    // Pass 2: 1px brightened top stroke cap (+35% toward white, 0xFF alpha)
    for (let col = 0; col < plotW; col++) {
      ctx.fillStyle = flatStyles?.cap ?? rgba(brightenRgb(colRgb[col]), 0xff);
      ctx.fillRect(plotX + col, colTopY[col], 1, 1);
    }

    // Peak markers (1px vertical tick 2-4px tall above min/max sample)
    if (showPeakMarkers && n >= 2 && plotW >= 10) {
      let minIdx = 0;
      let maxIdx = 0;
      for (let i = 1; i < n; i++) {
        if (values[i] < values[minIdx]) minIdx = i;
        if (values[i] > values[maxIdx]) maxIdx = i;
      }

      const drawTick = (sIdx: number, color: string) => {
        const colF = (sIdx * (plotW - 1)) / Math.max(1, n - 1);
        const sx = plotX + Math.max(0, Math.min(plotW - 1, Math.round(colF)));
        const norm = Math.max(0, Math.min(1, (values[sIdx] - scaleMin) / range));
        const barH = Math.max(1, norm * (plotH - 1));
        const topY = plotY + Math.round(plotH - barH);
        const tickH = Math.min(4, Math.max(2, topY > plotY ? 3 : 2));
        ctx.fillStyle = color;
        ctx.fillRect(sx, Math.max(0, topY - tickH), 1, tickH);
      };

      drawTick(maxIdx, '#FFFFFF');
      drawTick(minIdx, '#AAAAAA');
    }
  }, [
    values,
    mcWidth,
    mcHeight,
    currentColor,
    colorMode,
    accentColor,
    scaleMin,
    scaleMax,
    goodCutoff,
    warnCutoff,
    lowerIsBetter,
    showPanelBackground,
    showGridlines,
    showPeakMarkers,
  ]);

  const showRange = valueDisplay === 'min_current_max' && values.length >= 2;
  const minVal = showRange ? Math.min(...values) : 0;
  const maxVal = showRange ? Math.max(...values) : 0;

  return (
    <div
      className="relative inline-block shrink-0 select-none"
      style={{
        width: `${mcWidth * guiScale}px`,
        height: `${mcHeight * guiScale}px`,
      }}
      role="img"
      aria-label={ariaLabel ?? `${label} graph`}
    >
      <canvas
        ref={canvasRef}
        className="block h-full w-full"
        style={{ imageRendering: 'pixelated' }}
      />

      {valueDisplay !== 'none' && label && (
        <span
          className="pointer-events-none absolute whitespace-nowrap"
          style={{
            left: `${1 * guiScale}px`,
            top: `${1 * guiScale}px`,
            paddingLeft: `${1.5 * guiScale}px`,
            paddingRight: `${2 * guiScale}px`,
            lineHeight: `${9 * guiScale}px`,
            fontSize: `${7.5 * guiScale}px`,
            fontFamily: 'var(--font-mc), monospace',
            backgroundColor: 'rgba(0, 0, 0, 0.5)', // 0x80000000
            color: currentColor,
            textShadow: textShadow ? `${Math.round(guiScale)}px ${Math.round(guiScale)}px 0 rgba(0,0,0,0.72)` : 'none',
            wordSpacing: '0.32em',
            WebkitFontSmoothing: 'none',
          }}
        >
          {label}
        </span>
      )}

      {showRange && (
        <>
          <span
            className="pointer-events-none absolute whitespace-nowrap"
            style={{
              left: `${2 * guiScale}px`,
              bottom: `${1 * guiScale}px`,
              fontSize: `${6.5 * guiScale}px`,
              fontFamily: 'var(--font-mc), monospace',
              lineHeight: 1,
              color: 'rgba(204, 204, 204, 0.72)', // 0xB0CCCCCC
              WebkitFontSmoothing: 'none',
            }}
          >
            {formatAxis(minVal)}
          </span>
          <span
            className="pointer-events-none absolute whitespace-nowrap"
            style={{
              right: `${2 * guiScale}px`,
              bottom: `${1 * guiScale}px`,
              fontSize: `${6.5 * guiScale}px`,
              fontFamily: 'var(--font-mc), monospace',
              lineHeight: 1,
              color: 'rgba(204, 204, 204, 0.72)', // 0xB0CCCCCC
              WebkitFontSmoothing: 'none',
            }}
          >
            {formatAxis(maxVal)}
          </span>
        </>
      )}
    </div>
  );
}
