import { useEffect, useRef, useState } from "react";
import Geungeuni from "./Geungeuni";
import type { GeunAction } from "./geungeuniArt";
import "./geungeuniGuide.css";

// 홈에 서 있는 근근이(#108). 눌러야 말한다 — 창을 띄우지 않고 말풍선 하나만.
// 처음 온 기기에서 한 번만 스스로 인사하고(INTRO_KEY), 그 뒤로는 눌렀을 때만 말한다.

const INTRO_KEY = "geun_intro_seen_v1";
const OPEN_MS = 4000;

type Props = {
  /** 가만히 있을 때의 동작(상태) */
  action: GeunAction;
  /** 눌렀을 때 하는 말 — 누를 때마다 차례로 돌아가며 한다 */
  lines: string[];
  /** 처음 한 번 스스로 하는 인사 */
  intro: string;
  size?: number;
};

export default function GeungeuniGuide({ action, lines, intro, size = 56 }: Props) {
  const [open, setOpen] = useState(false);
  const [text, setText] = useState(lines[0] ?? "");
  const turn = useRef(0); // 다음에 할 말 차례
  const timer = useRef<number | null>(null);

  const say = (words: string) => {
    setText(words);
    setOpen(true);
    if (timer.current) window.clearTimeout(timer.current);
    timer.current = window.setTimeout(() => setOpen(false), OPEN_MS);
  };

  useEffect(() => {
    let seen = true;
    try {
      seen = localStorage.getItem(INTRO_KEY) === "1";
    } catch {
      // 저장을 못 하는 기기에서는 인사를 건너뛴다(매번 뜨면 귀찮다)
    }
    // "봤음"은 실제로 인사할 때 적는다(개발 모드는 이 효과를 두 번 돌려서, 미리 적으면 인사가 안 나온다)
    const id = seen
      ? null
      : window.setTimeout(() => {
          try {
            localStorage.setItem(INTRO_KEY, "1");
          } catch {
            // 못 적어도 이번 인사는 한다
          }
          say(intro);
        }, 900);
    return () => {
      if (id) window.clearTimeout(id);
      if (timer.current) window.clearTimeout(timer.current);
    };
    // 처음 한 번만
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  const toggle = () => {
    if (open) {
      setOpen(false);
      if (timer.current) window.clearTimeout(timer.current);
    } else if (lines.length > 0) {
      // 상황이 바뀌어 목록이 달라져도 차례만 이어 간다
      say(lines[turn.current % lines.length]);
      turn.current += 1;
    }
  };

  return (
    <div className="geun-guide">
      {open && (
        <p className="geun-guide-bubble dg-pop" role="status">
          {text}
        </p>
      )}
      <button type="button" className="geun-guide-btn" onClick={toggle} aria-label="근근이에게 말 걸기" aria-expanded={open}>
        {/* 말하는 동안에는 손을 흔든다(평소 상태가 가만히일 때만) */}
        <Geungeuni action={open && action === "idle" ? "wave" : action} size={size} label="근근이" />
      </button>
    </div>
  );
}
