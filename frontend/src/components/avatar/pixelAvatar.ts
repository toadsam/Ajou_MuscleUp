// 짐 플로어(v2) 픽셀 아바타 — 24×32 그리드에 리프터를 그린다.
//
// 그리는 순서: 몸(뒤→앞) → 자동 외곽선(빈 칸 중 몸에 맞닿은 곳을 검정으로) → 효과(외곽선 없음).
// 좌표는 칸 단위, 몸은 0..23 열 / 0..31 행 안에 그린다. 머리 위로 든 바벨과 원판은
// 그 바깥(음수 행, -16..39 열)까지 나가고, SVG overflow 로 보인다.
// 몸은 11/12 열 사이를 축으로 좌우 대칭이라 왼쪽만 그리고 거울로 복사한다.
//
// 운동 동작(spec.action): 운동 세션에서 지금 종목의 동작을 두 프레임(0 시작 자세 · 1 힘주는 자세)으로 그린다.
// 정면: 스쿼트 · 데드리프트 · 프레스 · 컬 · 레이즈 · 플라이 · 턱걸이 · 레그 레이즈 · 알통.
// 옆모습(buildSideArt): 벤치프레스 · 푸시업 — 정면으로는 누운 자세가 안 보여서.
// 기구 운동 옆모습(레그 프레스 · 랫풀다운 등)은 pixelPoses.ts 의 관절 좌표 데이터로 그린다.
// 바벨 원판은 실제 무게대로(plates, 무거운 것이 안쪽) 국제 규격 색으로 끼운다.

import {
  BAR,
  COLLAR,
  INK,
  IRON,
  MAX_PIXEL_PLATES,
  PLATE_COLORS,
  Grid,
  disc,
  plateColors,
  shade,
  type Palette,
} from "./pixelGrid";
import { buildPoseArt, drawSideHead, isPoseKind, type PoseKind } from "./pixelPoses";

export { CELL, GRID_BOTTOM, GRID_LEFT, GRID_RIGHT, GRID_TOP, GRID_W, INK } from "./pixelGrid";

export type Pose = "stand" | "flex" | "overhead";
export type Risk = "normal" | "warning" | "critical";

export type ActionKind =
  | "squat"
  | "deadlift"
  | "press"
  | "curl"
  | "raise"
  | "fly"
  | "pullup"
  | "legraise"
  | "bench"
  | "pushup"
  | "flex"
  | PoseKind;
/** barbell 은 원판을 끼우고, dumbbell 은 손에 덤벨, machine · none 은 맨손 */
export type Equip = "barbell" | "dumbbell" | "machine" | "none";
/** 원판 한 장: size 0 큰 원판(10kg 이상) · 1 5kg · 2 그보다 작은 것 */
export type PixelPlate = { color: string; size: 0 | 1 | 2 };
export type PixelAction = { kind: ActionKind; frame: 0 | 1; equip: Equip; plates: PixelPlate[] };

export type PixelAvatarSpec = {
  /** 근육 단계 0(마름) ~ 3(거구) */
  build: 0 | 1 | 2 | 3;
  /** 체지방이 높으면 1 */
  fat: 0 | 1;
  female: boolean;
  /** 시드에서 고른 머리 모양 0..3 */
  hairStyle: number;
  /** 시드에서 고른 눈 모양 0..2 */
  eyeStyle: number;
  pose: Pose;
  /** 티어 0(BRONZE) ~ 7(CHALLENGER) — 장비가 하나씩 늘어난다 */
  tierStep: number;
  /** 머리 위 바벨에 끼운 원판 수(한쪽) 0..3 */
  plates: number;
  resting: boolean;
  risk: Risk;
  colors: {
    skin: string;
    hair: string;
    tank: string;
  };
  /** 진화 갈래 시그니처 마크 색 (없으면 안 그림) */
  emblem: string | null;
  /** 눈 색(기본 검정). 그림자(ShadowSprite)만 빨간 원판 색을 쓴다 */
  eyeColor?: string;
  /** 운동 직후 펌핑(땀 · 김). 근육 한 단계는 AvatarRenderer 가 build 에 더한다 */
  pumped?: boolean;
  /** 운동 동작(있으면 pose · plates 대신) */
  action?: PixelAction | null;
  skills: {
    aura: boolean;
    wave: boolean;
    burst: boolean;
  };
};

