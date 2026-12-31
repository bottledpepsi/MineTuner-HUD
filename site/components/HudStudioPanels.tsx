'use client';

import { useMemo, useState } from 'react';
import {
  ALL_STATS,
  CATEGORY_LABELS,
  GRAPH_COLOR_MODES,
  STAT_BY_TOKEN,
  type GraphColorMode,
  type StatCategory,
} from '@/lib/minetuner-data';
import { MC_COLORS, STUDIO_COLOR_SWATCHES } from '@/lib/hud-studio-sim';

export interface StudioTheme {
  name: string;
  builtin: boolean;
  showBackground: boolean;
  textShadow: boolean;
  useCustomColor: boolean;
  overrideColor: string;
  fill: string;
  outline: string;
  paddingX: number;
  paddingY: number;
  textScale: number;
}

export interface StudioStatSetting {
  showPrefix: boolean;
  decimals: number;
  renderAsGraph: boolean;
  graphColorMode: GraphColorMode;
}

export interface StudioListItem {
  id: number;
  name: string;
  xPct: number;
  yPct: number;
  statOrder: string[];
  enabledStats: string[];
  statSettings: Record<string, Partial<StudioStatSetting>>;
  showBackground: boolean;
  textShadow: boolean;
  useCustomColor: boolean;
  overrideColor: string;
  fill: string;
  outline: string;
  paddingX: number;
  paddingY: number;
  textScale: number;
  useTemplate: boolean;
  templateLines: string[];
}

export type ActivePanelView =
  | 'context'
  | 'reorder'
  | 'stat_settings'
  | 'appearance'
  | 'color_scale'
  | 'theme'
  | 'save_theme'
  | 'rename'
  | 'template_lines'
  | 'delete';

export interface MenuState {
  listId: number;
  xPct: number;
  yPct: number;
  view: ActivePanelView;
  statToken?: string;
}

const CATEGORY_ORDER: StatCategory[] = ['performance', 'player', 'world', 'position'];

export function getStatSetting(
  list: StudioListItem,
  token: string,
  defaultDecimals = 1
): StudioStatSetting {
  const custom = list.statSettings[token] ?? {};
  return {
    showPrefix: custom.showPrefix ?? true,
    decimals: custom.decimals ?? defaultDecimals,
    renderAsGraph: custom.renderAsGraph ?? false,
    graphColorMode: custom.graphColorMode ?? 'per_segment_threshold',
  };
}

export function clampMenuPos(
  xPct: number,
  yPct: number,
  wide: boolean
): { left: string; top: string } {
  const maxX = wide ? 64 : 74;
  const maxY = wide ? 26 : 58;
  return {
    left: `${Math.max(1.5, Math.min(maxX, xPct))}%`,
    top: `${Math.max(3, Math.min(maxY, yPct))}%`,
  };
}

const PANEL_BASE_STYLE: React.CSSProperties = {
  backgroundColor: 'rgba(17, 17, 17, 0.933)', // PanelChrome.PANEL_BG = 0xEE111111
  border: '1px solid #FFAA00', // PanelChrome.PANEL_BORDER = 0xFFFFAA00
  borderRadius: 0,
  fontFamily: 'var(--font-mc), monospace',
  wordSpacing: '0.42em',
  WebkitFontSmoothing: 'none',
};

const ROW_HOVER = 'hover:bg-white/[0.267]'; // PanelChrome.ROW_HOVER_COL = 0x44FFFFFF

export function EmptySpaceMenuPanel({
  xPct,
  yPct,
  fontSize,
  onCreateList,
}: {
  xPct: number;
  yPct: number;
  fontSize: string;
  onCreateList: () => void;
}) {
  const pos = clampMenuPos(xPct, yPct, false);
  return (
    <div
      data-testid="hud-empty-menu"
      onClick={(e) => e.stopPropagation()}
      onContextMenu={(e) => e.preventDefault()}
      style={{
        ...PANEL_BASE_STYLE,
        left: pos.left,
        top: pos.top,
        fontSize,
        minWidth: '176px',
      }}
      className="absolute z-30 p-1 text-left"
    >
      <button
        type="button"
        data-testid="create-new-list-btn"
        onClick={onCreateList}
        style={{ color: MC_COLORS.green }}
        className={`block w-full px-1.5 py-1 text-left transition-colors ${ROW_HOVER}`}
      >
        + Create new list
      </button>
    </div>
  );
}

