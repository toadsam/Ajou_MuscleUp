/**
 * 라운지 동시접속 램프 — 입장과 움직임을 따로 세는 판.
 *
 * 왜 있나: lounge-ramp.mjs 는 접속한 순간부터 받은 바이트를 모아 측정 시간으로 나눈다.
 * 그래서 N명이 한꺼번에 들어올 때 쏟아지는 전체 목록(lounge:players)이 "초당 송신"에
 * 섞인다. 2026-10-11 에 움직임을 lounge:moves 로 떼어 낸 뒤에는 그 둘을 나눠 봐야
 * 무엇이 줄었고 무엇이 남았는지 보인다(docs/BENCHMARKS.md 2절 재측정).
 *
 * lounge-ramp.mjs 와 다른 점은 세는 방법뿐이다. 가짜 접속자의 행동은 같다
 * (전원이 0.2초마다 player:move, 0.5초마다 ping:check).
 *   1) 맨 먼저 접속한 한 명이 전원이 든 목록을 받을 때까지 기다린다(최대 120초)
 *   2) 그때까지 받은 목록 수 · 한 사람분 소식(lounge:joined) 수 · 바이트를 [입장 몰림]으로 적는다
 *   3) 그 뒤 --seconds 동안의 ping 왕복 · lounge:moves 를 [움직임]으로 적는다
 *
 * "서버가 보낸 양"은 한 명이 받은 양 × 접속 수다. 그 한 명은 맨 먼저 접속해서
 * 가장 많이 받으므로 입장 쪽 값은 실제보다 크게 잡힌다(대략 2배까지).
 *
 * 쓰는 법 (서버는 개발 모드로 띄워 둔다 — 입장권 없는 손님을 받아야 한다)
 *   cd realtime
 *   node bench/lounge-ramp-split.mjs --steps 25,50,100,150,200 --seconds 16 --repeats 3 --pid <서버 PID>
 *
 * 주의: 한 대 · 루프백 조건을 결과에 함께 적는다. 300명 단계는 입장에만 2분쯤 걸린다.
 */

import { io } from "socket.io-client";
import { execFile } from "node:child_process";
import { writeFileSync, mkdirSync } from "node:fs";
import { promisify } from "node:util";

const execFileAsync = promisify(execFile);

// ── 인자 ────────────────────────────────────────────────────────────────────
const arg = (name, fallback) => {
  const i = process.argv.indexOf("--" + name);
  return i >= 0 && process.argv[i + 1] ? process.argv[i + 1] : fallback;
};
const URL = arg("url", process.env.REALTIME_URL ?? "http://localhost:4001");
const STEPS = arg("steps", "25,50,100,150,200,300").split(",").map(Number);
const SECONDS = Number(arg("seconds", "16"));
const REPEATS = Number(arg("repeats", "3"));
const SERVER_PID = arg("pid", "");
const OUT = arg("out", "bench/results/lounge-split.csv");
// --move-ms 를 주면 각자 그 간격으로, 서로 다른 박자로 움직인다(실제 화면은 100ms 에 한 번 보낸다 — frontend plaza.ts emitMove).
// 안 주면 예전처럼 전원이 0.2초마다 한꺼번에 움직인다(2026-12-12 표와 같은 조건).
const MOVE_MS = Number(arg("move-ms", "0"));

// ── 실제 화면이 보내는 것과 같은 모양의 join 페이로드 ───────────────────────
// growthParams 19개를 반드시 채운다. 페이로드가 커지는 주된 이유가 이것이고,
// 비워 두고 재면 실제보다 좋게 나온다. (types.ts 의 GrowthParams 와 같은 필드)
const TIERS = ["BRONZE", "SILVER", "GOLD"];

const growthParams = () => ({
  bmiNormalized: 0.51,
  muscularityNormalized: 0.62,
  fatNormalized: 0.33,
  armGrowth: 0.44,
  legGrowth: 0.48,
  torsoGrowth: 0.41,
  armScale: 1.06,
  legScale: 1.04,
  torsoScaleX: 1.02,
  chestGrowth: 0.47,
  backGrowth: 0.45,
  shoulderGrowth: 0.49,
  quadGrowth: 0.52,
  hamstringGrowth: 0.43,
  gluteGrowth: 0.46,
  strokeWidth: 2.4,
  muscleDetailOpacity: 0.72,
  fatShadowOpacity: 0.18,
  contrastBoost: 1.12
});

