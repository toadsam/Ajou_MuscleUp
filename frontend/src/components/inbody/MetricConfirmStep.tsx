// 인바디 상담 2단계 — 읽은(또는 직접 넣을) 숫자를 상담 전에 확인 · 고치는 칸.
// 파일을 올렸으면 AI 가 읽은 값이 채워져 있고, 직접 입력이면 빈 칸에서 시작한다.
// 핵심 4칸이 다 차야 상담을 시작할 수 있다.

import { INBODY_CORE_KEYS, INBODY_OTHER_KEYS as OTHER_KEYS } from "../../lib/inbodyMetrics";
import type { ReadConfidence } from "../../lib/inbodyMetrics";

const LABELS: Record<string, string> = {
  height_cm: "키 (cm)",
  weight_kg: "체중 (kg)",
  skeletal_muscle_kg: "골격근량 (kg)",
  body_fat_kg: "체지방량 (kg)",
  body_fat_percent: "체지방률 (%)",
  bmi: "BMI",
  bmr_kcal: "기초대사량 (kcal)",
  visceral_fat_level: "내장지방 레벨",
  inbody_score: "인바디 점수",
};

const PLACEHOLDERS: Record<string, string> = {
  weight_kg: "예: 72.4",
  skeletal_muscle_kg: "예: 33.1",
  body_fat_percent: "예: 18.2",
  visceral_fat_level: "예: 6",
};

const field =
  "mt-2 block w-full rounded-md border-2 bg-white px-3 py-2 font-num text-lg font-bold text-board-ink placeholder:font-sans placeholder:text-sm placeholder:font-normal placeholder:text-steel-500 transition-colors hover:border-board-ink focus:border-board-ink focus:outline-none";

type Props = {
  metrics: Record<string, string>;
  onChange: (key: string, value: string) => void;
  /** 파일에서 읽었을 때만. 직접 입력이면 null */
  confidence: Record<string, ReadConfidence> | null;
  warnings: string[];
  busy: boolean;
  onStart: () => void;
  onBack: () => void;
};

export default function MetricConfirmStep({ metrics, onChange, confidence, warnings, busy, onStart, onBack }: Props) {
  const fromFile = confidence !== null;
  const missingCore = INBODY_CORE_KEYS.filter((key) => !(metrics[key] ?? "").trim());
  const ready = missingCore.length === 0;
  const lowCount = fromFile
    ? [...INBODY_CORE_KEYS, ...OTHER_KEYS].filter((key) => confidence[key] === "low" && (metrics[key] ?? "").trim()).length
    : 0;

  const renderField = (key: string, core: boolean) => {
    const value = metrics[key] ?? "";
    const empty = !value.trim();
    const level = fromFile ? confidence[key] : undefined;
    const unsure = !empty && level === "low";
    const unread = fromFile && empty;
    // 빨간 테두리는 "읽으려 했는데 못 읽은 필수 칸"에만. 직접 입력의 빈 칸까지 빨갛게 하지 않는다
    const border = unsure ? "border-plate-yellow" : core && unread ? "border-board-red" : "border-steel-300";

    return (
      <label key={key} className="block text-sm font-semibold">
        <span className="flex flex-wrap items-center gap-2">
          {LABELS[key]}
          {core && <span className="text-xs font-bold text-board-red">필수</span>}
        </span>
        <input
          type="text"
          inputMode="decimal"
          value={value}
          onChange={(e) => onChange(key, e.target.value)}
          onKeyDown={(e) => {
            if (e.key === "Enter") {
              e.preventDefault();
              if (ready && !busy) onStart();
            }
          }}
          placeholder={PLACEHOLDERS[key] ?? (core ? "직접 입력" : "없으면 비워 두세요")}
          className={`${field} ${border}`}
        />
        {unread && (
          <span className="mt-1 block text-xs font-normal text-steel-600">
            {core ? "읽지 못했어요. 결과지를 보고 직접 넣어 주세요." : "읽지 못했어요. 비워 둬도 돼요."}
          </span>
        )}
        {unsure && (
          <span className="mt-1 block text-xs font-normal text-steel-600">
            <b className="mr-1 rounded-sm bg-plate-yellow px-1 font-bold text-black">확인</b>
            글자가 또렷하지 않았어요. 결과지와 같은지 봐 주세요.
          </span>
        )}
      </label>
    );
  };

  return (
    <div className="dg-whiteboard dg-rise p-5 md:p-6">
      <h2 className="font-pen text-3xl leading-none text-board-red">{fromFile ? "숫자가 맞는지 확인해 주세요" : "숫자를 넣어 주세요"}</h2>
      <p className="mt-2 text-sm text-steel-600">
        {fromFile
          ? "결과지에서 읽은 값이에요. 틀린 칸은 고쳐 주세요. 이 숫자로 상담을 써요."
          : "결과지를 보고 넣어 주세요. 필수 4칸만 채워도 상담할 수 있어요."}
      </p>

      {fromFile && lowCount > 0 && (
        <p className="mt-3 rounded-md border-2 border-plate-yellow bg-white px-3 py-2 text-sm font-semibold text-board-ink">
          또렷하지 않은 칸이 {lowCount}개 있어요. 노란 칸을 먼저 봐 주세요.
        </p>
      )}
      {warnings.length > 0 && (
        <ul className="mt-3 space-y-1 text-xs text-steel-600">
          {warnings.map((line) => (
            <li key={line}>· {line}</li>
          ))}
        </ul>
      )}

      <div className="mt-4 grid gap-3 sm:grid-cols-2 lg:grid-cols-4">{INBODY_CORE_KEYS.map((key) => renderField(key, true))}</div>
      <div className="mt-4 grid gap-3 sm:grid-cols-2 lg:grid-cols-5">{OTHER_KEYS.map((key) => renderField(key, false))}</div>

      <div className="mt-5 flex flex-wrap items-center gap-3">
        <button type="button" onClick={onStart} disabled={!ready || busy} className="dg-btn dg-btn-primary">
          {busy ? "상담을 쓰고 있어요..." : "이 숫자로 상담 시작"}
        </button>
        <button type="button" onClick={onBack} disabled={busy} className="dg-btn dg-btn-steel text-sm">
          {fromFile ? "다시 올리기" : "처음으로"}
        </button>
        {!ready && (
          <p className="text-xs font-semibold text-board-red">
            {missingCore.map((key) => LABELS[key].replace(/ \(.*\)$/, "")).join(" · ")} 칸을 채워 주세요.
          </p>
        )}
      </div>
    </div>
  );
}
