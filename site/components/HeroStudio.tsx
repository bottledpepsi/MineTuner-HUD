'use client';

import Image from 'next/image';
import { memo, useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { motion } from 'motion/react';
import { ArrowUpRight, Pause, Play, RotateCcw } from 'lucide-react';
import {
  BUILTIN_THEMES,
  REPO_LINKS,
  SCENE_BACKDROPS,
  STAT_BY_TOKEN,
} from '@/lib/minetuner-data';
import {
  appendGraphHistory,
  buildInitialGraphHistory,
  buildTemplateOverrides,
  DEFAULT_STAT_ORDER,
  formatStatParts,
  getGraphBounds,
  getStatDisplayColor,
  MC_COLORS,
  simulateTick,
} from '@/lib/hud-studio-sim';
import { parseTemplateLine, renderRuns } from '@/lib/template-engine';
import { AuthenticHudGraph } from './AuthenticHudGraph';
import {
  EmptySpaceMenuPanel,
  getStatSetting,
  ListEditorPanel,
  type ActivePanelView,
  type MenuState,
  type StudioListItem,
  type StudioTheme,
} from './HudStudioPanels';

const INITIAL_THEMES: StudioTheme[] = BUILTIN_THEMES.map((t) => ({
  name: t.name,
  builtin: true,
  showBackground: true,
  textShadow: t.textShadow,
  useCustomColor: t.useCustomColor,
  overrideColor: t.textColor,
  fill: t.fill,
  outline: t.outline,
  paddingX: t.paddingX,
  paddingY: t.paddingY,
  textScale: t.textScale,
}));

const DEFAULT_LISTS: StudioListItem[] = [
  {
    id: 1,
    name: 'Performance',
    xPct: 3,
    yPct: 8,
    statOrder: [...DEFAULT_STAT_ORDER],
    enabledStats: ['tps', 'mspt', 'fps', 'frametime'],
    statSettings: {
      tps: { showPrefix: true, decimals: 1, renderAsGraph: true, graphColorMode: 'per_segment_threshold' },
      mspt: { showPrefix: true, decimals: 1, renderAsGraph: false },
      fps: { showPrefix: true, decimals: 0, renderAsGraph: true, graphColorMode: 'per_segment_threshold' },
      frametime: { showPrefix: true, decimals: 1, renderAsGraph: false },
    },
    showBackground: true,
    textShadow: false,
    useCustomColor: false,
    overrideColor: '#FFFFFF',
    fill: INITIAL_THEMES[0].fill,
    outline: INITIAL_THEMES[0].outline,
    paddingX: INITIAL_THEMES[0].paddingX,
    paddingY: INITIAL_THEMES[0].paddingY,
    textScale: 1,
    useTemplate: false,
    templateLines: ['FPS {fps:color=#55FF55} · TPS {tps:1}', '{fps:graph=true}'],
  },
  {
    id: 2,
    name: 'World',
    xPct: 67.5,
    yPct: 9,
    statOrder: [...DEFAULT_STAT_ORDER],
    enabledStats: ['coords', 'facing', 'dimension', 'biome', 'light', 'ping'],
    statSettings: {},
    showBackground: true,
    textShadow: false,
    useCustomColor: false,
    overrideColor: '#FFFFFF',
    fill: INITIAL_THEMES[0].fill,
    outline: INITIAL_THEMES[0].outline,
    paddingX: INITIAL_THEMES[0].paddingX,
    paddingY: INITIAL_THEMES[0].paddingY,
    textScale: 1,
    useTemplate: false,
    templateLines: ['{coords} ({facing})', '{biome}'],
  },
];

function rgbWithAlpha(hex: string, alpha: number): string {
  const clean = hex.replace('#', '');
  const full = clean.length === 3 ? clean.split('').map((c) => c + c).join('') : clean;
  const n = Number.parseInt(full, 16);
  if (Number.isNaN(n)) return `rgba(255, 255, 255, ${alpha})`;
  return `rgba(${(n >> 16) & 0xff}, ${(n >> 8) & 0xff}, ${n & 0xff}, ${alpha})`;
}

/** Parsed template lines, keyed by the line array so each list is parsed only when its text changes. */
const PARSED_TEMPLATES = new WeakMap<string[], ReturnType<typeof parseTemplateLine>[]>();

function parsedTemplate(lines: string[]) {
  let parsed = PARSED_TEMPLATES.get(lines);
  if (!parsed) {
    parsed = lines.map((line) => parseTemplateLine(line));
    PARSED_TEMPLATES.set(lines, parsed);
  }
  return parsed;
}

const MC_TEXT_STYLE: React.CSSProperties = {
  fontFamily: 'var(--font-mc), monospace',
  wordSpacing: '0.32em',
  WebkitFontSmoothing: 'none',
};

interface HudPanelProps {
  list: StudioListItem;
  guiScale: number;
  editMode: boolean;
  isHighlighted: boolean;
  sim: ReturnType<typeof simulateTick>;
  templateOverrides: ReturnType<typeof buildTemplateOverrides>;
  graphHistory: Record<string, number[]>;
  onStartDrag: (listId: number, e: React.PointerEvent<HTMLDivElement>) => void;
  onDragMove: (e: React.PointerEvent<HTMLDivElement>) => void;
  onDragEnd: () => void;
  onHover: React.Dispatch<React.SetStateAction<number | null>>;
  onPanelClick: (menu: null) => void;
  onOpenMenu: (listId: number, clientX: number, clientY: number) => void;
}

/** One HUD list. Memoized so dragging a list does not re-render the others. */
const HudPanel = memo(function HudPanel({
  list,
  guiScale,
  editMode,
  isHighlighted,
  sim,
  templateOverrides,
  graphHistory,
  onStartDrag,
  onDragMove,
  onDragEnd,
  onHover,
  onPanelClick,
  onOpenMenu,
}: HudPanelProps) {
  const scale = list.textScale <= 0 ? 1 : list.textScale;
  const effScale = guiScale * scale;
  const activeTokens = list.statOrder.filter((t) => list.enabledStats.includes(t));
  const isEmpty = list.useTemplate
    ? list.templateLines.length === 0
    : activeTokens.length === 0;

  const shadowStyle = list.textShadow
    ? `${Math.max(1, Math.round(effScale))}px ${Math.max(1, Math.round(effScale))}px 0 rgba(0, 0, 0, 0.72)`
    : 'none';

  return (
    <div
      data-testid={`hud-panel-${list.id}`}
      onPointerDown={(e) => {
        e.stopPropagation();
        onStartDrag(list.id, e);
      }}
      onPointerMove={onDragMove}
      onPointerUp={onDragEnd}
      onPointerCancel={onDragEnd}
      onPointerEnter={() => onHover(list.id)}
      onPointerLeave={() =>
        onHover((id) => (id === list.id ? null : id))
      }
      onClick={(e) => {
        e.stopPropagation();
        onPanelClick(null);
      }}
      onContextMenu={(e) => {
        if (!editMode) return;
        e.preventDefault();
        e.stopPropagation();
        onOpenMenu(list.id, e.clientX, e.clientY);
      }}
      style={{
        left: `${list.xPct}%`,
        top: `${list.yPct}%`,
        backgroundColor: list.showBackground ? list.fill : 'transparent',
        outline: isHighlighted
          ? '1px solid #FFAA00'
          : list.showBackground && list.outline !== 'transparent'
            ? `1px solid ${list.outline}`
            : 'none',
        outlineOffset: '-1px',
        padding: `${list.paddingY * effScale}px ${list.paddingX * effScale}px`,
        gap: `${2 * effScale}px`,
        borderRadius: 0,
        ...MC_TEXT_STYLE,
      }}
      className={`absolute z-20 flex w-max flex-col ${
        editMode ? 'cursor-move' : 'cursor-default'
      }`}
    >
      {isEmpty ? (
        <span
          style={{
            fontSize: `${7.2 * effScale}px`,
            lineHeight: `${9 * effScale}px`,
            color: MC_COLORS.gray,
            textShadow: shadowStyle,
          }}
        >
          (no stats enabled)
        </span>
      ) : list.useTemplate ? (
        <div
          className="flex flex-col whitespace-nowrap"
          style={{
            gap: `${2 * effScale}px`,
            fontSize: `${7.4 * effScale}px`,
            lineHeight: `${9 * effScale}px`,
            textShadow: shadowStyle,
          }}
        >
          {parsedTemplate(list.templateLines).map((parsed, idx) => {
            const baseColor = list.useCustomColor ? list.overrideColor : MC_COLORS.white;
            const runs = renderRuns(parsed.tokens, baseColor, templateOverrides);
            return (
              <div key={idx} className="flex flex-wrap items-center">
                {runs.map((run, rIdx) => {
                  if (run.isGraph && run.stat) {
                    const bounds = getGraphBounds(run.stat.token);
                    const values = graphHistory[run.stat.token] ?? [0, 0];
                    return (
                      <AuthenticHudGraph
                        key={rIdx}
                        values={values}
                        mcWidth={102}
                        mcHeight={22}
                        guiScale={effScale}
                        label={formatStatParts(run.stat, sim, 1).value}
                        currentColor={run.color}
                        colorMode="per_segment_threshold"
                        scaleMin={bounds.scaleMin}
                        scaleMax={bounds.scaleMax}
                        goodCutoff={bounds.goodCutoff}
                        warnCutoff={bounds.warnCutoff}
                        lowerIsBetter={bounds.lowerIsBetter}
                        valueDisplay="current"
                        textShadow={list.textShadow}
                        ariaLabel={`${run.stat.label} graph`}
                      />
                    );
                  }
                  return (
                    <span key={rIdx} style={{ color: run.color }}>
                      {run.text}
                    </span>
                  );
                })}
              </div>
            );
          })}
        </div>
      ) : (
        activeTokens.map((token) => {
          const def = STAT_BY_TOKEN.get(token);
          if (!def) return null;
          const setting = getStatSetting(list, token, def.decimals ? 1 : 0);
          const { label, value } = formatStatParts(def, sim, setting.decimals);
          const baseColor = list.useCustomColor
            ? list.overrideColor
            : getStatDisplayColor(token, sim);

          if (def.graph && setting.renderAsGraph) {
            const bounds = getGraphBounds(token);
            const series = graphHistory[token] ?? [0, 0];
            return (
              <AuthenticHudGraph
                key={token}
                values={series}
                mcWidth={102}
                mcHeight={24}
                guiScale={effScale}
                label={setting.showPrefix ? `${label}: ${value}` : value}
                currentColor={baseColor}
                colorMode={setting.graphColorMode}
                scaleMin={bounds.scaleMin}
                scaleMax={bounds.scaleMax}
                goodCutoff={bounds.goodCutoff}
                warnCutoff={bounds.warnCutoff}
                lowerIsBetter={bounds.lowerIsBetter}
                valueDisplay="current"
                textShadow={list.textShadow}
                ariaLabel={`${def.label} live graph`}
              />
            );
          }

          return (
            <div
              key={token}
              className="whitespace-nowrap"
              style={{
                fontSize: `${7.4 * effScale}px`,
                lineHeight: `${9 * effScale}px`,
                textShadow: shadowStyle,
              }}
            >
              {setting.showPrefix && (
                <span style={{ color: rgbWithAlpha(baseColor, 0.72) }}>{label}: </span>
              )}
              <span style={{ color: baseColor }}>{value}</span>
            </div>
          );
        })
      )}
    </div>
  );
});

export function HeroStudio() {
  const viewportRef = useRef<HTMLDivElement>(null);
  const nextIdRef = useRef(3);
  const dragStateRef = useRef<{
    listId: number;
    offsetX: number;
    offsetY: number;
    boxW: number;
    boxH: number;
  } | null>(null);

  const pointerRef = useRef({ x: 0, y: 0 });
  const dragFrameRef = useRef(0);

  const [editMode, setEditMode] = useState(true);
  const [lists, setLists] = useState<StudioListItem[]>(DEFAULT_LISTS);
  const [themes, setThemes] = useState<StudioTheme[]>(INITIAL_THEMES);
  const [sceneId, setSceneId] = useState(SCENE_BACKDROPS[1].id);
  const [live, setLive] = useState(true);
  const [onScreen, setOnScreen] = useState(true);

  const [hoveredListId, setHoveredListId] = useState<number | null>(null);
  const [draggingListId, setDraggingListId] = useState<number | null>(null);
  const [snapGuide, setSnapGuide] = useState<{
    x: boolean;
    y: boolean;
    tickTop: number;
    tickLeft: number;
  }>({ x: false, y: false, tickTop: 0, tickLeft: 0 });

  const [menu, setMenu] = useState<MenuState | null>({
    listId: 1,
    xPct: 26,
    yPct: 24,
    view: 'context',
  });
  const [emptyMenu, setEmptyMenu] = useState<{ xPct: number; yPct: number } | null>(null);
  const [menuInteracted, setMenuInteracted] = useState(false);

  const [viewportWidth, setViewportWidth] = useState(1152);
  const [tick, setTick] = useState(0);
  const tickRef = useRef(0);

  const scene = SCENE_BACKDROPS.find((s) => s.id === sceneId) ?? SCENE_BACKDROPS[1];
  const [graphHistory, setGraphHistory] = useState<Record<string, number[]>>(() =>
    buildInitialGraphHistory(SCENE_BACKDROPS[1])
  );

  const guiScale = Math.max(0.85, Math.min(1.85, (viewportWidth / 1152) * 1.85));

  useEffect(() => {
    const el = viewportRef.current;
    if (!el) return;
    const ro = new ResizeObserver((entries) => {
      const width = entries[0]?.contentRect.width;
      if (width && width > 0) setViewportWidth(width);
    });
    ro.observe(el);
    setViewportWidth(el.getBoundingClientRect().width || 1152);
    return () => ro.disconnect();
  }, []);

  // Track whether anyone can see the studio: scrolled into view and in a visible tab.
  useEffect(() => {
    const el = viewportRef.current;
    if (!el) return;
    let intersecting = true;
    const update = () => setOnScreen(intersecting && !document.hidden);
    const observer = new IntersectionObserver((entries) => {
      intersecting = entries[entries.length - 1].isIntersecting;
      update();
    });
    observer.observe(el);
    document.addEventListener('visibilitychange', update);
    update();
    return () => {
      observer.disconnect();
      document.removeEventListener('visibilitychange', update);
    };
  }, []);

  useEffect(() => {
    if (!live || !onScreen) return;
    const prefersReduced =
      typeof window !== 'undefined' &&
      window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    if (prefersReduced) return;

    const id = window.setInterval(() => {
      // Updaters must be pure, so the tick is counted in a ref.
      const next = ++tickRef.current;
      const simNext = simulateTick(next, scene);
      setTick(next);
      setGraphHistory((hist) => appendGraphHistory(hist, simNext));
    }, 950);
    return () => window.clearInterval(id);
  }, [live, onScreen, scene]);

  // Real MineTunerGuiScreen shortcuts: Esc closes menus then edit mode; H toggles edit mode
  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      const target = e.target as HTMLElement | null;
      const isTyping =
        target &&
        (target.tagName === 'INPUT' ||
          target.tagName === 'TEXTAREA' ||
          target.tagName === 'SELECT' ||
          target.isContentEditable);
      if (isTyping) return;

      if (e.key === 'Escape') {
        if (menu) {
          setMenu(null);
        } else if (emptyMenu) {
          setEmptyMenu(null);
        } else if (editMode) {
          setEditMode(false);
        }
      } else if ((e.key === 'h' || e.key === 'H') && !e.ctrlKey && !e.metaKey && !e.altKey) {
        setEditMode((prev) => {
          const next = !prev;
          if (!next) {
            setMenu(null);
            setEmptyMenu(null);
          }
          return next;
        });
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [menu, emptyMenu, editMode]);

  const sim = useMemo(() => simulateTick(tick, scene), [tick, scene]);
  const templateOverrides = useMemo(() => buildTemplateOverrides(sim), [sim]);

  const openListMenu = useCallback((listId: number, clientX: number, clientY: number) => {
    const container = viewportRef.current;
    if (!container) return;
    const rect = container.getBoundingClientRect();
    const xPct = ((clientX - rect.left) / rect.width) * 100;
    const yPct = ((clientY - rect.top) / rect.height) * 100;
    setEmptyMenu(null);
    setMenuInteracted(true);
    setMenu({ listId, xPct, yPct, view: 'context' });
  }, []);

  const startDrag = useCallback(
    (listId: number, e: React.PointerEvent<HTMLDivElement>) => {
      if (!editMode || e.button !== 0) return;
      const container = viewportRef.current;
      if (!container) return;
      const boxRect = e.currentTarget.getBoundingClientRect();
      dragStateRef.current = {
        listId,
        offsetX: e.clientX - boxRect.left,
        offsetY: e.clientY - boxRect.top,
        boxW: boxRect.width,
        boxH: boxRect.height,
      };
      setDraggingListId(listId);
      setEmptyMenu(null);
      setMenu((prev) => (prev && prev.listId !== listId ? null : prev));
      e.currentTarget.setPointerCapture(e.pointerId);
      e.preventDefault();
    },
    [editMode]
  );

  const applyDrag = useCallback(() => {
    dragFrameRef.current = 0;
    const state = dragStateRef.current;
    const container = viewportRef.current;
    if (!state || !container) return;

    const cRect = container.getBoundingClientRect();
    let left = pointerRef.current.x - cRect.left - state.offsetX;
    let top = pointerRef.current.y - cRect.top - state.offsetY;

    left = Math.max(0, Math.min(Math.max(0, cRect.width - state.boxW), left));
    top = Math.max(0, Math.min(Math.max(0, cRect.height - state.boxH), top));

    const centerX = cRect.width / 2;
    const centerY = cRect.height / 2;
    let snappedX = false;
    let snappedY = false;

    if (Math.abs(left + state.boxW / 2 - centerX) < 12) {
      left = centerX - state.boxW / 2;
      snappedX = true;
    } else if (Math.abs(left + state.boxW - centerX) < 12) {
      left = centerX - state.boxW;
      snappedX = true;
    } else if (Math.abs(left - centerX) < 12) {
      left = centerX;
      snappedX = true;
    }

    if (Math.abs(top + state.boxH / 2 - centerY) < 12) {
      top = centerY - state.boxH / 2;
      snappedY = true;
    }

    setSnapGuide({
      x: snappedX,
      y: snappedY,
      tickTop: top + state.boxH / 2,
      tickLeft: left + state.boxW / 2,
    });

    const nextX = (left / cRect.width) * 100;
    const nextY = (top / cRect.height) * 100;
    setLists((prev) =>
      prev.map((l) => (l.id === state.listId ? { ...l, xPct: nextX, yPct: nextY } : l))
    );
  }, []);

  // Pointer events can arrive faster than the display refreshes, so apply only the latest one per frame.
  const onDragMove = useCallback(
    (e: React.PointerEvent<HTMLDivElement>) => {
      if (!dragStateRef.current) return;
      pointerRef.current = { x: e.clientX, y: e.clientY };
      if (!dragFrameRef.current) dragFrameRef.current = requestAnimationFrame(applyDrag);
    },
    [applyDrag]
  );

  useEffect(() => () => cancelAnimationFrame(dragFrameRef.current), []);

  const endDrag = useCallback(() => {
    // Apply a move still waiting for its frame so the list lands where it was released.
    if (dragFrameRef.current) {
      cancelAnimationFrame(dragFrameRef.current);
      applyDrag();
    }
    dragStateRef.current = null;
    setDraggingListId(null);
    setSnapGuide({ x: false, y: false, tickTop: 0, tickLeft: 0 });
  }, [applyDrag]);

  const resetAll = () => {
    nextIdRef.current = 3;
    setEditMode(true);
    setLists(DEFAULT_LISTS);
    setThemes(INITIAL_THEMES);
    setLive(true);
    setEmptyMenu(null);
    setMenuInteracted(false);
    setMenu({ listId: 1, xPct: 26, yPct: 24, view: 'context' });
  };

  const toggleEditMode = () => {
    setEditMode((prev) => {
      const next = !prev;
      if (!next) {
        setMenu(null);
        setEmptyMenu(null);
      }
      return next;
    });
  };

  const createListAtEmptyMenu = () => {
    if (!emptyMenu) return;
    const defaultTheme = themes[0] ?? INITIAL_THEMES[0];
    const id = nextIdRef.current++;
    const newList: StudioListItem = {
      id,
      name: `List ${id}`,
      xPct: Math.min(76, Math.max(2, emptyMenu.xPct)),
      yPct: Math.min(80, Math.max(4, emptyMenu.yPct)),
      statOrder: [...DEFAULT_STAT_ORDER],
      enabledStats: [],
      statSettings: {},
      showBackground: defaultTheme.showBackground,
      textShadow: defaultTheme.textShadow,
      useCustomColor: defaultTheme.useCustomColor,
      overrideColor: defaultTheme.overrideColor,
      fill: defaultTheme.fill,
      outline: defaultTheme.outline,
      paddingX: defaultTheme.paddingX,
      paddingY: defaultTheme.paddingY,
      textScale: defaultTheme.textScale,
      useTemplate: false,
      templateLines: ['FPS {fps} · TPS {tps:1}'],
    };
    setLists((prev) => [...prev, newList]);
    setEmptyMenu(null);
  };

  const duplicateList = (listId: number) => {
    const src = lists.find((l) => l.id === listId);
    if (!src) return;
    const id = nextIdRef.current++;
    const copy: StudioListItem = {
      ...src,
      id,
      name: `${src.name} Copy`,
      xPct: Math.min(70, src.xPct + 5),
      yPct: Math.min(68, src.yPct + 8),
      statOrder: [...src.statOrder],
      enabledStats: [...src.enabledStats],
      statSettings: structuredClone(src.statSettings),
      templateLines: [...src.templateLines],
    };
    setLists((prev) => [...prev, copy]);
    setMenu(null);
  };

  const deleteList = (listId: number) => {
    setLists((prev) => prev.filter((l) => l.id !== listId));
    setMenu(null);
  };

  const updateActiveList = (updater: (prev: StudioListItem) => StudioListItem) => {
    if (!menu) return;
    setLists((prev) => prev.map((l) => (l.id === menu.listId ? updater(l) : l)));
  };

  const applyThemeToActiveList = (theme: StudioTheme) => {
    updateActiveList((prev) => ({
      ...prev,
      showBackground: theme.showBackground,
      textShadow: theme.textShadow,
      useCustomColor: theme.useCustomColor,
      overrideColor: theme.overrideColor,
      fill: theme.fill,
      outline: theme.outline,
      paddingX: theme.paddingX,
      paddingY: theme.paddingY,
      textScale: theme.textScale,
    }));
  };

  const saveThemeFromActiveList = (rawName: string): string | null => {
    if (!rawName) return 'Type a name first';
    const active = menu ? lists.find((l) => l.id === menu.listId) : undefined;
    if (!active) return null;
    const conflict = themes.find(
      (t) => t.builtin && t.name.toLowerCase() === rawName.toLowerCase()
    );
    if (conflict) return `"${conflict.name}" is built-in`;
    const captured: StudioTheme = {
      name: rawName,
      builtin: false,
      showBackground: active.showBackground,
      textShadow: active.textShadow,
      useCustomColor: active.useCustomColor,
      overrideColor: active.overrideColor,
      fill: active.fill,
      outline: active.outline,
      paddingX: active.paddingX,
      paddingY: active.paddingY,
      textScale: active.textScale,
    };
    setThemes((prev) => {
      const idx = prev.findIndex((t) => !t.builtin && t.name === rawName);
      if (idx >= 0) return prev.map((t, i) => (i === idx ? captured : t));
      return [...prev, captured];
    });
    return null;
  };

  const deleteTheme = (name: string) => {
    setThemes((prev) => prev.filter((t) => t.builtin || t.name !== name));
  };

  const activeMenuList = menu ? lists.find((l) => l.id === menu.listId) ?? null : null;
  const menuFontSize = `${Math.max(10, Math.round(7.1 * guiScale))}px`;

  return (
    <section id="top" className="relative overflow-hidden border-b border-hairline">
      <div
        aria-hidden="true"
        className="hero-glow-dark pointer-events-none absolute inset-x-0 top-0 h-[560px]"
      />
      <div
        aria-hidden="true"
        className="hero-glow-light pointer-events-none absolute inset-x-0 top-0 h-[560px]"
      />

      <div className="relative mx-auto max-w-[1200px] px-6 pt-10 pb-14 md:pt-12 md:pb-16">
        <motion.div
          initial={{ opacity: 0, y: 12 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.4, ease: [0.16, 1, 0.3, 1] }}
          className="mx-auto max-w-3xl text-center"
        >
          <h1
            className="font-display font-bold tracking-tight text-ink"
            style={{
              fontSize: 'clamp(2.35rem, 4.6vw, 4rem)',
              lineHeight: 1.06,
              textWrap: 'balance',
            }}
          >
            MineTuner HUD
          </h1>

          <p className="mx-auto mt-4 max-w-[54ch] text-base leading-relaxed text-ink-muted">
            Pick from 80 stats, drag stat lists anywhere on the screen, switch themes, and plot
            live FPS graphs. MineTuner HUD runs client-side on any server.
          </p>

          <div className="mt-6 flex flex-wrap items-center justify-center gap-4">
            <a
              href={REPO_LINKS.modrinth}
              target="_blank"
              rel="noreferrer"
              className="inline-flex min-h-[44px] items-center gap-2 rounded-md bg-accent-bg px-6 py-2.5 text-sm font-semibold text-accent-ink whitespace-nowrap transition-opacity duration-150 hover:opacity-90 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent focus-visible:ring-offset-2 focus-visible:ring-offset-canvas"
            >
              Download on Modrinth
              <ArrowUpRight className="h-4 w-4" />
            </a>
            <a
              href={REPO_LINKS.github}
              target="_blank"
              rel="noreferrer"
              className="inline-flex min-h-[44px] items-center gap-1.5 px-2 text-sm font-medium text-ink-muted whitespace-nowrap transition-colors hover:text-ink"
            >
              Source on GitHub
              <ArrowUpRight className="h-3.5 w-3.5" />
            </a>
          </div>
        </motion.div>

        <div id="studio" className="mt-10 scroll-mt-20">
          <div
            ref={viewportRef}
            data-testid="hud-viewport"
            onClick={() => {
              setMenu(null);
              setEmptyMenu(null);
            }}
            onContextMenu={(e) => {
              if (!editMode) return;
              e.preventDefault();
              const rect = e.currentTarget.getBoundingClientRect();
              const xPct = ((e.clientX - rect.left) / rect.width) * 100;
              const yPct = ((e.clientY - rect.top) / rect.height) * 100;
              setMenu(null);
              setEmptyMenu({ xPct, yPct });
            }}
            className="relative aspect-[4/3] w-full overflow-hidden border border-hairline-strong bg-[#0B0E13] select-none sm:aspect-[16/9]"
          >
            <Image
              src={scene.image}
              alt={scene.alt}
              fill
              priority
              sizes="(max-width: 1200px) 100vw, 1152px"
              referrerPolicy="no-referrer"
              className="object-cover"
            />

            {/* Exact MineTunerGuiScreen dim fill: 0x80000000 */}
            {editMode && (
              <div
                aria-hidden="true"
                className="pointer-events-none absolute inset-0 bg-black/50 transition-opacity duration-150"
              />
            )}

            {/* Exact center-axis snap guide lines + amber hit-tick */}
            {editMode && draggingListId !== null && snapGuide.x && (
              <>
                <div
                  aria-hidden="true"
                  className="pointer-events-none absolute inset-y-0 left-1/2 z-10 w-px -translate-x-1/2 bg-white/[0.73]"
                />
                <div
                  aria-hidden="true"
                  style={{ top: `${snapGuide.tickTop}px` }}
                  className="pointer-events-none absolute left-1/2 z-10 h-px w-3 -translate-x-1/2 bg-[#FFAA00]"
                />
              </>
            )}
            {editMode && draggingListId !== null && snapGuide.y && (
              <>
                <div
                  aria-hidden="true"
                  className="pointer-events-none absolute inset-x-0 top-1/2 z-10 h-px -translate-y-1/2 bg-white/[0.73]"
                />
                <div
                  aria-hidden="true"
                  style={{ left: `${snapGuide.tickLeft}px` }}
                  className="pointer-events-none absolute top-1/2 z-10 h-3 w-px -translate-y-1/2 bg-[#FFAA00]"
                />
              </>
            )}

            {/* Empty-state message matching MineTunerGuiScreen */}
            {editMode && lists.length === 0 && (
              <p
                style={{
                  ...MC_TEXT_STYLE,
                  fontSize: `${Math.max(10, Math.round(7.4 * guiScale))}px`,
                  color: MC_COLORS.gray,
                  textShadow: '1px 1px 0 rgba(0, 0, 0, 0.85)',
                }}
                className="pointer-events-none absolute inset-0 z-10 flex items-center justify-center px-4 text-center"
              >
                No lists yet — right-click to create one
              </p>
            )}

            {/* HUD Lists */}
            {lists.map((list) => (
              <HudPanel
                key={list.id}
                list={list}
                guiScale={guiScale}
                editMode={editMode}
                isHighlighted={
                  editMode &&
                  (draggingListId === list.id ||
                    hoveredListId === list.id ||
                    menu?.listId === list.id)
                }
                sim={sim}
                templateOverrides={templateOverrides}
                graphHistory={graphHistory}
                onStartDrag={startDrag}
                onDragMove={onDragMove}
                onDragEnd={endDrag}
                onHover={setHoveredListId}
                onPanelClick={setEmptyMenu}
                onOpenMenu={openListMenu}
              />
            ))}

            {/* Right-click context menu and sub-panels */}
            {editMode && menu && activeMenuList && (
              <ListEditorPanel
                menu={menu}
                list={activeMenuList}
                themes={themes}
                fontSize={menuFontSize}
                hiddenBeforeInteract={!menuInteracted}
                onNavigate={(view: ActivePanelView, statToken?: string) =>
                  setMenu((prev) => (prev ? { ...prev, view, statToken } : null))
                }
                onCloseMenu={() => setMenu(null)}
                onDuplicate={() => duplicateList(activeMenuList.id)}
                onDelete={() => deleteList(activeMenuList.id)}
                onUpdateList={updateActiveList}
                onApplyTheme={applyThemeToActiveList}
                onSaveTheme={saveThemeFromActiveList}
                onDeleteTheme={deleteTheme}
              />
            )}

            {/* Empty-space right-click menu (+ Create new list) */}
            {editMode && emptyMenu && (
              <EmptySpaceMenuPanel
                xPct={emptyMenu.xPct}
                yPct={emptyMenu.yPct}
                fontSize={menuFontSize}
                onCreateList={createListAtEmptyMenu}
              />
            )}

            {/* Exact MineTunerGuiScreen bottom hint */}
            {editMode && (
              <p
                style={{
                  ...MC_TEXT_STYLE,
                  fontSize: `${Math.max(9, Math.round(7 * guiScale))}px`,
                  color: MC_COLORS.gray,
                  textShadow: '1px 1px 0 rgba(0, 0, 0, 0.85)',
                }}
                className="pointer-events-none absolute inset-x-0 bottom-2.5 z-20 px-4 text-center sm:bottom-4"
              >
                Drag to move  •  Right-click to configure  •  Esc to close
              </p>
            )}
          </div>

          <div className="mt-3 flex flex-wrap items-center justify-between gap-3">
            <div className="flex flex-wrap items-center gap-3 text-xs text-ink-muted">
              <select
                aria-label="Scene backdrop"
                value={sceneId}
                onChange={(e) => setSceneId(e.target.value)}
                className="rounded border border-hairline-strong bg-surface px-2.5 py-1.5 text-xs text-ink-secondary focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-accent"
              >
                {SCENE_BACKDROPS.map((s) => (
                  <option key={s.id} value={s.id}>
                    {s.label}
                  </option>
                ))}
              </select>
              <button
                type="button"
                onClick={() => setLive((v) => !v)}
                aria-label={live ? 'Pause live stat simulation' : 'Resume live stat simulation'}
                className="inline-flex items-center gap-1.5 px-1.5 py-1 text-xs text-ink-muted transition-colors hover:text-ink"
              >
                {live ? <Pause className="h-3.5 w-3.5" /> : <Play className="h-3.5 w-3.5" />}
                {live ? 'Live' : 'Paused'}
              </button>
              <button
                type="button"
                onClick={resetAll}
                className="inline-flex items-center gap-1.5 px-1.5 py-1 text-xs text-ink-muted transition-colors hover:text-ink"
              >
                <RotateCcw className="h-3.5 w-3.5" />
                Reset
              </button>
            </div>

            <button
              type="button"
              data-testid="edit-mode-toggle"
              onClick={toggleEditMode}
              aria-pressed={editMode}
              className={`rounded border px-3 py-1.5 text-xs font-medium whitespace-nowrap transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[#FFAA00] ${
                editMode
                  ? 'border-edit-border bg-surface text-ink'
                  : 'border-hairline-strong bg-surface text-ink-secondary hover:border-ink-subtle'
              }`}
            >
              {editMode ? 'Edit mode on. Press Esc.' : 'Edit mode off. Press H.'}
            </button>
          </div>
        </div>
      </div>
    </section>
  );
}