interface ListEditorPanelProps {
  menu: MenuState;
  list: StudioListItem;
  themes: StudioTheme[];
  fontSize: string;
  hiddenBeforeInteract: boolean;
  onNavigate: (view: ActivePanelView, statToken?: string) => void;
  onCloseMenu: () => void;
  onDuplicate: () => void;
  onDelete: () => void;
  onUpdateList: (updater: (prev: StudioListItem) => StudioListItem) => void;
  onApplyTheme: (theme: StudioTheme) => void;
  onSaveTheme: (name: string) => string | null;
  onDeleteTheme: (name: string) => void;
}

export function ListEditorPanel({
  menu,
  list,
  themes,
  fontSize,
  hiddenBeforeInteract,
  onNavigate,
  onCloseMenu,
  onDuplicate,
  onDelete,
  onUpdateList,
  onApplyTheme,
  onSaveTheme,
  onDeleteTheme,
}: ListEditorPanelProps) {
  const isWide = menu.view === 'reorder' || menu.view === 'template_lines';
  const pos = clampMenuPos(menu.xPct, menu.yPct, isWide);

  const [expanded, setExpanded] = useState<Record<StatCategory, boolean>>({
    performance: true,
    player: false,
    world: false,
    position: false,
  });
  const [search, setSearch] = useState('');
  const [nameInput, setNameInput] = useState(list.name);
  const [themeInput, setThemeInput] = useState('');
  const [themeError, setThemeError] = useState<string | null>(null);
  const [editingLineIdx, setEditingLineIdx] = useState<number | null>(null);
  const [lineDraft, setLineDraft] = useState('');

  const enabledSet = useMemo(() => new Set(list.enabledStats), [list.enabledStats]);

  const groupedStats = useMemo(() => {
    const map: Record<StatCategory, string[]> = {
      performance: [],
      player: [],
      world: [],
      position: [],
    };
    for (const token of list.statOrder) {
      const def = STAT_BY_TOKEN.get(token);
      if (def) map[def.category].push(token);
    }
    return map;
  }, [list.statOrder]);

  const toggleStat = (token: string) => {
    onUpdateList((prev) => {
      const exists = prev.enabledStats.includes(token);
      return {
        ...prev,
        enabledStats: exists
          ? prev.enabledStats.filter((t) => t !== token)
          : [...prev.enabledStats, token],
      };
    });
  };

  const moveStatInCategory = (category: StatCategory, token: string, direction: -1 | 1) => {
    onUpdateList((prev) => {
      const order = [...prev.statOrder];
      const catIndices: number[] = [];
      for (let i = 0; i < order.length; i++) {
        if (STAT_BY_TOKEN.get(order[i])?.category === category) catIndices.push(i);
      }
      const posInCat = catIndices.findIndex((idx) => order[idx] === token);
      const swapPos = posInCat + direction;
      if (posInCat === -1 || swapPos < 0 || swapPos >= catIndices.length) return prev;
      const a = catIndices[posInCat];
      const b = catIndices[swapPos];
      [order[a], order[b]] = [order[b], order[a]];
      return { ...prev, statOrder: order };
    });
  };

  const updateStatSetting = (token: string, patch: Partial<StudioStatSetting>) => {
    onUpdateList((prev) => ({
      ...prev,
      statSettings: {
        ...prev.statSettings,
        [token]: {
          ...prev.statSettings[token],
          ...patch,
        },
      },
    }));
  };

  const activeStat = menu.statToken ? STAT_BY_TOKEN.get(menu.statToken) : undefined;
  const activeStatSetting = activeStat
    ? getStatSetting(list, activeStat.token, activeStat.decimals ? 1 : 0)
    : undefined;

  const query = search.trim().toLowerCase();

  return (
    <div
      data-testid="hud-context-menu"
      onClick={(e) => e.stopPropagation()}
      onPointerDown={(e) => e.stopPropagation()}
      onContextMenu={(e) => e.preventDefault()}
      style={{
        ...PANEL_BASE_STYLE,
        left: pos.left,
        top: pos.top,
        fontSize,
        width: isWide ? '260px' : '188px',
        maxWidth: 'calc(100% - 16px)',
      }}
      className={`absolute z-30 p-1 text-left ${hiddenBeforeInteract ? 'hidden sm:block' : ''}`}
    >
      {/* ListContextMenuPanel */}
      {menu.view === 'context' && (
        <div className="flex flex-col">
          <button
            type="button"
            data-testid="menu-edit-stats"
            onClick={() => onNavigate(list.useTemplate ? 'template_lines' : 'reorder')}
            className={`w-full px-1.5 py-1 text-left text-white transition-colors ${ROW_HOVER}`}
          >
            {list.useTemplate ? '⚙ Edit Template Lines' : '⚙ Edit Stats'}
          </button>
          <button
            type="button"
            data-testid="menu-appearance"
            onClick={() => onNavigate('appearance')}
            className={`w-full px-1.5 py-1 text-left text-white transition-colors ${ROW_HOVER}`}
          >
            ▤ Appearance »
          </button>
          <button
            type="button"
            data-testid="menu-duplicate"
            onClick={onDuplicate}
            style={{ color: MC_COLORS.cyan }}
            className={`w-full px-1.5 py-1 text-left transition-colors ${ROW_HOVER}`}
          >
            ⧉ Duplicate
          </button>
          <button
            type="button"
            data-testid="menu-delete"
            onClick={() => onNavigate('delete')}
            style={{ color: MC_COLORS.red }}
            className={`w-full px-1.5 py-1 text-left transition-colors ${ROW_HOVER}`}
          >
            ✕ Delete
          </button>
        </div>
      )}

      {/* ReorderPanel — all 84 stats with search, category accordion, toggle, cog, reorder */}
      {menu.view === 'reorder' && (
        <div data-testid="reorder-panel" className="flex flex-col">
          <div className="px-1.5 py-0.5" style={{ color: MC_COLORS.yellow }}>
            Reorder / Toggle
          </div>

          <div className="flex items-center gap-1 border-b border-white/15 px-1.5 py-1">
            <span style={{ color: search ? MC_COLORS.yellow : MC_COLORS.gray }}>⌕</span>
            <input
              type="text"
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              placeholder="Search stats..."
              aria-label="Search stats"
              className="min-w-0 flex-1 bg-transparent text-white placeholder:text-[#555555] focus:outline-none"
              style={{ fontSize, fontFamily: 'var(--font-mc), monospace' }}
            />
            {search && (
              <button
                type="button"
                onClick={() => setSearch('')}
                aria-label="Clear stat search"
                style={{ color: MC_COLORS.gray }}
                className="px-0.5 hover:text-[#FF5555]"
              >
                ✕
              </button>
            )}
          </div>

          <div
            className="mt-0.5 max-h-[200px] overflow-y-auto overscroll-contain sm:max-h-[250px]"
            onWheel={(e) => e.stopPropagation()}
          >
            {CATEGORY_ORDER.map((cat) => {
              const tokens = groupedStats[cat];
              const enabledCount = tokens.filter((t) => enabledSet.has(t)).length;
              const matches = query
                ? tokens.filter((t) => {
                    const def = STAT_BY_TOKEN.get(t);
                    return (
                      def &&
                      (def.label.toLowerCase().includes(query) ||
                        def.token.toLowerCase().includes(query))
                    );
                  })
                : tokens;
              if (query && matches.length === 0) return null;
              const isOpen = query ? true : expanded[cat];

              return (
                <div key={cat}>
                  <button
                    type="button"
                    onClick={() => setExpanded((prev) => ({ ...prev, [cat]: !prev[cat] }))}
                    className={`flex w-full items-center justify-between px-1.5 py-1 text-left transition-colors ${ROW_HOVER}`}
                  >
                    <span style={{ color: MC_COLORS.yellow }}>
                      <span className="text-white">{isOpen ? '▾ ' : '▸ '}</span>
                      {CATEGORY_LABELS[cat]}
                    </span>
                    <span style={{ color: MC_COLORS.gray }}>
                      ({enabledCount}/{tokens.length})
                    </span>
                  </button>

                  {isOpen &&
                    matches.map((token) => {
                      const def = STAT_BY_TOKEN.get(token);
                      if (!def) return null;
                      const isOn = enabledSet.has(token);
                      const catIdx = tokens.indexOf(token);
                      const canUp = catIdx > 0;
                      const canDown = catIdx < tokens.length - 1;
                      return (
                        <div
                          key={token}
                          className={`flex items-center justify-between gap-1 pl-3 pr-1 py-0.5 transition-colors ${ROW_HOVER}`}
                        >
                          <button
                            type="button"
                            onClick={() => toggleStat(token)}
                            className="flex min-w-0 flex-1 items-center gap-1.5 truncate text-left text-white"
                          >
                            <span style={{ color: isOn ? MC_COLORS.green : MC_COLORS.red }}>
                              {isOn ? '✔' : '✘'}
                            </span>
                            <span className="truncate">{def.label}</span>
                          </button>

                          <div className="flex shrink-0 items-center gap-1">
                            <button
                              type="button"
                              aria-label={`Settings for ${def.label}`}
                              onClick={() => onNavigate('stat_settings', token)}
                              style={{ color: MC_COLORS.gray }}
                              className="px-0.5 hover:text-[#FFFF55]"
                            >
                              ⚙
                            </button>
                            <button
                              type="button"
                              disabled={!canUp}
                              aria-label={`Move ${def.label} up`}
                              onClick={() => moveStatInCategory(cat, token, -1)}
                              style={{ color: canUp ? MC_COLORS.gray : 'transparent' }}
                              className="px-0.5 enabled:hover:text-white"
                            >
                              ▲
                            </button>
                            <button
                              type="button"
                              disabled={!canDown}
                              aria-label={`Move ${def.label} down`}
                              onClick={() => moveStatInCategory(cat, token, 1)}
                              style={{ color: canDown ? MC_COLORS.gray : 'transparent' }}
                              className="px-0.5 enabled:hover:text-white"
                            >
                              ▼
                            </button>
                          </div>
                        </div>
                      );
                    })}
                </div>
              );
            })}
            {query &&
              ALL_STATS.every(
                (s) =>
                  !s.label.toLowerCase().includes(query) &&
                  !s.token.toLowerCase().includes(query)
              ) && (
                <div className="px-1.5 py-2" style={{ color: MC_COLORS.gray }}>
                  No matching stats
                </div>
              )}
          </div>

          <button
            type="button"
            onClick={() => {
              setSearch('');
              onNavigate('context');
            }}
            style={{ color: MC_COLORS.gray }}
            className={`mt-0.5 w-full border-t border-white/15 px-1.5 py-1 text-left transition-colors ${ROW_HOVER}`}
          >
            ◀  Back
          </button>
        </div>
      )}

      {/* StatSettingsPanel */}
      {menu.view === 'stat_settings' && activeStat && activeStatSetting && (
        <div className="flex flex-col">
          <div className="truncate px-1.5 py-0.5" style={{ color: MC_COLORS.yellow }}>
            Settings: {activeStat.label}
          </div>

          <button
            type="button"
            onClick={() =>
              updateStatSetting(activeStat.token, {
                showPrefix: !activeStatSetting.showPrefix,
              })
            }
            className={`w-full px-1.5 py-1 text-left text-white transition-colors ${ROW_HOVER}`}
          >
            Show Prefix{' '}
            <span style={{ color: activeStatSetting.showPrefix ? MC_COLORS.green : MC_COLORS.red }}>
              {activeStatSetting.showPrefix ? '[ON]' : '[OFF]'}
            </span>
          </button>

          {activeStat.decimals && (
            <div className="flex items-center justify-between text-white">
              <button
                type="button"
                onClick={() =>
                  updateStatSetting(activeStat.token, {
                    decimals: Math.max(0, activeStatSetting.decimals - 1),
                  })
                }
                className={`flex-1 px-1.5 py-1 text-left transition-colors ${ROW_HOVER}`}
              >
                - Decimals: {activeStatSetting.decimals}
              </button>
              <button
                type="button"
                aria-label="Increase decimals"
                onClick={() =>
                  updateStatSetting(activeStat.token, {
                    decimals: Math.min(6, activeStatSetting.decimals + 1),
                  })
                }
                className={`px-2 py-1 text-right transition-colors ${ROW_HOVER}`}
              >
                +
              </button>
            </div>
          )}

          {activeStat.graph && (
            <>
              <button
                type="button"
                onClick={() =>
                  updateStatSetting(activeStat.token, {
                    renderAsGraph: !activeStatSetting.renderAsGraph,
                  })
                }
                className={`w-full px-1.5 py-1 text-left text-white transition-colors ${ROW_HOVER}`}
              >
                Render as Graph{' '}
                <span
                  style={{
                    color: activeStatSetting.renderAsGraph ? MC_COLORS.green : MC_COLORS.red,
                  }}
                >
                  {activeStatSetting.renderAsGraph ? '[ON]' : '[OFF]'}
                </span>
              </button>

              {activeStatSetting.renderAsGraph && (
                <button
                  type="button"
                  onClick={() => {
                    const idx = GRAPH_COLOR_MODES.findIndex(
                      (m) => m.id === activeStatSetting.graphColorMode
                    );
                    const next = GRAPH_COLOR_MODES[(idx + 1) % GRAPH_COLOR_MODES.length];
                    updateStatSetting(activeStat.token, { graphColorMode: next.id });
                  }}
                  className={`truncate w-full px-1.5 py-1 text-left text-white transition-colors ${ROW_HOVER}`}
                >
                  Color:{' '}
                  <span style={{ color: MC_COLORS.cyan }}>
                    {GRAPH_COLOR_MODES.find((m) => m.id === activeStatSetting.graphColorMode)?.label}
                  </span>
                </button>
              )}
            </>
          )}

          <button
            type="button"
            onClick={() => onNavigate('reorder')}
            style={{ color: MC_COLORS.gray }}
            className={`w-full px-1.5 py-1 text-left transition-colors ${ROW_HOVER}`}
          >
            ◀  Back
          </button>
        </div>
      )}

      {/* AppearancePanel */}
      {menu.view === 'appearance' && (
        <div className="flex flex-col">
          <button
            type="button"
            onClick={() => {
              setNameInput(list.name);
              onNavigate('rename');
            }}
            style={{ color: MC_COLORS.yellow }}
            className={`w-full px-1.5 py-1 text-left transition-colors ${ROW_HOVER}`}
          >
            Rename list
          </button>
          <button
            type="button"
            onClick={() =>
              onUpdateList((prev) => ({ ...prev, showBackground: !prev.showBackground }))
            }
            className={`w-full px-1.5 py-1 text-left text-white transition-colors ${ROW_HOVER}`}
          >
            Show Background{' '}
            <span style={{ color: list.showBackground ? MC_COLORS.green : MC_COLORS.red }}>
              {list.showBackground ? '[ON]' : '[OFF]'}
            </span>
          </button>
          <button
            type="button"
            onClick={() => onUpdateList((prev) => ({ ...prev, textShadow: !prev.textShadow }))}
            className={`w-full px-1.5 py-1 text-left text-white transition-colors ${ROW_HOVER}`}
          >
            Text Shadow{' '}
            <span style={{ color: list.textShadow ? MC_COLORS.green : MC_COLORS.red }}>
              {list.textShadow ? '[ON]' : '[OFF]'}
            </span>
          </button>
          <button
            type="button"
            onClick={() => onNavigate('color_scale')}
            className={`w-full px-1.5 py-1 text-left text-white transition-colors ${ROW_HOVER}`}
          >
            Color / Scale »
          </button>
          <button
            type="button"
            onClick={() => onNavigate('theme')}
            className={`w-full px-1.5 py-1 text-left text-white transition-colors ${ROW_HOVER}`}
          >
            Theme »
          </button>
          <button
            type="button"
            onClick={() => onUpdateList((prev) => ({ ...prev, useTemplate: !prev.useTemplate }))}
            className={`w-full px-1.5 py-1 text-left text-white transition-colors ${ROW_HOVER}`}
          >
            Template Mode{' '}
            <span style={{ color: list.useTemplate ? MC_COLORS.green : MC_COLORS.red }}>
              {list.useTemplate ? '[ON]' : '[OFF]'}
            </span>
          </button>
          <button
            type="button"
            onClick={() => onNavigate('context')}
            style={{ color: MC_COLORS.gray }}
            className={`w-full px-1.5 py-1 text-left transition-colors ${ROW_HOVER}`}
          >
            ◀  Back
          </button>
        </div>
      )}

      {/* ColorScalePanel */}
      {menu.view === 'color_scale' && (
        <div className="flex flex-col">
          <button
            type="button"
            onClick={() =>
              onUpdateList((prev) => ({ ...prev, useCustomColor: !prev.useCustomColor }))
            }
            className={`w-full px-1.5 py-1 text-left text-white transition-colors ${ROW_HOVER}`}
          >
            Use Custom Color{' '}
            <span style={{ color: list.useCustomColor ? MC_COLORS.green : MC_COLORS.red }}>
              {list.useCustomColor ? '[ON]' : '[OFF]'}
            </span>
          </button>
          <button
            type="button"
            onClick={() =>
              onUpdateList((prev) => {
                const idx = STUDIO_COLOR_SWATCHES.findIndex(
                  (c) => c.toUpperCase() === prev.overrideColor.toUpperCase()
                );
                return {
                  ...prev,
                  overrideColor: STUDIO_COLOR_SWATCHES[(idx + 1) % STUDIO_COLOR_SWATCHES.length],
                };
              })
            }
            className={`flex w-full items-center justify-between px-1.5 py-1 text-left text-white transition-colors ${ROW_HOVER}`}
          >
            <span>Cycle Color</span>
            <span
              style={{ backgroundColor: list.overrideColor, border: '1px solid #000000' }}
              className="inline-block h-2.5 w-3"
            />
          </button>
          <div className="flex items-center justify-between text-white">
            <button
              type="button"
              onClick={() =>
                onUpdateList((prev) => ({
                  ...prev,
                  textScale: Math.max(0.5, Math.round((prev.textScale - 0.1) * 100) / 100),
                }))
              }
              className={`flex-1 px-1.5 py-1 text-left transition-colors ${ROW_HOVER}`}
            >
              - Text Scale: {list.textScale.toFixed(2)}x
            </button>
            <button
              type="button"
              aria-label="Increase text scale"
              onClick={() =>
                onUpdateList((prev) => ({
                  ...prev,
                  textScale: Math.min(2.0, Math.round((prev.textScale + 0.1) * 100) / 100),
                }))
              }
              className={`px-2 py-1 text-right transition-colors ${ROW_HOVER}`}
            >
              +
            </button>
          </div>
          <button
            type="button"
            onClick={() => onNavigate('appearance')}
            style={{ color: MC_COLORS.gray }}
            className={`w-full px-1.5 py-1 text-left transition-colors ${ROW_HOVER}`}
          >
            ◀  Back
          </button>
        </div>
      )}

      {/* ThemePanel */}
      {menu.view === 'theme' && (
        <div className="flex flex-col">
          {themes.map((t) => (
            <div key={t.name} className={`flex items-center justify-between ${ROW_HOVER}`}>
              <button
                type="button"
                onClick={() => onApplyTheme(t)}
                className="min-w-0 flex-1 truncate px-1.5 py-1 text-left text-white"
              >
                {t.name}
                {t.builtin && <span style={{ color: MC_COLORS.gray }}> (built-in)</span>}
              </button>
              {!t.builtin && (
                <button
                  type="button"
                  aria-label={`Delete theme ${t.name}`}
                  onClick={() => onDeleteTheme(t.name)}
                  style={{ color: MC_COLORS.gray }}
                  className="px-1.5 py-1 hover:text-[#FF5555]"
                >
                  ✕
                </button>
              )}
            </div>
          ))}
          <button
            type="button"
            onClick={() => {
              setThemeInput('');
              setThemeError(null);
              onNavigate('save_theme');
            }}
            style={{ color: MC_COLORS.green }}
            className={`w-full px-1.5 py-1 text-left transition-colors ${ROW_HOVER}`}
          >
            + Save as new theme
          </button>
          <button
            type="button"
            onClick={() => onNavigate('appearance')}
            style={{ color: MC_COLORS.gray }}
            className={`w-full px-1.5 py-1 text-left transition-colors ${ROW_HOVER}`}
          >
            ◀  Back
          </button>
        </div>
      )}

      {/* Rename / Save theme inline box */}
      {(menu.view === 'rename' || menu.view === 'save_theme') && (
        <form
          onSubmit={(e) => {
            e.preventDefault();
            if (menu.view === 'rename') {
              const trimmed = nameInput.trim();
              if (!trimmed) return;
              onUpdateList((prev) => ({ ...prev, name: trimmed }));
              onNavigate('appearance');
            } else {
              const err = onSaveTheme(themeInput.trim());
              if (err) setThemeError(err);
              else onNavigate('theme');
            }
          }}
          className="flex flex-col gap-1 p-1"
        >
          <div style={{ color: MC_COLORS.yellow }}>
            {menu.view === 'rename' ? 'Type name, Enter to confirm' : 'Theme name'}
          </div>
          <input
            type="text"
            autoFocus
            value={menu.view === 'rename' ? nameInput : themeInput}
            onChange={(e) => {
              if (menu.view === 'rename') setNameInput(e.target.value);
              else {
                setThemeInput(e.target.value);
                setThemeError(null);
              }
            }}
            onKeyDown={(e) => {
              if (e.key === 'Escape') {
                e.stopPropagation();
                onNavigate(menu.view === 'rename' ? 'appearance' : 'theme');
              }
            }}
            style={{ fontSize, fontFamily: 'var(--font-mc), monospace' }}
            className="w-full border border-white/25 bg-black/60 px-1.5 py-1 text-white focus:border-[#FFAA00] focus:outline-none"
          />
          {themeError && (
            <div style={{ color: MC_COLORS.red }} className="leading-snug">
              {themeError}
            </div>
          )}
          <div className="flex items-center gap-2 pt-0.5">
            <button
              type="submit"
              style={{ color: MC_COLORS.green }}
              className={`px-1 py-0.5 ${ROW_HOVER}`}
            >
              Confirm
            </button>
            <button
              type="button"
              onClick={() => onNavigate(menu.view === 'rename' ? 'appearance' : 'theme')}
              style={{ color: MC_COLORS.gray }}
              className={`px-1 py-0.5 ${ROW_HOVER}`}
            >
              Cancel
            </button>
          </div>
        </form>
      )}

      {/* TemplateListPanel */}
      {menu.view === 'template_lines' && (
        <div className="flex flex-col">
          <div className="px-1.5 py-0.5" style={{ color: MC_COLORS.yellow }}>
            Template Lines
          </div>
          <div className="max-h-[200px] overflow-y-auto">
            {list.templateLines.map((line, i) =>
              editingLineIdx === i ? (
                <form
                  key={i}
                  onSubmit={(e) => {
                    e.preventDefault();
                    onUpdateList((prev) => ({
                      ...prev,
                      templateLines: prev.templateLines.map((l, idx) =>
                        idx === i ? lineDraft : l
                      ),
                    }));
                    setEditingLineIdx(null);
                  }}
                  className="flex flex-col gap-1 px-1.5 py-1"
                >
                  <input
                    type="text"
                    autoFocus
                    value={lineDraft}
                    onChange={(e) => setLineDraft(e.target.value)}
                    style={{ fontSize, fontFamily: 'var(--font-mc), monospace' }}
                    className="w-full border border-[#FFAA00] bg-black/70 px-1 py-0.5 text-white focus:outline-none"
                  />
                  <div className="flex gap-2">
                    <button type="submit" style={{ color: MC_COLORS.green }}>
                      Save
                    </button>
                    <button
                      type="button"
                      style={{ color: MC_COLORS.gray }}
                      onClick={() => setEditingLineIdx(null)}
                    >
                      Cancel
                    </button>
                  </div>
                </form>
              ) : (
                <div
                  key={i}
                  className={`flex items-center justify-between gap-1 px-1.5 py-0.5 ${ROW_HOVER}`}
                >
                  <button
                    type="button"
                    onClick={() => {
                      setEditingLineIdx(i);
                      setLineDraft(line);
                    }}
                    className="min-w-0 flex-1 truncate text-left text-white"
                  >
                    <span style={{ color: MC_COLORS.gray }}>#{i + 1} </span>
                    {line || <span style={{ color: MC_COLORS.gray }}>(empty line)</span>}
                  </button>
                  <button
                    type="button"
                    aria-label={`Remove line ${i + 1}`}
                    onClick={() =>
                      onUpdateList((prev) => ({
                        ...prev,
                        templateLines: prev.templateLines.filter((_, idx) => idx !== i),
                      }))
                    }
                    style={{ color: MC_COLORS.gray }}
                    className="px-0.5 hover:text-[#FF5555]"
                  >
                    ✕
                  </button>
                </div>
              )
            )}
          </div>
          <button
            type="button"
            onClick={() => {
              const nextIdx = list.templateLines.length;
              onUpdateList((prev) => ({
                ...prev,
                templateLines: [...prev.templateLines, 'FPS {fps} · TPS {tps:1}'],
              }));
              setEditingLineIdx(nextIdx);
              setLineDraft('FPS {fps} · TPS {tps:1}');
            }}
            style={{ color: MC_COLORS.green }}
            className={`w-full px-1.5 py-1 text-left transition-colors ${ROW_HOVER}`}
          >
            + Add line
          </button>
          <button
            type="button"
            onClick={() => onNavigate('context')}
            style={{ color: MC_COLORS.gray }}
            className={`w-full px-1.5 py-1 text-left transition-colors ${ROW_HOVER}`}
          >
            ◀  Back
          </button>
        </div>
      )}

      {/* DeletePanel */}
      {menu.view === 'delete' && (
        <div className="flex flex-col">
          <div className="px-1.5 py-0.5" style={{ color: MC_COLORS.yellow }}>
            Delete List?
          </div>
          <div className="truncate px-1.5 pb-1 text-white">{list.name}</div>
          <button
            type="button"
            onClick={onDelete}
            style={{ color: MC_COLORS.red }}
            className={`w-full px-1.5 py-1 text-left transition-colors ${ROW_HOVER}`}
          >
            Delete
          </button>
          <button
            type="button"
            onClick={onCloseMenu}
            style={{ color: MC_COLORS.gray }}
            className={`w-full px-1.5 py-1 text-left transition-colors ${ROW_HOVER}`}
          >
            Cancel
          </button>
        </div>
      )}
    </div>
  );
}
