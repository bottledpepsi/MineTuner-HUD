import { STAT_BY_TOKEN, type StatEntry } from './minetuner-data';

export interface LiteralToken {
  kind: 'literal';
  text: string;
}

export interface StatToken {
  kind: 'stat';
  stat: StatEntry;
  decimals: number | null;
  graph: boolean;
  color: string | null;
  raw: string;
}

export type ParsedToken = LiteralToken | StatToken;

export interface TemplateWarning {
  raw: string;
  reason: string;
}

export interface ParsedLine {
  tokens: ParsedToken[];
  warnings: TemplateWarning[];
}

export interface ColoredRun {
  text: string;
  color: string;
  isGraph?: boolean;
  stat?: StatEntry;
}

const HEX_COLOR_RE = /^#([0-9a-fA-F]{3}|[0-9a-fA-F]{6})$/;

export function expandHexColor(raw: string): string | null {
  if (!HEX_COLOR_RE.test(raw)) return null;
  if (raw.length === 4) {
    const [, r, g, b] = raw;
    return `#${r}${r}${g}${g}${b}${b}`.toUpperCase();
  }
  return raw.toUpperCase();
}

export function tryParseTokenBody(
  body: string
): { token: StatToken } | { warning: TemplateWarning } {
  const raw = `{${body}}`;
  if (!body.trim()) {
    return { warning: { raw, reason: 'Empty token body.' } };
  }

  const colonIdx = body.indexOf(':');
  const name = (colonIdx === -1 ? body : body.slice(0, colonIdx)).trim().toLowerCase();
  const stat = STAT_BY_TOKEN.get(name);
  if (!stat) {
    return { warning: { raw, reason: `Unknown token "${name}".` } };
  }

  let decimals: number | null = null;
  let graph = false;
  let color: string | null = null;

  if (colonIdx !== -1) {
    const modifierStr = body.slice(colonIdx + 1);
    if (!modifierStr.trim()) {
      return { warning: { raw, reason: 'Colon present with no modifiers after it.' } };
    }

    const parts = modifierStr.split(',');
    for (const part of parts) {
      const trimmed = part.trim();
      if (!trimmed) {
        return { warning: { raw, reason: 'Empty modifier between commas.' } };
      }

      const eqIdx = trimmed.indexOf('=');
      if (eqIdx === -1) {
        if (!/^\+?\d+$/.test(trimmed)) {
          return { warning: { raw, reason: `Invalid decimal modifier "${trimmed}".` } };
        }
        const n = Number.parseInt(trimmed, 10);
        if (n < 0 || n > 6) {
          return { warning: { raw, reason: `Decimals must be between 0 and 6. Got ${n}.` } };
        }
        if (!stat.decimals) {
          return { warning: { raw, reason: `${stat.label} does not support decimals.` } };
        }
        decimals = n;
      } else {
        const key = trimmed.slice(0, eqIdx).trim().toLowerCase();
        const val = trimmed.slice(eqIdx + 1).trim();

        if (key === 'graph') {
          const flag = val.toLowerCase();
          if (flag !== 'true' && flag !== 'false') {
            return {
              warning: { raw, reason: `graph= expects "true" or "false". Got "${val}".` },
            };
          }
          if (flag === 'true' && !stat.graph) {
            return { warning: { raw, reason: `${stat.label} does not support graphs.` } };
          }
          graph = flag === 'true';
        } else if (key === 'color') {
          const expanded = expandHexColor(val);
          if (!expanded) {
            return {
              warning: { raw, reason: `Invalid hex color "${val}". Use #RGB or #RRGGBB.` },
            };
          }
          color = expanded;
        } else {
          return { warning: { raw, reason: `Unknown modifier key "${key}".` } };
        }
      }
    }
  }

  return {
    token: {
      kind: 'stat',
      stat,
      decimals,
      graph,
      color,
      raw,
    },
  };
}

export function parseTemplateLine(line: string): ParsedLine {
  const tokens: ParsedToken[] = [];
  const warnings: TemplateWarning[] = [];
  let literal = '';

  const flushLiteral = () => {
    if (literal.length > 0) {
      tokens.push({ kind: 'literal', text: literal });
      literal = '';
    }
  };

  let i = 0;
  while (i < line.length) {
    const ch = line[i];
    if (ch === '{') {
      if (line[i + 1] === '{') {
        literal += '{';
        i += 2;
        continue;
      }
      const closeIdx = line.indexOf('}', i + 1);
      if (closeIdx === -1) {
        literal += line.slice(i);
        break;
      }
      const body = line.slice(i + 1, closeIdx);
      const parsed = tryParseTokenBody(body);
      if ('warning' in parsed) {
        warnings.push(parsed.warning);
        literal += parsed.warning.raw;
      } else {
        flushLiteral();
        tokens.push(parsed.token);
      }
      i = closeIdx + 1;
    } else if (ch === '}' && line[i + 1] === '}') {
      literal += '}';
      i += 2;
    } else {
      literal += ch;
      i += 1;
    }
  }

  flushLiteral();
  return { tokens, warnings };
}

export function formatStatValue(
  stat: StatEntry,
  decimals: number | null,
  overrides?: Record<string, string | number>
): string {
  const live = overrides?.[stat.token];
  if (live !== undefined) {
    if (typeof live === 'number' && decimals !== null) {
      return live.toFixed(decimals);
    }
    return String(live);
  }
  if (decimals !== null && stat.sampleNumeric !== undefined && stat.decimals) {
    return stat.sampleNumeric.toFixed(decimals);
  }
  return stat.sampleValue;
}

export function renderRuns(
  tokens: ParsedToken[],
  baseColor: string,
  overrides?: Record<string, string | number>
): ColoredRun[] {
  const runs: ColoredRun[] = [];

  for (const token of tokens) {
    if (token.kind === 'literal') {
      const prev = runs[runs.length - 1];
      if (prev && !prev.isGraph && prev.color === baseColor) {
        prev.text += token.text;
      } else {
        runs.push({ text: token.text, color: baseColor });
      }
    } else if (token.graph) {
      runs.push({
        text: '',
        color: token.color ?? baseColor,
        isGraph: true,
        stat: token.stat,
      });
    } else {
      const text = formatStatValue(token.stat, token.decimals, overrides);
      const color = token.color ?? baseColor;
      const prev = runs[runs.length - 1];
      if (prev && !prev.isGraph && prev.color === color) {
        prev.text += text;
      } else {
        runs.push({ text, color });
      }
    }
  }

  return runs;
}

export function thresholdColor(
  value: number,
  goodMin: number,
  warnMin: number,
  lowerIsBetter = false
): string {
  if (lowerIsBetter) {
    if (value <= goodMin) return '#55FF55';
    if (value <= warnMin) return '#F5C542';
    return '#FF5555';
  }
  if (value >= goodMin) return '#55FF55';
  if (value >= warnMin) return '#F5C542';
  return '#FF5555';
}
