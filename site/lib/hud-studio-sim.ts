import { ALL_STATS, type SceneBackdrop, type StatEntry } from './minetuner-data';

/** Exact COLOR_SWATCHES from bottled.minetuner.gui.panel.ColorScalePanel */
export const STUDIO_COLOR_SWATCHES = [
  '#FFFFFF', // white
  '#55FF55', // green
  '#FFFF55', // yellow
  '#FF5555', // red
  '#55FFFF', // cyan
  '#FF55FF', // magenta
  '#5555FF', // blue
  '#FFAA00', // orange
] as const;

/** Exact Minecraft § color codes used by editor panels */
export const MC_COLORS = {
  green: '#55FF55',
  red: '#FF5555',
  yellow: '#FFFF55',
  cyan: '#55FFFF',
  white: '#FFFFFF',
  gray: '#AAAAAA',
  darkGray: '#555555',
  amber: '#FFAA00',
} as const;

export const DEFAULT_STAT_ORDER: string[] = ALL_STATS.map((s) => s.token);

/** Exact prefixes from src/main/resources/assets/minetuner/lang/en_us.json */
const STAT_LABEL_PREFIX: Record<string, string> = {
  tps: 'TPS',
  mspt: 'MSPT',
  fps: 'FPS',
  frametime: 'Frametime',
  fps_avg: 'Avg FPS',
  fps_min: 'Min FPS',
  fps_max: 'Max FPS',
  fps_1low: '1% Low',
  fps_01low: '0.1% Low',
  ping: 'Ping',
  mem: 'Mem',
  cpu: 'CPU',
  gc: 'GC',
  rendered: 'Rendered',
  players: 'Players',
  gpu_temp: 'GPU Temp',
  gpu_clock: 'GPU Clock',
  gpu_usage: 'GPU Usage',
  vram_used: 'VRAM',
  health: 'Health',
  hunger: 'Hunger',
  saturation: 'Saturation',
  armor: 'Armor',
  air: 'Air',
  xplevel: 'XP Level',
  xpprogress: 'XP Progress',
  gamemode: 'Mode',
  slot: 'Slot',
  helditem: 'Holding',
  speed: 'Speed',
  vspeed: 'V-Speed',
  moving: 'Moving',
  entities: 'Entities',
  chunks: 'Chunks',
  biome: 'Biome',
  dimension: 'Dimension',
  weather: 'Weather',
  difficulty: 'Difficulty',
  light: 'Light',
  skylight: 'Sky Light',
  blocklight: 'Block Light',
  canseesky: 'Sees Sky',
  lookingat: 'Looking At',
  coords: 'XYZ',
  x: 'X',
  y: 'Y',
  z: 'Z',
  facing: 'Facing',
  yaw: 'Yaw',
  pitch: 'Pitch',
  chunkpos: 'Chunk',
  distance: 'Dist. from Spawn',
};

const SCENE_EXTRAS: Record<
  string,
  {
    yaw: number;
    pitch: number;
    weather: string;
    lookingAt: string;
    heldItem: string;
    entities: number;
    chunks: number;
    rendered: number;
    players: number;
    spawnDist: number;
  }
> = {
  valley: {
    yaw: 224.8,
    pitch: -8.4,
    weather: 'Clear',
    lookingAt: 'spruce_planks',
    heldItem: 'Diamond Pickaxe',
    entities: 98,
    chunks: 1089,
    rendered: 342,
    players: 14,
    spawnDist: 486.2,
  },
  alpine: {
    yaw: 138.2,
    pitch: -4.1,
    weather: 'Clear',
    lookingAt: 'cobblestone',
    heldItem: 'Spyglass',
    entities: 74,
    chunks: 1225,
    rendered: 418,
    players: 14,
    spawnDist: 683.4,
  },
  nether: {
    yaw: 0.4,
    pitch: 6.2,
    weather: 'Clear',
    lookingAt: 'basalt',
    heldItem: 'Netherite Sword',
    entities: 62,
    chunks: 729,
    rendered: 289,
    players: 14,
    spawnDist: 60.5,
  },
  cave: {
    yaw: 91.6,
    pitch: 11.5,
    weather: 'Clear',
    lookingAt: 'amethyst_cluster',
    heldItem: 'Iron Pickaxe',
    entities: 51,
    chunks: 841,
    rendered: 214,
    players: 14,
    spawnDist: 224.7,
  },
};