export type PixelRun = { x: number; y: number; w: number; color: string };
export type PixelEffect = { x: number; y: number; w: number; h: number; color: string; className: string; delay: number };

export type PixelAvatarArt = {
  runs: PixelRun[];
  effects: PixelEffect[];
  /** 눈꺼풀(치비 · 뜬 눈일 때만): 잠깐 보였다 사라지며 눈을 깜빡인다 */
  lids?: { x: number; y: number; w: number; h: number; color: string }[];
  /** 머리 위 근근이(치비 · 서기 · 알통 · 휴식일 때만). 따로 묶어 그려서 기쁠 때 혼자 폴짝 뛴다 */
  buddy?: { runs: PixelRun[]; mood: "idle" | "happy" | "sleepy" };
  /** 꾸미기 이미지를 덮을 영역(칸 단위) */
  regions: {
    face: { x: number; y: number; w: number; h: number };
    body: { x: number; y: number; w: number; h: number };
    emblem: { x: number; y: number; w: number; h: number };
  };
};

function paletteFor(spec: PixelAvatarSpec): Palette {
  const tier = spec.tierStep;
  const tank = spec.colors.tank;
  const chalk = "#F4F2EC";
  const chalkHands = tier >= 5 || (!spec.action && spec.pose === "overhead") || spec.action?.equip === "barbell";
  return {
    skin: spec.colors.skin,
    skinShade: shade(spec.colors.skin, 0.14),
    hair: spec.colors.hair,
    tank,
    tankShade: shade(tank, 0.22),
    chalk,
    handColor: chalkHands ? chalk : spec.colors.skin,
    wraps: "#EEECE6",
    shorts: "#2B3A67",
    shoe: tier >= 7 ? "#F0BE2E" : "#E8E6E0",
    headband: tank.toUpperCase() === "#D9302A" ? "#2F6FD0" : "#D9302A",
  };
}

type Box = { x0: number; x1: number; y0: number; y1: number };
type ArmStyle = "stand" | "flex" | "overhead" | "rack" | "rackLow" | "curl" | "wide" | "front" | "hang";

/** 정면 바벨: y 행에 봉, xIn 열(왼쪽 안쪽 원판의 오른쪽 끝)부터 바깥으로 무거운 원판부터 끼운다 */
export function drawBar(g: Grid, y: number, xIn: number, plates: PixelPlate[]) {
  const list = plates.slice(0, MAX_PIXEL_PLATES);
  const widths = list.map((p) => (p.size === 0 ? 2 : 1));
  const total = widths.reduce((a, w) => a + w, 0);
  const colors = plateColors(list);
  g.mirrorRect(xIn - total - 1, 11, y, y, BAR); // 봉(원판 바깥으로 슬리브가 한 칸 나온다)
  let x = xIn;
  list.forEach((p, i) => {
    const h = p.size === 0 ? 3 : p.size === 1 ? 2 : 1;
    g.mirrorRect(x - widths[i] + 1, x, y - h, y + h, colors[i]);
    x -= widths[i];
  });
  g.mirrorRect(xIn + 1, xIn + 1, y - 1, y + 1, COLLAR);
}