const joinPayload = (i) => ({
  userId: "bench-" + i,
  nickname: "bench" + i,
  level: 20 + (i % 60),
  tier: TIERS[i % TIERS.length],
  evolutionStage: i % 9,
  gender: i % 2 === 0 ? "MALE" : "FEMALE",
  avatarSeed: "seed-" + i,
  stylePreset: "default",
  mbti: "ENFP",
  isResting: false,
  growthParams: growthParams(),
  recentAttendanceCount: i % 30,
  activeEventTitle: "벤치마크",
  activeEventProgress: "3/7"
});

// rooms.ts 의 MAP_WIDTH / MAP_HEIGHT 와 같은 값
const MAP = { width: 448, height: 640 };

const percentile = (sorted, p) =>
  sorted.length ? sorted[Math.min(sorted.length - 1, Math.floor(sorted.length * p))] : NaN;

const median = (xs) => {
  const s = [...xs].sort((a, b) => a - b);
  if (!s.length) return NaN;
  const m = s.length >> 1;
  return s.length % 2 ? s[m] : (s[m - 1] + s[m]) / 2;
};

// ── 서버 프로세스 CPU/RSS (선택) ────────────────────────────────────────────
async function sampleProcess(pid) {
  if (!pid) return null;
  try {
    if (process.platform === "win32") {
      const { stdout } = await execFileAsync("powershell", [
        "-NoProfile",
        "-Command",
        "$p = Get-Process -Id " + pid + " -ErrorAction Stop; $p.CPU; $p.WorkingSet64"
      ]);
      const [cpuSec, rss] = stdout.trim().split(/\s+/).map(Number);
      return { cpuSec, rss };
    }
    const { stdout } = await execFileAsync("ps", ["-o", "time=,rss=", "-p", String(pid)]);
    const parts = stdout.trim().split(/\s+/);
    const hms = parts[0].split(":").map(Number);
    const cpuSec =
      hms.length === 3 ? hms[0] * 3600 + hms[1] * 60 + hms[2] : hms[0] * 60 + hms[1];
    return { cpuSec, rss: Number(parts[1]) * 1024 };
  } catch {
    return null; // 못 읽으면 비워 둔다
  }
}