export interface SimulatedTick {
  fps: number;
  frametime: number;
  fpsAvg: number;
  fpsMin: number;
  fpsMax: number;
  fps1Low: number;
  fps01Low: number;
  tps: number;
  mspt: number;
  ping: number;
  memUsed: number;
  memMax: number;
  memPct: number;
  cpu: number;
  gcMs: number;
  rendered: number;
  players: number;
  gpuTemp: number;
  gpuClock: number;
  gpuUsage: number;
  vramUsed: number;
  vramTotal: number;
  vramPct: number;
  health: number;
  hunger: number;
  saturation: number;
  armor: number;
  air: number;
  xpLevel: number;
  xpProgress: number;
  speed: number;
  vSpeed: number;
  moving: boolean;
  entities: number;
  chunks: number;
  yaw: number;
  pitch: number;
  distance: number;
  scene: SceneBackdrop;
}

export function simulateTick(tick: number, scene: SceneBackdrop): SimulatedTick {
  const wave = Math.sin(tick * 0.45);
  const wave2 = Math.cos(tick * 0.23);
  const wave3 = Math.sin(tick * 0.17 + 1.2);
  const dip = tick % 19 === 0 ? -74 : tick % 11 === 0 ? -28 : 0;

  const extra = SCENE_EXTRAS[scene.id] ?? SCENE_EXTRAS.alpine;

  const fps = Math.max(48, Math.round(142 + wave * 6 + wave2 * 4 + dip));
  const frametime = Number((1000 / fps).toFixed(2));
  const fpsAvg = Number((138.6 + wave3 * 2.1).toFixed(2));
  const fpsMin = Number((58.0 + Math.min(0, dip) * -0.05).toFixed(2));
  const fpsMax = Number((168.4 + Math.max(0, wave * 4)).toFixed(2));
  const fps1Low = Number(Math.max(46, 98.4 + wave2 * 4.2 + dip * 0.22).toFixed(2));
  const fps01Low = Number(Math.max(38, 76.2 + wave3 * 3.1 + dip * 0.18).toFixed(2));

  const tps = Number(
    Math.max(16.2, Math.min(20, 19.9 + wave2 * 0.1 - (dip < -40 ? 1.4 : 0))).toFixed(2)
  );
  const mspt = Number(Math.max(8.2, 11.4 - wave2 * 1.4 + (dip < -40 ? 8.5 : 0)).toFixed(2));
  const ping = Math.max(18, Math.round(32 + wave * 4 + (dip < -40 ? 18 : 0)));

  const memMax = 4096;
  const memUsed = Math.round(2360 + ((tick * 48) % 680) + wave * 35);
  const memPct = Math.round((memUsed / memMax) * 100);

  const cpu = Number(Math.max(14, Math.min(92, 28.4 + wave * 4.8 + (dip < -40 ? 14.5 : 0))).toFixed(2));
  const gcMs = 180 + Math.floor(tick / 6) * 14;

  const gpuTemp = Number((61.2 + wave2 * 2.6 + (dip < -40 ? 1.8 : 0)).toFixed(2));
  const gpuClock = Number((2580 + Math.round(wave * 45)).toFixed(2));
  const gpuUsage = Number(Math.max(32, Math.min(98, 72.4 + wave * 6.5 - dip * 0.12)).toFixed(2));
  const vramTotal = 12288;
  const vramUsed = Math.round(4820 + wave3 * 240);
  const vramPct = Math.round((vramUsed / vramTotal) * 100);

  const moving = tick % 5 !== 0;
  const speed = moving ? Number(Math.max(0.8, 4.3 + wave * 1.6).toFixed(2)) : 0;
  const vSpeed = Number((wave3 > 0.78 ? 2.4 : wave3 < -0.82 ? -3.1 : 0).toFixed(2));

  const health = Math.max(14, Math.min(20, 20 - (tick % 17 === 0 ? 2 : 0)));
  const hunger = Math.max(15, 19 - Math.floor((tick % 24) / 16));
  const saturation = Number((12.4 - (tick % 10) * 0.25).toFixed(2));
  const air = scene.id === 'alpine' && tick % 14 > 9 ? 240 : 300;
  const xpProgress = Number(((42 + tick * 2) % 100).toFixed(2));

  const yaw = Number((((extra.yaw + wave * 3.4) % 360) + 360) % 360);
  const pitch = Number((extra.pitch + wave2 * 1.8).toFixed(2));

  return {
    fps,
    frametime,
    fpsAvg,
    fpsMin,
    fpsMax,
    fps1Low,
    fps01Low,
    tps,
    mspt,
    ping,
    memUsed,
    memMax,
    memPct,
    cpu,
    gcMs,
    rendered: extra.rendered + Math.round(wave * 11),
    players: extra.players + (tick % 9 === 0 ? 1 : 0),
    gpuTemp,
    gpuClock,
    gpuUsage,
    vramUsed,
    vramTotal,
    vramPct,
    health,
    hunger,
    saturation,
    armor: 16,
    air,
    xpLevel: 34,
    xpProgress,
    speed,
    vSpeed,
    moving,
    entities: extra.entities + Math.round(wave2 * 4),
    chunks: extra.chunks,
    yaw,
    pitch,
    distance: extra.spawnDist,
    scene,
  };
}

