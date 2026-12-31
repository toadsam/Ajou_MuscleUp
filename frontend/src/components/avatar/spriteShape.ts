// 작은 그림(홈 지도 · 라운지 광장 · 던전 지도의 10×16 사람)에 넘길 색과 모양.
// 겉모습은 look.ts 의 resolveLook 이 한 번만 정하고(큰 카드 그림과 같은 값), 여기서는 작은 그림이 받는 꼴로 옮기기만 한다.
import type { SpriteShape } from "../gymMap/engine";
import { resolveLook, type Look, type LookInput, type Tone } from "./look";

export { bodyStageFor } from "./look";
export type { LookInput } from "./look";

const shapeOfLook = (l: Look): SpriteShape => ({
  hair: l.hairStyle,
  female: l.female,
  stage: l.bodyStage,
  band: l.gear.band,
  buddy: l.buddy,
  gear: l.gear,
  shorts: l.shorts,
});

/** 작은 그림 한 명: 색(tone)과 모양(shape) */
export function spriteOf(c: LookInput): { tone: Tone; shape: SpriteShape } {
  const l = resolveLook(c);
  return { tone: { skin: l.skin, hair: l.hair, tank: l.tank }, shape: shapeOfLook(l) };
}

/** 모양만 필요할 때. tank 는 실제로 칠할 민소매 색(이미 정한 값이 있으면 그대로 쓴다) */
export function spriteShapeOf(c: LookInput, tank?: string | null): SpriteShape {
  return shapeOfLook(resolveLook(tank ? { ...c, tank } : c));
}
