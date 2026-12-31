// 근근이(가로로 놓인 아령 마스코트) 그림과 동작. 24×24 칸에 그린다.
// 가운데 흰 손잡이가 얼굴이고, 양옆 추는 귀처럼 움직인다(기쁘면 올라가고 시무룩하면 처진다).
// 자세(GeunPose)는 숫자 몇 개로 정하고, 동작은 "몇 번째 장면이면 어떤 자세인가"를 돌려주는 함수다.
// 바꾸면 /dev/avatars 의 "근근이" 줄에서 확인한다.

export type GeunAction = "idle" | "walk" | "wave" | "proud" | "strain" | "sad" | "sulk";
export type GeunWeight = "red" | "blue" | "yellow" | "green";
export type GeunDir = -1 | 0 | 1;
type Face = "normal" | "proud" | "strain" | "sad" | "sulk";
type Point = [number, number];

export type GeunPose = {
  face: Face;
  /** 보는 쪽: -1 왼쪽, 0 정면, 1 오른쪽. 가까운 쪽 추가 커지고 얼굴이 그쪽으로 쏠린다 */
  dir?: GeunDir;
  /** 몸이 눌린 칸 수(숨쉬기 · 착지) */
  by?: number;
  /** 몸 전체가 뜬 칸 수(음수 = 위로) */
  dy?: number;
  /** 왼쪽 · 오른쪽 추의 위아래 이동 */
  wl?: number;
  wr?: number;
  /** 왼발 · 오른발의 위아래 · 앞뒤 이동 */
  fl?: number;
  fr?: number;
  fxl?: number;
  fxr?: number;
  hl?: Point | null;
  hr?: Point | null;
  blink?: boolean;
  puff?: boolean;
  /** 머리 위로 든 작은 바벨의 높이 */
  bar?: number | null;
  tear?: number | null;
  sweat?: boolean;
};

export const GEUN_GRID = 24;

/** 기기에서 움직임 줄이기를 켰는가 */
export function prefersReducedMotion() {
  if (typeof window === "undefined") return false;
  return window.matchMedia?.("(prefers-reduced-motion: reduce)").matches ?? false;
}

// 추 색은 원판 색과 같다(빨강 25 · 파랑 20 · 노랑 15 · 초록 10). [바탕, 홈, 광택]
const WEIGHT: Record<GeunWeight, [string, string, string]> = {
  red: ["#D9302A", "#AE241F", "#F0766C"],
  blue: ["#2F6FD0", "#2256A6", "#7FAEF0"],
  yellow: ["#F0BE2E", "#C59714", "#F9DE7A"],
  green: ["#2E9C55", "#227842", "#7FD0A0"],
};

const INK: Record<string, string> = {
  k: "#1B1C1F",
  // 테두리 · 발: 앱의 어두운 바탕(#1c1d20 안팎)에서도 보이게 눈 · 입(k)보다 밝은 철색
  o: "#4A4E57",
  w: "#FFFFFF",
  p: "#FF9D9D",
  c: "#4FB4F0",
  m: "#8A8F98",
  b: "#2F6FD0",
  n: "#F4F5F7",
  s: "#D5D8DE",
};

export type GeunRun = { x: number; y: number; w: number; color: string };