/** Exact Minecraft threshold colors from MineTunerDataHolder.java / StatDefinition */
export function mcThresholdColor(
  value: number,
  good: number,
  warn: number,
  lowerIsBetter = false
): string {
  if (lowerIsBetter) {
    if (value <= good) return MC_COLORS.green;
    if (value <= warn) return MC_COLORS.yellow;
    return MC_COLORS.red;
  }
  if (value >= good) return MC_COLORS.green;
  if (value >= warn) return MC_COLORS.yellow;
  return MC_COLORS.red;
}

export function getStatNumericValue(statToken: string, sim: SimulatedTick): number {
  switch (statToken) {
    case 'fps':
      return sim.fps;
    case 'tps':
      return sim.tps;
    case 'mspt':
      return sim.mspt;
    case 'frametime':
      return sim.frametime;
    case 'fps_1low':
      return sim.fps1Low;
    case 'fps_01low':
      return sim.fps01Low;
    case 'ping':
      return sim.ping;
    case 'mem':
      return sim.memPct;
    case 'cpu':
      return sim.cpu;
    case 'gpu_temp':
      return sim.gpuTemp;
    case 'gpu_clock':
      return sim.gpuClock;
    case 'gpu_usage':
      return sim.gpuUsage;
    case 'vram_used':
      return sim.vramPct;
    case 'health':
      return sim.health;
    case 'hunger':
      return sim.hunger;
    case 'armor':
      return sim.armor;
    case 'speed':
      return sim.speed;
    default:
      return 0;
  }
}

export function getGraphBounds(statToken: string): {
  scaleMin: number;
  scaleMax: number;
  goodCutoff: number;
  warnCutoff: number;
  lowerIsBetter?: boolean;
} {
  switch (statToken) {
    case 'fps':
    case 'fps_1low':
    case 'fps_01low':
      return { scaleMin: 35, scaleMax: 165, goodCutoff: 60, warnCutoff: 30 };
    case 'tps':
      return { scaleMin: 15, scaleMax: 20.5, goodCutoff: 18, warnCutoff: 15 };
    case 'mspt':
      return { scaleMin: 5, scaleMax: 26, goodCutoff: 18, warnCutoff: 15, lowerIsBetter: true };
    case 'frametime':
      return { scaleMin: 4, scaleMax: 24, goodCutoff: 16.6, warnCutoff: 33.3, lowerIsBetter: true };
    case 'ping':
      return { scaleMin: 10, scaleMax: 80, goodCutoff: 60, warnCutoff: 120, lowerIsBetter: true };
    case 'mem':
      return { scaleMin: 40, scaleMax: 95, goodCutoff: 70, warnCutoff: 85, lowerIsBetter: true };
    case 'cpu':
      return { scaleMin: 10, scaleMax: 65, goodCutoff: 60, warnCutoff: 85, lowerIsBetter: true };
    case 'gpu_temp':
      return { scaleMin: 50, scaleMax: 90, goodCutoff: 70, warnCutoff: 85, lowerIsBetter: true };
    case 'gpu_clock':
      return { scaleMin: 2450, scaleMax: 2680, goodCutoff: 2400, warnCutoff: 2000 };
    case 'gpu_usage':
      return { scaleMin: 35, scaleMax: 100, goodCutoff: 90, warnCutoff: 98, lowerIsBetter: true };
    case 'vram_used':
      return { scaleMin: 25, scaleMax: 60, goodCutoff: 75, warnCutoff: 90, lowerIsBetter: true };
    case 'health':
      return { scaleMin: 0, scaleMax: 22, goodCutoff: 14, warnCutoff: 7 };
    case 'hunger':
      return { scaleMin: 0, scaleMax: 22, goodCutoff: 14, warnCutoff: 7 };
    case 'armor':
      return { scaleMin: 0, scaleMax: 22, goodCutoff: 12, warnCutoff: 6 };
    case 'speed':
      return { scaleMin: 0, scaleMax: 8, goodCutoff: 1, warnCutoff: 0.1 };
    default:
      return { scaleMin: 0, scaleMax: 100, goodCutoff: 60, warnCutoff: 30 };
  }
}

