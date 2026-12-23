import test from 'node:test';
import assert from 'node:assert/strict';
import {
  expandHexColor,
  parseTemplateLine,
  renderRuns,
  thresholdColor,
} from './template-engine';
import { ALL_STATS, filterStats } from './minetuner-data';

test('dataset includes all 52 MineTuner stats across four categories', () => {
  assert.equal(ALL_STATS.length, 52);
  const categories = new Set(ALL_STATS.map((s) => s.category));
  assert.deepEqual(categories, new Set(['performance', 'player', 'world', 'position']));
});

test('filterStats filters by category, capability flags, and query', () => {
  const gpuStats = filterStats(ALL_STATS, {
    category: 'performance',
    query: 'gpu',
    onlyGraph: true,
    onlyThreshold: false,
    onlyDecimals: false,
  });
  assert.equal(gpuStats.length, 4);
  assert.deepEqual(
    gpuStats.map((s) => s.token),
    ['gpu_temp', 'gpu_clock', 'gpu_usage', 'vram_used']
  );

  const empty = filterStats(ALL_STATS, {
    category: 'all',
    query: 'nonexistent_stat_xyz',
    onlyGraph: false,
    onlyThreshold: false,
    onlyDecimals: false,
  });
  assert.equal(empty.length, 0);
});

test('expandHexColor expands 3-digit shorthand and rejects invalid strings', () => {
  assert.equal(expandHexColor('#5f5'), '#55FF55');
  assert.equal(expandHexColor('#ffaa00'), '#FFAA00');
  assert.equal(expandHexColor('notahex'), null);
  assert.equal(expandHexColor('#12345'), null);
});

test('parseTemplateLine handles escaping, valid modifiers, and run coalescing', () => {
  const parsed = parseTemplateLine('{{fps}} {fps} | TPS: {tps:2,color=#5f5} | {ping}ms}}');
  assert.equal(parsed.warnings.length, 0);

  const runs = renderRuns(parsed.tokens, '#FFFFFF', { fps: 144, tps: 19.864, ping: 42 });
  assert.equal(runs.length, 3);
  assert.equal(runs[0].text, '{fps} 144 | TPS: ');
  assert.equal(runs[0].color, '#FFFFFF');
  assert.equal(runs[1].text, '19.86');
  assert.equal(runs[1].color, '#55FF55');
  assert.equal(runs[2].text, ' | 42ms}');
});

test('parseTemplateLine keeps malformed tokens verbatim and emits warnings', () => {
  const samples = [
    '{}',
    '{tpss}',
    '{tps:}',
    '{tps:1,,graph=true}',
    '{tps:99}',
    '{entities:2}',
    '{biome:graph=true}',
    '{tps:graph=maybe}',
    '{tps:color=bad}',
    '{tps:foo=1}',
  ];

  for (const input of samples) {
    const parsed = parseTemplateLine(input);
    assert.equal(parsed.warnings.length, 1, `Expected warning for ${input}`);
    assert.equal(parsed.tokens[0].kind, 'literal');
    assert.equal(parsed.tokens[0].text, input);
  }
});

test('parseTemplateLine supports graph=true on graphable stats', () => {
  const parsed = parseTemplateLine('{fps:graph=true}');
  assert.equal(parsed.warnings.length, 0);
  const runs = renderRuns(parsed.tokens, '#FFFFFF');
  assert.equal(runs.length, 1);
  assert.equal(runs[0].isGraph, true);
  assert.equal(runs[0].stat?.token, 'fps');
});

test('thresholdColor handles higher-is-better and lower-is-better stats', () => {
  assert.equal(thresholdColor(19.5, 18, 15, false), '#55FF55');
  assert.equal(thresholdColor(16, 18, 15, false), '#F5C542');
  assert.equal(thresholdColor(12, 18, 15, false), '#FF5555');

  assert.equal(thresholdColor(35, 60, 120, true), '#55FF55');
  assert.equal(thresholdColor(85, 60, 120, true), '#F5C542');
  assert.equal(thresholdColor(160, 60, 120, true), '#FF5555');
});