export function buildPixelAvatar(spec: PixelAvatarSpec): PixelAvatarArt {
  const act = spec.action ?? null;
  const pal = paletteFor(spec);
  if (act && (act.kind === "bench" || act.kind === "pushup")) return buildSideArt(spec, act, pal);
  if (act && isPoseKind(act.kind)) return buildPoseArt(spec, act, pal);

  const g = new Grid();
  const { build: b, fat, tierStep: tier, pose } = spec;
  const { skin, skinShade, hair, tank, tankShade, chalk, handColor, wraps, shorts, shoe, headband } = pal;

  // ---- 치수 ----
  const hwShoulder = 4 + b; // 어깨 반폭
  const hwChest = Math.max(4, 3 + b);
  const hwWaist = 4 + (b >= 3 ? 1 : 0) + fat;
  const hwShorts = 4 + (b >= 3 ? 1 : 0) + fat;
  const armT = 2 + (b >= 2 ? 1 : 0) + (b >= 3 ? 1 : 0); // 팔 두께
  const legW = 2 + (b >= 2 ? 1 : 0) + (b >= 3 ? 1 : 0);
  const xs = 12 - hwShoulder; // 왼쪽 어깨 끝 열

  // ---- 운동 동작 ----
  const kind = act?.kind ?? null;
  const f = act?.frame ?? 0;
  const equip = act?.equip ?? "none";
  // 프레임 1: 스쿼트 · 데드는 몸을 내리고(행 +), 턱걸이는 올린다(행 -)
  const drop = f === 1 ? (kind === "squat" ? 3 : kind === "deadlift" ? 2 : kind === "pullup" ? -5 : 0) : 0;
  const bentLegs = f === 1 && (kind === "squat" || kind === "deadlift");
  const ARMS: Partial<Record<ActionKind, [ArmStyle, ArmStyle]>> = {
    squat: equip === "barbell" ? ["rack", "rack"] : ["stand", "stand"],
    deadlift: ["stand", "stand"],
    press: ["rackLow", "overhead"],
    curl: ["stand", "curl"],
    raise: ["stand", "wide"],
    fly: ["wide", "front"],
    pullup: ["hang", "hang"],
    legraise: ["hang", "hang"],
    flex: ["stand", "flex"],
    bench: ["stand", "stand"],
    pushup: ["stand", "stand"],
  };
  const arms: ArmStyle = kind ? (ARMS[kind]?.[f] ?? "stand") : pose;

  // 팔 모양: 팔(segs)과 손(hand)의 왼쪽 칸. 오른쪽은 거울
  const overheadX1 = Math.min(5, xs + 1); // 귀(7열)와 붙지 않게 5열까지
  const overheadX0 = Math.max(3, overheadX1 - armT + 1);
  const armBoxes = (): { segs: Box[]; hand: Box; wrap: number | null } => {
    const ax0 = xs - armT;
    switch (arms) {
      case "flex": {
        const ox0 = Math.max(1, xs - 2 - armT);
        const ox1 = ox0 + armT - 1;
        const segs: Box[] = [
          { x0: ox0, x1: xs - 1, y0: 13, y1: 13 + armT - 1 }, // 위팔(가로)
          { x0: ox0, x1: ox1, y0: 7, y1: 12 }, // 아래팔(세로)
        ];
        if (b >= 1 && ox1 + 1 <= xs - 1) segs.push({ x0: ox1 + 1, x1: Math.min(ox1 + 2, xs - 1), y0: 11, y1: 12 }); // 알통
        return { segs, hand: { x0: ox0, x1: ox1, y0: 5, y1: 6 }, wrap: 7 };
      }
      case "overhead":
        return { segs: [{ x0: overheadX0, x1: overheadX1, y0: 2, y1: 13 }], hand: { x0: overheadX0, x1: overheadX1, y0: -2, y1: 1 }, wrap: 2 };
      case "hang":
        // 매달리기: 손은 철봉에 고정, 팔은 어깨까지(몸이 올라가면 짧아진다)
        return { segs: [{ x0: overheadX0, x1: overheadX1, y0: 1, y1: 13 + drop }], hand: { x0: overheadX0, x1: overheadX1, y0: -2, y1: 0 }, wrap: 1 };
      case "rack":
        // 바를 등(어깨 위)에 메고 손은 귀 옆
        return { segs: [{ x0: ax0, x1: xs - 1, y0: 12, y1: 15 }], hand: { x0: ax0, x1: xs - 1, y0: 10, y1: 11 }, wrap: 12 };
      case "rackLow":
        // 바를 쇄골 앞에
        return { segs: [{ x0: ax0, x1: xs - 1, y0: 13, y1: 15 }], hand: { x0: ax0, x1: xs - 1, y0: 11, y1: 12 }, wrap: null };
      case "curl": {
        // 아래팔이 앞으로 올라와 손이 어깨 앞에
        const segs: Box[] = [{ x0: ax0, x1: xs - 1, y0: 15, y1: 19 }];
        if (b >= 1) segs.push({ x0: ax0 - 1, x1: ax0 - 1, y0: 15, y1: 17 }); // 알통
        return { segs, hand: { x0: ax0, x1: xs - 1, y0: 13, y1: 14 }, wrap: null };
      }
      case "wide": {
        const ox0 = xs - 7;
        return {
          segs: [{ x0: ox0, x1: xs - 1, y0: 13, y1: 13 + Math.min(armT, 3) - 1 }],
          hand: { x0: ox0 - 2, x1: ox0 - 1, y0: 13, y1: 14 },
          wrap: null,
        };
      }
      case "front":
        // 두 손을 가슴 앞에서 모은다
        return {
          segs: [
            { x0: xs - 2, x1: xs - 1, y0: 13, y1: 15 },
            { x0: xs - 2, x1: 9, y0: 15, y1: 16 },
          ],
          hand: { x0: 10, x1: 11, y0: 14, y1: 16 },
          wrap: null,
        };
      default: {
        const segs: Box[] = [{ x0: ax0, x1: xs - 1, y0: 14, y1: 21 }];
        if (b >= 2 && ax0 - 1 >= 1) segs.push({ x0: ax0 - 1, x1: ax0 - 1, y0: 15, y1: 16 }); // 이두
        return { segs, hand: { x0: ax0, x1: xs - 1, y0: 22, y1: 23 }, wrap: 21 };
      }
    }
  };
  const armArt = armBoxes();
  const hand = armArt.hand;
  const barXIn = Math.min(1, hand.x0 - 2);
  const plates = act?.plates ?? [];
  // 바벨이 몸 뒤(등에 멘 스쿼트 · 머리 위)인지 앞(데드 · 프레스 시작 · 컬)인지
  const barBehind = equip === "barbell" && (arms === "rack" || arms === "overhead");
  const barFront = equip === "barbell" && (arms === "stand" || arms === "rackLow" || arms === "curl");
  const barRow = arms === "overhead" ? -1 : hand.y0 + 1;

  // ---- 바벨(뒤) — 팔보다 먼저 그려서 손이 봉을 쥐게 ----
  if (!act && pose === "overhead") {
    const n = Math.max(1, Math.min(3, spec.plates));
    g.mirrorRect(-2 * n, 11, -1, -1, BAR); // 봉(원판 바깥으로 슬리브가 조금 나온다)
    for (let i = 0; i < n; i += 1) {
      // 두께 2칸 원판, 무거운 빨강이 안쪽
      g.mirrorRect(1 - 2 * i - 1, 1 - 2 * i, -4, 2, PLATE_COLORS[i]);
    }
    g.mirrorRect(2, 2, -2, 0, COLLAR); // 칼라
  }
  if (kind === "pullup" || kind === "legraise") g.rect(-6, 29, -1, -1, BAR); // 철봉(몸이 움직여도 그대로)
  g.oy = arms === "overhead" ? 0 : drop;
  if (barBehind) drawBar(g, barRow, barXIn, plates);

  // ---- 다리 · 신발 ----
  const legX0 = 11 - legW;
  if (bentLegs) {
    // 정면에서 본 앉은 자세: 반바지 바로 아래 무릎이 바깥으로, 정강이는 짧게
    g.oy = 0;
    const top = 24 + drop;
    g.mirrorRect(legX0 - 2, 9, top, top, skin);
    g.mirrorRect(legX0 - 2, legX0 - 3 + legW, top, 28, skin);
    g.mirrorRect(legX0 - 3, legX0 - 3 + legW, 29, 30, shoe);
  } else if (kind === "legraise" && f === 1) {
    // 무릎을 앞으로 들어 올려 다리가 짧아 보이고 신발 바닥이 보인다
    g.oy = 0;
    g.mirrorRect(legX0, 10, 25, 26, skin);
    g.mirrorRect(legX0 - 1, 10, 27, 28, shoe);
  } else {
    // 턱걸이로 올라가면 다리도 같이 올라간다
    g.oy = kind === "pullup" ? drop : 0;
    g.mirrorRect(legX0, 10, 25, 28, skin);
    if (tier >= 3) g.mirrorRect(legX0, 10, 26, 27, "#3A3D43"); // 무릎 보호대
    g.mirrorRect(legX0 - 1, 10, 29, 30, shoe);
  }
  g.oy = drop;

  // ---- 반바지 ----
  if (bentLegs) {
    g.band(hwShorts, 21, 23, shorts);
    g.rect(11, 12, 23, 23, null); // 가랑이
  } else {
    g.band(hwShorts, 21, 24, shorts);
    g.rect(11, 12, 24, 24, null); // 가랑이
  }

  // ---- 몸통(민소매) ----
  g.band(hwShoulder, 13, 14, tank);
  g.band(hwChest, 15, 17, tank);
  g.band(hwWaist + (fat ? 1 : 0), 18, 19, tank);
  g.band(hwWaist, 20, 20, tank);
  // 어깨(삼각근)는 살
  const delt = b >= 1 ? 2 : 1;
  g.mirrorRect(xs, xs + delt - 1, 13, 14, skin);
  if (b >= 1) g.mirrorRect(12 - hwChest, 12 - hwChest, 15, 15, skin);
  // 목 · 목선
  g.rect(b >= 2 ? 9 : 10, b >= 2 ? 14 : 13, 12, 12, skin);
  g.rect(10, 13, 13, 13, skin);
  // 가슴 음영
  if (b >= 2) g.band(hwChest - 1, 17, 17, tankShade); // 가슴 아래 음영 한 줄
  // 벨트
  if (tier >= 6) {
    g.band(hwWaist, 20, 20, "#F0BE2E");
    g.rect(10, 13, 19, 21, "#F0BE2E");
    g.rect(11, 12, 20, 20, "#B5850E");
  } else if (tier >= 2) {
    g.band(hwWaist, 20, 20, "#6B4A2E");
    g.rect(11, 12, 20, 20, tier >= 5 ? "#F0BE2E" : "#B8BBC0");
  }
  // 수건(휴식)
  if (spec.resting) {
    g.rect(xs, xs + 2, 13, 18, "#EEECE6");
  }

  // ---- 팔 ----
  // 매달린 팔과 머리 위로 든 손은 바에 붙어 있어 몸과 같이 움직이지 않는다
  if (arms === "hang" || arms === "overhead") g.oy = 0;
  armArt.segs.forEach((s) => g.mirrorRect(s.x0, s.x1, s.y0, s.y1, skin));
  if (tier >= 1 && armArt.wrap !== null) g.mirrorRect(hand.x0, hand.x1, armArt.wrap, armArt.wrap, wraps);
  g.mirrorRect(hand.x0, hand.x1, hand.y0, hand.y1, handColor);
  if (barFront) {
    drawBar(g, barRow, barXIn, plates);
    g.mirrorRect(hand.x0, hand.x1, hand.y0, hand.y1, handColor); // 봉 위로 주먹
  }
  if (equip === "dumbbell" && arms !== "hang") {
    // 덤벨(손잡이를 세로로 쥔 모양): 주먹 위아래로 쇳덩이
    g.mirrorRect(hand.x0, hand.x1, hand.y0 - 2, hand.y0 - 1, IRON);
    g.mirrorRect(hand.x0, hand.x1, hand.y1 + 1, hand.y1 + 2, IRON);
  }
  g.oy = drop;

  // ---- 머리 ----
  g.rect(8, 15, 4, 11, skin);
  g.mirrorSet(8, 4, null);
  g.mirrorSet(8, 11, null);
  g.mirrorRect(7, 7, 7, 8, skin); // 귀

  // 머리카락
  const style = spec.hairStyle % 4;
  if (spec.female) {
    g.rect(8, 15, 3, 5, hair);
    g.mirrorSet(8, 3, null);
    if (style % 2 === 0) {
      g.mirrorRect(7, 7, 4, 10, hair); // 긴 옆머리
    } else {
      g.rect(16, 17, 4, 9, hair); // 포니테일
      g.rect(17, 18, 6, 10, hair);
    }
    g.rect(12, 15, 6, 6, hair); // 앞머리
  } else if (style === 0) {
    g.rect(8, 15, 3, 4, hair); // 짧은 머리
    g.mirrorSet(8, 3, null);
  } else if (style === 1) {
    g.rect(8, 15, 3, 4, hair); // 삐죽 머리
    g.mirrorSet(8, 3, null);
    [9, 11, 14].forEach((x) => g.set(x, 2, hair));
  } else if (style === 2) {
    g.rect(8, 15, 2, 4, hair); // 플랫탑
  } else {
    g.rect(8, 15, 3, 4, hair); // 옆으로 넘긴 앞머리
    g.mirrorSet(8, 3, null);
    g.rect(8, 11, 5, 5, hair);
    g.set(7, 4, hair);
  }
  if (tier >= 4) g.rect(8, 15, 5, 5, headband);

  // 얼굴
  const eye = spec.eyeColor ?? INK;
  if (spec.resting) {
    g.rect(9, 10, 7, 7, INK);
    g.rect(13, 14, 7, 7, INK);
  } else {
    g.set(10, 7, eye);
    g.set(13, 7, eye);
    if (spec.eyeStyle === 1) {
      g.set(10, 8, eye);
      g.set(13, 8, eye);
    }
    if (spec.eyeStyle === 2 || spec.risk !== "normal") {
      g.set(spec.risk !== "normal" ? 9 : 10, 6, eye);
      g.set(spec.risk !== "normal" ? 14 : 13, 6, eye);
    }
  }
  if (spec.risk !== "normal" && !spec.resting) {
    g.set(10, 10, INK);
    g.rect(11, 12, 9, 9, INK);
    g.set(13, 10, INK); // 처진 입
  } else if (act ? act.frame === 1 && act.kind !== "flex" : pose === "overhead") {
    g.rect(11, 12, 9, 10, INK); // 힘주는 입
  } else if ((act ? act.kind === "flex" && act.frame === 1 : pose === "flex") || tier >= 5) {
    g.set(10, 9, INK);
    g.rect(11, 12, 10, 10, INK);
    g.set(13, 9, INK); // 웃음
  } else {
    g.rect(11, 12, 9, 9, INK);
  }
  g.mirrorSet(9, 9, skinShade); // 볼

  g.outline();

  // ---- 효과(외곽선 없음) ----
  const effects: PixelEffect[] = [];
  const fx = (x: number, y: number, color: string, className: string, delay = 0, w = 1, h = 1) =>
    effects.push({ x, y, w, h, color, className, delay });

  if (spec.emblem) {
    const mark = spec.emblem.toUpperCase() === tank.toUpperCase() ? chalk : spec.emblem;
    fx(11, 15, mark, "", 0, 2, 2);
  }
  if (spec.pumped && !spec.resting) {
    // 펌핑: 양쪽 관자놀이에 땀, 어깨 위로 김
    fx(16, 6, "#7EA7E9", "pxa-sweat", 0, 1, 2);
    fx(7, 7, "#7EA7E9", "pxa-sweat", 700, 1, 2);
    [
      [3, 10],
      [20, 9],
      [2, 15],
      [21, 14],
    ].forEach(([x, y], i) => fx(x, y, chalk, "pxa-dust", i * 350));
  }
  if (spec.risk !== "normal" && !spec.resting) {
    fx(17, 4, "#7EA7E9", "pxa-sweat", 0, 1, 2);
    if (spec.risk === "critical") fx(5, 6, "#7EA7E9", "pxa-sweat", 400, 1, 2);
  }
  if (spec.resting) {
    fx(18, 1, chalk, "pxa-zz", 0, 3, 1);
    fx(19, 2, chalk, "pxa-zz", 0, 1, 1);
    fx(18, 3, chalk, "pxa-zz", 0, 3, 1);
  }
  if (spec.skills.aura) {
    [
      [2, 12],
      [21, 9],
      [3, 20],
      [20, 18],
      [1, 26],
      [22, 25],
    ].forEach(([x, y], i) => fx(x, y, chalk, "pxa-dust", i * 260));
  }
  if (spec.skills.wave) {
    fx(1, 31, "#F0BE2E", "pxa-wave", 0, 4, 1);
    fx(19, 31, "#F0BE2E", "pxa-wave", 0, 4, 1);
  }
  if (spec.skills.burst) {
    [
      [2, 4],
      [21, 14],
      [1, 17],
    ].forEach(([x, y], i) => {
      fx(x, y - 1, "#F0BE2E", "pxa-spark", i * 300);
      fx(x - 1, y, "#F0BE2E", "pxa-spark", i * 300, 3, 1);
      fx(x, y + 1, "#F0BE2E", "pxa-spark", i * 300);
    });
  }

  return {
    runs: g.runs(),
    effects,
    regions: {
      face: { x: 9, y: 6, w: 6, h: 5 },
      body: { x: 12 - hwChest, y: 13, w: hwChest * 2, h: 8 },
      emblem: { x: 10, y: 15, w: 4, h: 3 },
    },
  };
}