export function getStatDisplayColor(statToken: string, sim: SimulatedTick): string {
  switch (statToken) {
    case 'tps':
      return mcThresholdColor(sim.tps, 18, 15);
    case 'mspt':
      return mcThresholdColor(sim.tps, 18, 15);
    case 'fps':
      return mcThresholdColor(sim.fps, 60, 30);
    case 'frametime':
      return mcThresholdColor(sim.frametime, 16.6, 33.3, true);
    case 'fps_1low':
      return mcThresholdColor(sim.fps1Low, 60, 30);
    case 'fps_01low':
      return mcThresholdColor(sim.fps01Low, 60, 30);
    case 'ping':
      return mcThresholdColor(sim.ping, 60, 120, true);
    case 'mem':
      return mcThresholdColor(sim.memPct, 70, 85, true);
    case 'cpu':
      return mcThresholdColor(sim.cpu, 60, 85, true);
    case 'gpu_temp':
      return mcThresholdColor(sim.gpuTemp, 70, 85, true);
    case 'health':
      return mcThresholdColor(sim.health, 14, 7);
    case 'hunger':
      return mcThresholdColor(sim.hunger, 14, 7);
    case 'armor':
      return mcThresholdColor(sim.armor, 12, 6);
    case 'speed':
      return sim.speed > 5 ? MC_COLORS.cyan : sim.speed > 0.01 ? MC_COLORS.white : MC_COLORS.gray;
    case 'moving':
      return sim.moving ? MC_COLORS.green : MC_COLORS.gray;
    default:
      return MC_COLORS.white;
  }
}

export function formatStatParts(
  stat: StatEntry,
  sim: SimulatedTick,
  decimals: number
): { label: string; value: string } {
  const extra = SCENE_EXTRAS[sim.scene.id] ?? SCENE_EXTRAS.alpine;
  const label = STAT_LABEL_PREFIX[stat.token] ?? stat.label;
  const d = stat.decimals ? decimals : 0;

  let value: string;
  switch (stat.token) {
    case 'tps':
      value = sim.tps.toFixed(d);
      break;
    case 'mspt':
      value = sim.mspt.toFixed(d);
      break;
    case 'fps':
      value = String(sim.fps);
      break;
    case 'frametime':
      value = `${sim.frametime.toFixed(d)}ms`;
      break;
    case 'fps_avg':
      value = sim.fpsAvg.toFixed(d);
      break;
    case 'fps_min':
      value = sim.fpsMin.toFixed(d);
      break;
    case 'fps_max':
      value = sim.fpsMax.toFixed(d);
      break;
    case 'fps_1low':
      value = sim.fps1Low.toFixed(d);
      break;
    case 'fps_01low':
      value = sim.fps01Low.toFixed(d);
      break;
    case 'ping':
      value = `${sim.ping}ms`;
      break;
    case 'mem':
      value = `${sim.memUsed}/${sim.memMax}MB`;
      break;
    case 'cpu':
      value = `${sim.cpu.toFixed(d)}%`;
      break;
    case 'gc':
      value = `${sim.gcMs}ms`;
      break;
    case 'rendered':
      value = String(sim.rendered);
      break;
    case 'players':
      value = String(sim.players);
      break;
    case 'gpu_temp':
      value = `${sim.gpuTemp.toFixed(d)}°C`;
      break;
    case 'gpu_clock':
      value = `${sim.gpuClock.toFixed(d)}MHz`;
      break;
    case 'gpu_usage':
      value = `${sim.gpuUsage.toFixed(d)}%`;
      break;
    case 'vram_used':
      value = `${sim.vramUsed}/${sim.vramTotal}MB`;
      break;
    case 'health':
      value = `${sim.health}/20`;
      break;
    case 'hunger':
      value = String(sim.hunger);
      break;
    case 'saturation':
      value = sim.saturation.toFixed(d);
      break;
    case 'armor':
      value = String(sim.armor);
      break;
    case 'air':
      value = String(sim.air);
      break;
    case 'xplevel':
      value = String(sim.xpLevel);
      break;
    case 'xpprogress':
      value = `${sim.xpProgress.toFixed(d)}%`;
      break;
    case 'gamemode':
      value = 'survival';
      break;
    case 'slot':
      value = '1';
      break;
    case 'helditem':
      value = extra.heldItem;
      break;
    case 'speed':
      value = `${sim.speed.toFixed(d)} b/s`;
      break;
    case 'vspeed':
      value = `${sim.vSpeed.toFixed(d)} b/s`;
      break;
    case 'moving':
      value = String(sim.moving);
      break;
    case 'entities':
      value = String(sim.entities);
      break;
    case 'chunks':
      value = String(sim.chunks);
      break;
    case 'biome':
      value = sim.scene.biome;
      break;
    case 'dimension':
      value = sim.scene.dimension;
      break;
    case 'weather':
      value = extra.weather;
      break;
    case 'difficulty':
      value = 'Hard';
      break;
    case 'light':
      value = String(sim.scene.light);
      break;
    case 'skylight':
      value = String(sim.scene.skyLight);
      break;
    case 'blocklight':
      value = String(sim.scene.blockLight);
      break;
    case 'canseesky':
      value = sim.scene.skyLight > 0 ? 'true' : 'false';
      break;
    case 'lookingat':
      value = extra.lookingAt;
      break;
    case 'coords':
      value = `${sim.scene.coords.x} / ${sim.scene.coords.y} / ${sim.scene.coords.z}`;
      break;
    case 'x':
      value = String(sim.scene.coords.x);
      break;
    case 'y':
      value = String(sim.scene.coords.y);
      break;
    case 'z':
      value = String(sim.scene.coords.z);
      break;
    case 'facing':
      value = sim.scene.facing;
      break;
    case 'yaw':
      value = sim.yaw.toFixed(d);
      break;
    case 'pitch':
      value = sim.pitch.toFixed(d);
      break;
    case 'chunkpos':
      value = `${Math.floor(sim.scene.coords.x / 16)}, ${Math.floor(sim.scene.coords.z / 16)}`;
      break;
    case 'distance':
      value = sim.distance.toFixed(d);
      break;
    default:
      value = stat.sampleValue;
  }

  return { label, value };
}

