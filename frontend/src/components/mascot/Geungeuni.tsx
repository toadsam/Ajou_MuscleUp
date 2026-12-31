import { useEffect, useMemo, useState } from "react";
import { GEUN_GRID, GEUN_SPEED, buildGeungeuni, geunBlend, geunFrame, prefersReducedMotion, type GeunAction, type GeunDir, type GeunPose, type GeunWeight } from "./geungeuniArt";

// 근근이(가로 아령 마스코트). 그림 · 동작 규칙은 geungeuniArt.ts.
// 지금은 /dev/avatars 에서만 쓴다(#108). 움직임 줄이기를 켠 기기에서는 첫 장면만 보여 준다.

const ROWS = GEUN_GRID + 4; // 위로 뛸 자리 3칸 + 바닥 그림자 1칸

/** 자세 하나를 그대로 그린다. 장면을 직접 넘기는 쪽(따라다니기 등)이 쓴다. */
export function GeungeuniSprite({ pose, size = 96, weight = "red", label = "근근이" }: { pose: GeunPose; size?: number; weight?: GeunWeight; label?: string }) {
  const runs = useMemo(() => buildGeungeuni(pose, weight), [pose, weight]);
  const dy = pose.dy ?? 0;
  const shadow = 14 + dy * 2; // 뜨면 그림자가 줄어든다
  return (
    <svg viewBox={`0 0 ${GEUN_GRID} ${ROWS}`} width={size} height={(size * ROWS) / GEUN_GRID} shapeRendering="crispEdges" role="img" aria-label={label}>
      <rect x={12 - shadow / 2} y={25} width={shadow} height={1} fill="rgba(0,0,0,0.35)" />
      {runs.map((r) => (
        <rect key={`${r.x}:${r.y}`} x={r.x} y={r.y + 3 + dy} width={r.w} height={1} fill={r.color} />
      ))}
    </svg>
  );
}

type Props = {
  action?: GeunAction;
  size?: number;
  weight?: GeunWeight;
  /** walk 일 때 가는 쪽. 없으면 양쪽을 번갈아 걷는다 */
  dir?: GeunDir;
  animate?: boolean;
  label?: string;
};

export default function Geungeuni({ action = "idle", size = 96, weight = "red", dir, animate = true, label }: Props) {
  const still = useMemo(() => !animate || prefersReducedMotion(), [animate]);
  const [st, setSt] = useState({ action, f: 0, blend: 0 });
  // 동작이 바뀌면 처음 장면부터, 사이에 눌렸다 펴지는 두 장면을 끼운다
  if (st.action !== action) setSt({ action, f: 0, blend: still ? 0 : 2 });

  useEffect(() => {
    if (still) return;
    const id = window.setTimeout(
      () => setSt((s) => (s.blend > 0 ? { ...s, blend: s.blend - 1 } : { ...s, f: s.f + 1 })),
      st.blend > 0 ? 70 : GEUN_SPEED[st.action],
    );
    return () => window.clearTimeout(id);
  }, [st, still]);

  const pose = useMemo(() => (st.blend > 0 ? geunBlend(st.blend) : geunFrame(st.action, st.f, dir)), [st, dir]);
  return <GeungeuniSprite pose={pose} size={size} weight={weight} label={label} />;
}