function paint(q: GeunPose): string[][] {
  const N = GEUN_GRID;
  const g: string[][] = Array.from({ length: N }, () => Array<string>(N).fill("."));
  const by = q.by ?? 0;
  const dir = q.dir ?? 0;
  const fx = dir * 2;
  const set = (x: number, y: number, c: string) => {
    if (x >= 0 && x < N && y >= 0 && y < N) g[y][x] = c;
  };
  // 얼굴은 몸이 눌린 만큼 내려가고, 보는 쪽으로 쏠린다
  const face = (pts: Point[], c: string) => pts.forEach(([x, y]) => set(x + fx, y + by, c));
  const rect = (x0: number, y0: number, x1: number, y1: number, c: string) => {
    for (let y = y0; y <= y1; y++) for (let x = x0; x <= x1; x++) set(x, y, c);
  };
  const round = (x0: number, y0: number, x1: number, y1: number, r: number, fill: string) => {
    const inside = (x: number, y: number) => {
      if (x < x0 || x > x1 || y < y0 || y > y1) return false;
      const qx = Math.max(x0 + r - x, x - (x1 - r), 0);
      const qy = Math.max(y0 + r - y, y - (y1 - r), 0);
      return qx * qx + qy * qy <= r * r + 1;
    };
    for (let y = y0; y <= y1; y++)
      for (let x = x0; x <= x1; x++)
        if (inside(x, y)) set(x, y, inside(x - 1, y) && inside(x + 1, y) && inside(x, y - 1) && inside(x, y + 1) ? fill : "o");
  };
  const hand = (h?: Point | null) => {
    if (!h) return;
    const [x, y] = h;
    rect(x - 1, y - 1, x + 2, y + 2, "o");
    rect(x, y, x + 1, y + 1, "w");
    set(x - 1, y - 1, ".");
    set(x + 2, y - 1, ".");
    set(x - 1, y + 2, ".");
    set(x + 2, y + 2, ".");
  };
  const weight = ([x0, x1]: Point, o: number) => {
    round(x0, 4 + o, x1, 21 + o, 2, "r");
    rect(x0 + 2, 7 + o, x0 + 2, 18 + o, "l");
    rect(x1 - 2, 6 + o, x1 - 2, 19 + o, "R");
  };

  const wl = q.wl ?? 0;
  const wr = q.wr ?? 0;
  const fl = q.fl ?? 0;
  const fr = q.fr ?? 0;
  const lx = dir + (q.fxl ?? 0);
  const rx = dir + (q.fxr ?? 0);
  // 몸을 돌리면 가까운 쪽 추가 크게 앞으로, 먼 쪽 추는 작게 뒤로 간다
  const left: Point = dir > 0 ? [0, 8] : dir < 0 ? [1, 5] : [1, 7];
  const right: Point = dir < 0 ? [15, 23] : dir > 0 ? [18, 22] : [16, 22];

  rect(8 + lx, 20 + fl, 10 + lx, 21 + fl, "o");
  rect(13 + rx, 20 + fr, 15 + rx, 21 + fr, "o");
  if (dir <= 0) weight(left, wl);
  if (dir >= 0) weight(right, wr);
  round(6, 7 + by, 17, 19, 3, "n");
  rect(8, 18, 15, 18, "s");

  const cheeks: Point[] =
    dir > 0
      ? [[7, 13], [8, 13]]
      : dir < 0
        ? [[15, 13], [16, 13]]
        : [[7, 13], [8, 13], [15, 13], [16, 13]];

  if (q.face === "normal") {
    // 먼 쪽 눈은 한 칸 가늘게
    const cols = dir > 0 ? [9, 10, 13] : dir < 0 ? [10, 13, 14] : [9, 10, 13, 14];
    const eyes: Point[] = [];
    cols.forEach((x) => (q.blink ? eyes.push([x, 11]) : eyes.push([x, 10], [x, 11], [x, 12])));
    face(eyes, "k");
    if (!q.blink) face([[cols[0], 10], [13, 10]], "w");
    face(cheeks, "p");
    face([[10, 14], [13, 14], [11, 15], [12, 15]], "k");
  }
  if (q.face === "proud") {
    face([[8, 11], [9, 10], [10, 11], [13, 11], [14, 10], [15, 11]], "k");
    face(cheeks, "p");
    face([[10, 13], [11, 13], [12, 13], [13, 13], [10, 14], [13, 14], [11, 15], [12, 15]], "k");
    face([[11, 14], [12, 14]], "p");
  }
  if (q.face === "strain") {
    face([[8, 10], [9, 11], [8, 12], [15, 10], [14, 11], [15, 12]], "k");
    face(cheeks, "p");
    face([[10, 13], [11, 13], [12, 13], [13, 13], [10, 14], [13, 14], [10, 15], [11, 15], [12, 15], [13, 15]], "k");
    face([[11, 14], [12, 14]], "w");
  }
  if (q.face === "sad") {
    face([[9, 11], [10, 11], [9, 12], [10, 12], [13, 11], [14, 11], [13, 12], [14, 12]], "k");
    face([[8, 9], [9, 9], [10, 8], [13, 8], [14, 9], [15, 9]], "k");
    face([[11, 14], [12, 14], [10, 15], [13, 15]], "k");
  }
  if (q.face === "sulk") {
    face([[8, 11], [9, 11], [10, 11], [9, 12], [10, 12], [13, 11], [14, 11], [15, 11], [14, 12], [15, 12]], "k");
    face([[8, 9], [9, 9], [10, 10], [13, 10], [14, 9], [15, 9]], "k");
    face([[12, 15], [13, 15]], "k");
    face(cheeks, "p");
    if (q.puff) face([[7, 14], [8, 14], [15, 14], [16, 14], [6, 13], [17, 13]], "p");
  }

  if (dir > 0) weight(left, wl);
  if (dir < 0) weight(right, wr);

  if (q.bar != null) {
    const b = q.bar;
    rect(3, b, 20, b, "m");
    rect(1, b - 1, 2, b + 1, "b");
    rect(21, b - 1, 22, b + 1, "b");
    hand([6, b]);
    hand([16, b]);
  }
  if (q.tear != null) {
    set(9, q.tear, "c");
    set(9, q.tear + 1, "c");
  }
  if (q.sweat) {
    set(23, 8, "c");
    set(23, 9, "c");
    set(0, 10, "c");
  }
  hand(q.hl);
  hand(q.hr);
  return g;
}