/** 옆모습(머리가 왼쪽): 벤치프레스 · 푸시업. 정면 그림과 같은 색 · 같은 외곽선 규칙 */
function buildSideArt(spec: PixelAvatarSpec, act: PixelAction, pal: Palette): PixelAvatarArt {
  const g = new Grid();
  const { skin, tank, shorts, shoe, handColor } = pal;
  const b = spec.build;
  const tier = spec.tierStep;
  const f = act.frame;
  let face = { x: 1, y: 15, w: 5, h: 6 };

  if (act.kind === "bench") {
    // 벤치
    g.rect(4, 5, 23, 30, "#8E9197");
    g.rect(15, 16, 23, 30, "#8E9197");
    g.rect(2, 17, 21, 22, "#3A3D43");
    // 다리: 무릎을 세우고 발은 바닥에
    g.rect(18, 21, 17, 19, skin);
    g.rect(20, 21, 20, 28, skin);
    g.rect(20, 23, 29, 30, shoe);
    // 몸통 · 반바지 · 벨트
    g.rect(7, 14, b >= 2 ? 16 : 17, 20, tank);
    g.rect(15, 18, 17, 20, shorts);
    if (tier >= 2) g.rect(14, 14, 17, 20, tier >= 6 ? "#F0BE2E" : "#6B4A2E");
    // 목 · 머리(얼굴이 위, 뒤통수가 벤치에) — 치비 큰 머리
    g.rect(5, 6, 18, 20, skin);
    face = drawSideHead(g, [3, 18], [-1, 0], [0, -1], pal, { tier, resting: spec.resting, strain: f === 1 && !spec.resting, eye: spec.eyeColor ?? undefined, blush: !spec.eyeColor });
    // 팔 · 바벨(프레임 1 은 팔을 다 편 자세)
    const hy = f === 1 ? 7 : 13;
    g.rect(10, 11, hy + 2, 17, skin);
    g.rect(10, 11, hy, hy + 1, handColor);
    // 원판: 옆에서 보면 원. 무거운 것(안쪽)부터 한 칸씩 비켜 겹쳐 가장자리 색이 보인다
    if (act.equip === "barbell") {
      const list = act.plates.slice(0, MAX_PIXEL_PLATES);
      const colors = plateColors(list);
      list.forEach((p, i) => {
        const size = p.size === 0 ? 8 : p.size === 1 ? 6 : 4;
        disc(g, 11 - size / 2 + i, hy + 1 - size / 2, size, colors[i]);
      });
      g.rect(10 + list.length, 11 + list.length, hy, hy + 1, COLLAR); // 봉 끝
    } else if (act.equip === "dumbbell") {
      disc(g, 9, hy - 1, 4, IRON);
    }
  } else {
    // 푸시업: 어깨(7열)에서 발(21열)까지 곧은 몸, 프레임 1 은 가슴이 바닥 가까이
    const sy = f === 1 ? 25 : 21;
    for (let x = 7; x <= 21; x += 1) {
      const yc = Math.round(sy + ((x - 7) * (27 - sy)) / 14);
      g.rect(x, x, yc - 1, yc + 1, x <= 13 ? tank : x <= 16 ? shorts : skin);
    }
    g.rect(21, 23, 28, 29, shoe);
    // 팔(앞쪽)과 손
    g.rect(7, 8, sy + 1, 28, skin);
    g.rect(6, 9, 29, 30, handColor);
    // 목 · 머리(앞을 보며 바닥 쪽으로) — 치비 큰 머리
    g.rect(5, 6, sy - 1, sy, skin);
    face = drawSideHead(g, [4, sy - 2], [-1, 0], [0, 1], pal, { tier, resting: spec.resting, strain: f === 1 && !spec.resting, eye: spec.eyeColor ?? undefined, blush: !spec.eyeColor });
  }

  g.outline();
  return {
    runs: g.runs(),
    effects: [],
    regions: {
      face,
      body: { x: 7, y: 17, w: 8, h: 4 },
      emblem: { x: 9, y: 18, w: 3, h: 2 },
    },
  };
}