// ── 한 단계 (2026-12-12 공부용 변형: 입장 몰림과 평소 움직임을 따로 센다) ──
// 원본은 접속 순간부터 센 바이트를 16초로 나눠서, 입장할 때 쏟아지는 전체 목록이 "초당 송신"에 섞인다.
async function runStep(count) {
  const sockets = []; const rtts = [];
  let measuring = false, lastListSize = 0;
  const join = { lists: 0, bytes: 0, deltas: 0 };
  const win = { moves: 0, moveBytes: 0, moveEntries: 0, lists: 0, listBytes: 0 };
  // 탐침: 1번 접속자가 보낸 이동이 0번 접속자에게 도착하기까지 걸린 시간.
  // 서버는 한 묶음에 그 사람의 마지막 위치만 싣는다. 그래서 "그 묶음을 기다리던 이동 중 가장 먼저 보낸 것"부터 잰다
  // (마지막 것부터 재면 방금 보낸 것만 세게 되어 실제보다 좋게 나온다).
  const probePending = []; const probeDelays = []; let probeSeen = 0;
  const tJoin0 = Date.now();
  await new Promise((resolve, reject) => {
    let ready = 0, failed = 0;
    for (let i = 0; i < count; i++) {
      const s = io(URL, { transports: ["websocket"], reconnection: false });
      sockets.push(s);
      s.on("connect", () => { s.emit("lounge:join", joinPayload(i)); ready += 1; if (ready === count) resolve(); });
      s.on("connect_error", (e) => { failed += 1; if (failed === 1) reject(new Error("접속 실패: " + e.message)); });
      if (i === 0) {
        s.on("lounge:players", (payload) => {
          const size = Buffer.byteLength(JSON.stringify(payload));
          lastListSize = payload && payload.players ? payload.players.length : 0;
          if (measuring) { win.lists += 1; win.listBytes += size; } else { join.lists += 1; join.bytes += size; }
        });
        // 2027-01-01(#86)부터 남의 입장은 한 사람분(lounge:joined)으로 온다. 명단 크기는 여기서 하나씩 는다
        s.on("lounge:joined", (payload) => {
          const size = Buffer.byteLength(JSON.stringify(payload));
          lastListSize += 1;
          if (measuring) { win.lists += 1; win.listBytes += size; } else { join.deltas += 1; join.bytes += size; }
        });
        s.on("lounge:moves", (payload) => {
          if (!measuring) return;
          win.moves += 1; win.moveBytes += Buffer.byteLength(JSON.stringify(payload));
          win.moveEntries += payload && payload.moves ? payload.moves.length : 0;
          const probeId = sockets[1] && sockets[1].id;
          for (const m of (payload && payload.moves) || []) {
            if (m.socketId !== probeId) continue;
            probeSeen += 1;
            const k = probePending.findIndex((q) => q.key === m.x + "," + m.y);
            if (k >= 0) { probeDelays.push(Date.now() - probePending[0].t); probePending.splice(0, k + 1); }
          }
        });
      }
      s.on("ping:result", (res) => { if (measuring && res && Number.isFinite(res.clientTs)) rtts.push(Date.now() - res.clientTs); });
    }
  });
  // 전원이 명단에 들어올 때까지 기다린다(최대 120초)
  const deadline = Date.now() + 120000;
  while (lastListSize < count && Date.now() < deadline) await new Promise((r) => setTimeout(r, 100));
  const joinSec = (Date.now() - tJoin0) / 1000;
  const settled = lastListSize >= count;
  await new Promise((r) => setTimeout(r, 1000));

  const before = await sampleProcess(SERVER_PID);
  const t0 = Date.now(); measuring = true;
  const randomSpot = () => ({ x: Math.floor(Math.random() * (MAP.width - 80)) + 40, y: Math.floor(Math.random() * (MAP.height - 80)) + 40 });
  const sendMove = (s, i) => {
    const spot = MOVE_MS ? randomSpot() : { x: Math.random() * (MAP.width - 80) + 40, y: Math.random() * (MAP.height - 80) + 40 };
    if (i === 1 && MOVE_MS) probePending.push({ key: spot.x + "," + spot.y, t: Date.now() });
    s.emit("player:move", spot);
  };
  const moveTimers = [];
  if (MOVE_MS) {
    sockets.forEach((s, i) => moveTimers.push(setTimeout(() => { sendMove(s, i); moveTimers.push(setInterval(() => sendMove(s, i), MOVE_MS)); }, Math.random() * MOVE_MS)));
  } else {
    moveTimers.push(setInterval(() => sockets.forEach(sendMove), 200));
  }
  const pingTimer = setInterval(() => { for (const s of sockets) s.emit("ping:check", { clientTs: Date.now() }); }, 500);
  await new Promise((r) => setTimeout(r, SECONDS * 1000));
  for (const tm of moveTimers) { clearInterval(tm); clearTimeout(tm); } clearInterval(pingTimer);
  await new Promise((r) => setTimeout(r, 300));
  measuring = false;
  const elapsed = (Date.now() - t0) / 1000;
  const after = await sampleProcess(SERVER_PID);
  for (const s of sockets) s.close();
  await new Promise((r) => setTimeout(r, 1500));
  const sorted = [...rtts].sort((a, b) => a - b);
  return {
    count, settled: settled ? 1 : 0, joinSec,
    joinLists: join.lists, joinDeltas: join.deltas, joinMBperClient: join.bytes / 1048576, joinMBserver: (join.bytes * count) / 1048576,
    p50: percentile(sorted, 0.5), p95: percentile(sorted, 0.95), samples: sorted.length,
    movesPerSec: win.moves / elapsed, entriesPerMove: win.moves ? win.moveEntries / win.moves : NaN,
    bytesPerEntry: win.moveEntries ? win.moveBytes / win.moveEntries : NaN,
    moveKBsClient: win.moveBytes / elapsed / 1024, moveMBsServer: (win.moveBytes / elapsed) * count / 1048576,
    listsInWindow: win.lists,
    entriesPerSec: win.moveEntries / elapsed,
    probeUpdatesPerSec: MOVE_MS ? probeSeen / elapsed : NaN,
    probeDelayP50: percentile([...probeDelays].sort((a, b) => a - b), 0.5),
    probeDelayP95: percentile([...probeDelays].sort((a, b) => a - b), 0.95),
    cpuPct: before && after ? ((after.cpuSec - before.cpuSec) / elapsed) * 100 : null,
    rssMB: after ? after.rss / 1048576 : null,
  };
}