/** 자세 하나를 가로 줄 묶음으로 바꾼다(같은 색이 이어지면 한 줄). */
export function buildGeungeuni(pose: GeunPose, weight: GeunWeight = "red"): GeunRun[] {
  const [base, groove, shine] = WEIGHT[weight];
  const color = (ch: string) => (ch === "r" ? base : ch === "R" ? groove : ch === "l" ? shine : INK[ch]);
  const runs: GeunRun[] = [];
  paint(pose).forEach((row, y) => {
    let x = 0;
    while (x < row.length) {
      const ch = row[x];
      let w = 1;
      while (x + w < row.length && row[x + w] === ch) w++;
      if (ch !== ".") runs.push({ x, y, w, color: color(ch) });
      x += w;
    }
  });
  return runs;
}

/** 한 장면을 보여 주는 시간(ms). 낑낑은 덜덜 떨리게 빠르고, 시무룩은 축 늘어지게 느리다. */
export const GEUN_SPEED: Record<GeunAction, number> = {
  idle: 170,
  walk: 95,
  wave: 115,
  proud: 75,
  strain: 65,
  sad: 230,
  sulk: 160,
};

const pick = <T,>(list: T[], i: number): T => list[i % list.length];

/** f 번째 장면의 자세. walk 는 dir(가는 쪽)을 받는다 — 없으면 오른쪽 · 왼쪽을 번갈아 걷는다. */
export function geunFrame(action: GeunAction, f: number, dir?: GeunDir): GeunPose {
  if (action === "walk") {
    const d: GeunDir = dir ?? (Math.floor(f / 16) % 2 ? -1 : 1);
    return {
      face: "normal",
      dir: d,
      dy: pick([-1, 0, -1, 0], f),
      fl: pick([-1, 0, 0, 0], f),
      fr: pick([0, 0, -1, 0], f),
      fxl: pick([d, 0, -d, 0], f),
      fxr: pick([-d, 0, d, 0], f),
      // 추는 몸보다 한 박자 늦게, 양쪽이 엇갈려 덜렁거린다
      wl: pick([-1, 0, 1, 0], f),
      wr: pick([1, 0, -1, 0], f),
      hl: [3, 16 + pick([-1, 0, 1, 0], f)],
      hr: [19, 16 + pick([1, 0, -1, 0], f)],
    };
  }
  if (action === "wave") {
    const i = f % 4;
    return { face: "normal", by: f % 8 > 3 ? 1 : 0, hl: [3, 16], hr: pick<Point>([[19, 6], [20, 5], [19, 6], [18, 5]], i), wr: i % 2 ? -1 : 0 };
  }
  if (action === "proud") {
    const i = f % 10;
    const dy = [0, 0, -1, -3, -4, -4, -3, -1, 0, 0][i];
    const air = dy < 0;
    const squash = i === 1 || i === 8 ? 1 : 0; // 뛰기 전 웅크림 · 착지
    return { face: "proud", dy, by: squash, wl: air ? -2 : squash, wr: air ? -2 : squash, hl: air ? [3, 4] : [3, 10], hr: air ? [19, 4] : [19, 10] };
  }
  if (action === "strain") {
    const i = f % 8;
    const d = [0, 1, 0, 1, 0, 0, 1, 1][i];
    return { face: "strain", bar: 2 + d, by: d, sweat: i % 4 < 2, wl: d, wr: i % 2 };
  }
  if (action === "sad") {
    const i = f % 10;
    return { face: "sad", wl: 2, wr: 2, by: i > 6 ? 2 : 1, tear: i < 6 ? 13 + i : null, hl: [3, 19], hr: [19, 19] };
  }
  if (action === "sulk") {
    const i = f % 8;
    return { face: "sulk", puff: i < 4, fl: i === 6 ? -1 : 0, wl: i === 6 ? -1 : 0, hl: [5, 16], hr: [17, 16] };
  }
  const by = f % 8 > 3 ? 1 : 0;
  return { face: "normal", by, blink: f % 20 === 17, hl: [3, 16 + by], hr: [19, 16 + by] };
}

/** 걷기 시작: 가는 쪽을 보며 웅크렸다가(0) 튀어나간다(1). */
export function geunStart(i: number, dir: GeunDir): GeunPose {
  return i === 0
    ? { face: "normal", dir, by: 1, wl: 1, wr: 1, hl: [3, 17], hr: [19, 17] }
    : { face: "normal", dir, dy: -1, wl: -1, wr: -1, hl: [3, 15], hr: [19, 15] };
}

/** 멈춤: 추가 가던 쪽으로 쏠렸다가(0) 정면으로 돌아서며 눈을 깜빡인다(1). */
export function geunStop(i: number, dir: GeunDir): GeunPose {
  return i === 0
    ? { face: "normal", dir, by: 1, wl: dir > 0 ? 2 : 1, wr: dir < 0 ? 2 : 1, hl: [3, 17], hr: [19, 17] }
    : { face: "normal", wl: -1, wr: -1, blink: true, hl: [3, 16], hr: [19, 16] };
}

/** 동작을 바꿀 때 사이에 끼우는 장면: 몸이 한 번 눌렸다 펴진다(left = 남은 장면 수). */
export function geunBlend(left: number): GeunPose {
  return { face: "normal", by: left, blink: true, wl: 1, wr: 1, hl: [3, 17], hr: [19, 17] };
}
