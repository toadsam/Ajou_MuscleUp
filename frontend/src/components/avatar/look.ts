// 캐릭터 겉모습을 "정하는" 곳 — 그리기 전 단계.
// 큰 카드 그림(AvatarRenderer → chibiArt 24×32)과 작은 지도 그림(gymMap/engine 10×16)이 같은 결과(Look)를 받아 그린다.
// 예전에는 두 그림이 색 · 장비를 따로 정해서 지도만 다른 옷 색이었고, 벨트 · 보호대 · 근근이가 한쪽에만 있었다(2026-12-31).
// 새 규칙(색 · 장비 · 머리 위 물건)은 여기와 gearOf 에만 넣는다. 그리는 쪽은 받은 값대로만 그린다.
import { loadAppearanceBySeed } from "../../utils/avatarAppearanceState";
import type { EvolutionBranch } from "../../utils/evolutionProgress";
import { SHORTS, bodyStageOf, buddyPlateOf, gearOf, tierStepOf, type Gear } from "./chibiArt";
import { temperament } from "./mbti";
import { resolveSeedFeatures } from "./seed";

/** 진화 갈래는 원판 색 하나로 — 민소매와 가슴 마크에 쓴다 */
export const BRANCH_COLOR: Record<EvolutionBranch, string> = {
  TITAN: "#D9302A",
  BLAZE: "#F0BE2E",
  PHANTOM: "#2F6FD0",
};

export type Tone = { skin: string; tank: string; hair: string };
/** 피부 · 머리 색은 MBTI 를 따르고, 기본 민소매 색은 원판 팔레트에서 고른다 */
export function mbtiTone(mbti?: string | null): Tone {
  const v = (mbti ?? "").toUpperCase();
  if (temperament(v) === "NT") return { skin: "#f3c7a9", tank: "#2F6FD0", hair: "#1e293b" };
  if (temperament(v) === "NF") return { skin: "#f4c8b4", tank: "#F0BE2E", hair: "#3f3f46" };
  if (temperament(v) === "SJ") return { skin: "#edc2a5", tank: "#2E9C55", hair: "#292524" };
  if (temperament(v) === "SP") return { skin: "#f1c6aa", tank: "#D9302A", hair: "#1f2937" };
  return { skin: "#f1c4a5", tank: "#4A4E57", hair: "#1f2937" };
}

export type LookInput = {
  avatarSeed?: string | null;
  gender?: string | null;
  mbti?: string | null;
  /** 서버 BodyStage 0~5 */
  bodyStage?: number | null;
  evolutionStage?: number | null;
  growthParams?: { muscularityNormalized?: number | null } | null;
  tier?: string | null;
  /** 운동 직후 펌핑(몸 단계 +1) */
  pumped?: boolean | null;
  /** 장착한 민소매 색(#RRGGBB) */
  tank?: string | null;
  /** 진화 갈래(없으면 이 기기에 저장된 값) */
  branch?: EvolutionBranch | null;
};

export type Look = {
  skin: string;
  hair: string;
  tank: string;
  shorts: string;
  hairStyle: number;
  female: boolean;
  /** 몸 단계 0~5(펌핑 포함) */
  bodyStage: 0 | 1 | 2 | 3 | 4 | 5;
  /** 티어 0(BRONZE) ~ 7(CHALLENGER) */
  tierStep: number;
  /** 티어 장비(손목 붕대 · 벨트 · 무릎 보호대 · 머리띠 · 신발 색) */
  gear: Gear;
  /** 머리 위 근근이의 원판 색 · 장수 */
  buddy: { color: string; count: number };
};

const HEX = /^#[0-9A-Fa-f]{6}$/;

/** 몸 단계(0~5): 서버 값이 있으면 그대로, 없으면 근육량 · 진화 단계로 짐작. 펌핑이면 +1 */
export function bodyStageFor(c: LookInput): Look["bodyStage"] {
  const known = c.bodyStage !== null && c.bodyStage !== undefined && Number.isFinite(c.bodyStage);
  const base = known
    ? Math.max(0, Math.min(5, Math.round(c.bodyStage as number)))
    : bodyStageOf({ muscularity: c.growthParams?.muscularityNormalized ?? 0, level: Math.max(1, c.evolutionStage ?? 1) * 10 + 1, activityLevel: 0 });
  return Math.min(5, base + (c.pumped ? 1 : 0)) as Look["bodyStage"];
}

/**
 * 겉모습 한 벌.
 * 민소매 색: 장착 색 → 이 기기에 저장된 장착 색 → 진화 갈래 색 → MBTI 기본 색.
 * (다른 사람은 이 기기에 저장된 값이 없으므로 서버가 준 장착 색 → MBTI 색이 된다)
 */
export function resolveLook(c: LookInput): Look {
  const tone = mbtiTone(c.mbti);
  const saved = loadAppearanceBySeed(c.avatarSeed || "");
  const branch = c.branch ?? saved?.branch ?? null;
  const tank = (c.tank && HEX.test(c.tank) ? c.tank : null) ?? saved?.tank ?? (branch ? BRANCH_COLOR[branch] : tone.tank);
  const tierStep = tierStepOf(c.tier);
  return {
    skin: tone.skin,
    hair: tone.hair,
    tank,
    shorts: SHORTS,
    hairStyle: resolveSeedFeatures(c.avatarSeed || "seed").hairStyle,
    female: (c.gender ?? saved?.gender ?? "MALE") === "FEMALE",
    bodyStage: bodyStageFor(c),
    tierStep,
    gear: gearOf(tierStep, tank),
    buddy: buddyPlateOf(tierStep),
  };
}