/** Builds a raw-value override map for TemplateEngine.renderRuns */
export function buildTemplateOverrides(sim: SimulatedTick): Record<string, string | number> {
  const out: Record<string, string | number> = {};
  for (const stat of ALL_STATS) {
    if (stat.decimals) {
      // Pass numeric value so {token:N} decimal modifiers work live
      switch (stat.token) {
        case 'tps':
          out.tps = sim.tps;
          break;
        case 'mspt':
          out.mspt = sim.mspt;
          break;
        case 'frametime':
          out.frametime = sim.frametime;
          break;
        case 'fps_avg':
          out.fps_avg = sim.fpsAvg;
          break;
        case 'fps_min':
          out.fps_min = sim.fpsMin;
          break;
        case 'fps_max':
          out.fps_max = sim.fpsMax;
          break;
        case 'fps_1low':
          out.fps_1low = sim.fps1Low;
          break;
        case 'fps_01low':
          out.fps_01low = sim.fps01Low;
          break;
        case 'cpu':
          out.cpu = sim.cpu;
          break;
        case 'gpu_temp':
          out.gpu_temp = sim.gpuTemp;
          break;
        case 'gpu_clock':
          out.gpu_clock = sim.gpuClock;
          break;
        case 'gpu_usage':
          out.gpu_usage = sim.gpuUsage;
          break;
        case 'saturation':
          out.saturation = sim.saturation;
          break;
        case 'xpprogress':
          out.xpprogress = sim.xpProgress;
          break;
        case 'speed':
          out.speed = sim.speed;
          break;
        case 'vspeed':
          out.vspeed = sim.vSpeed;
          break;
        case 'yaw':
          out.yaw = sim.yaw;
          break;
        case 'pitch':
          out.pitch = sim.pitch;
          break;
        case 'distance':
          out.distance = sim.distance;
          break;
        default:
          out[stat.token] = formatStatParts(stat, sim, 1).value;
      }
    } else {
      out[stat.token] = formatStatParts(stat, sim, 0).value;
    }
  }
  return out;
}

export function buildInitialGraphHistory(scene: SceneBackdrop, count = 48): Record<string, number[]> {
  const history: Record<string, number[]> = {};
  const graphable = ALL_STATS.filter((s) => s.graph);
  for (const stat of graphable) {
    history[stat.token] = [];
  }
  for (let i = -count; i < 0; i++) {
    const sim = simulateTick(i + count, scene);
    for (const stat of graphable) {
      history[stat.token].push(getStatNumericValue(stat.token, sim));
    }
  }
  return history;
}

export function appendGraphHistory(
  prev: Record<string, number[]>,
  sim: SimulatedTick
): Record<string, number[]> {
  const next: Record<string, number[]> = {};
  for (const [token, arr] of Object.entries(prev)) {
    next[token] = [...arr.slice(1), getStatNumericValue(token, sim)];
  }
  return next;
}