console.log("대상 " + URL + " · 단계 " + STEPS.join(",") + " · " + SECONDS + "초 × " + REPEATS + "회 · 입장과 움직임을 따로 셈");
console.log("");
const rows = [];
const f1 = (v) => (v == null || Number.isNaN(v) ? "-" : v.toFixed(1));
for (const count of STEPS) {
  const reps = [];
  for (let r = 0; r < REPEATS; r += 1) {
    process.stdout.write("  " + String(count).padStart(3) + "명 " + (r + 1) + "/" + REPEATS + " … ");
    const res = await runStep(count); reps.push(res);
    console.log("입장 " + f1(res.joinSec) + "초(" + (res.settled ? "전원 입장" : "시간 초과") + ", 목록 " + res.joinLists + "번 " + f1(res.joinMBperClient) + "MB) · 움직임 p50 " + res.p50 + "ms p95 " + res.p95 + "ms (" + res.samples + " 표본)");
    await new Promise((d) => setTimeout(d, 2000));
  }
  const pick = (k) => median(reps.map((x) => x[k]).filter((v) => v != null && !Number.isNaN(v)));
  const row = {}; for (const k of Object.keys(reps[0])) row[k] = pick(k); rows.push(row);
}
console.log("");
console.log("// [움직임 구간]  명    p50     p95  moves/s  한번에 몇명  1명당B   1인수신     서버송신  그동안 전체목록    CPU     RSS");
for (const r of rows) console.log("  " + String(r.count).padStart(14) + (f1(r.p50) + "ms").padStart(9) + (f1(r.p95) + "ms").padStart(8) + f1(r.movesPerSec).padStart(9) + f1(r.entriesPerMove).padStart(13) + f1(r.bytesPerEntry).padStart(8) + (f1(r.moveKBsClient) + "KB/s").padStart(11) + (f1(r.moveMBsServer) + "MB/s").padStart(11) + (String(r.listsInWindow) + "번").padStart(12) + (f1(r.cpuPct) + "%").padStart(10) + (f1(r.rssMB) + "MB").padStart(9));
if (MOVE_MS) {
  console.log("");
  console.log("// [간격 실험 · 각자 " + MOVE_MS + "ms 마다 이동]  명  묶음/s  한사람 갱신/s  도착지연 p50  도착지연 p95   1인수신     서버송신   ping p95    CPU");
  for (const r of rows) console.log("  " + String(r.count).padStart(31) + f1(r.movesPerSec).padStart(8) + f1(r.probeUpdatesPerSec).padStart(14) + (f1(r.probeDelayP50) + "ms").padStart(13) + (f1(r.probeDelayP95) + "ms").padStart(13) + (f1(r.moveKBsClient) + "KB/s").padStart(11) + (f1(r.moveMBsServer) + "MB/s").padStart(11) + (f1(r.p95) + "ms").padStart(9) + (f1(r.cpuPct) + "%").padStart(8));
}
console.log("");
console.log("// [입장 몰림]    명  걸린시간  전원입장  한명이 받은 목록  한사람분 소식  한명이 받은 양  서버가 보낸 양(×명)");
for (const r of rows) console.log("  " + String(r.count).padStart(14) + (f1(r.joinSec) + "초").padStart(9) + (r.settled >= 1 ? "예" : "아니오").padStart(8) + (String(Math.round(r.joinLists)) + "번").padStart(15) + (String(Math.round(r.joinDeltas)) + "번").padStart(13) + (f1(r.joinMBperClient) + "MB").padStart(15) + (f1(r.joinMBserver) + "MB").padStart(16));
const keys = Object.keys(rows[0]);
writeFileSync(OUT, [keys.join(","), ...rows.map((r) => keys.map((k) => (typeof r[k] === "number" ? Number(r[k].toFixed(3)) : r[k])).join(","))].join("\n") + "\n");
console.log("");
console.log("저장: " + OUT);
