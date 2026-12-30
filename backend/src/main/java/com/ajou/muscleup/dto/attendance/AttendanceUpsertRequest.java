package com.ajou.muscleup.dto.attendance;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.Getter;

@Getter
public class AttendanceUpsertRequest {
    @Schema(description = "운동했으면 true, 쉬는 날로 남기면 false", example = "true")
    @NotNull
    private Boolean didWorkout;

    @Schema(description = "본인만 보는 메모. 200자까지. 출석 화면에서는 입력란을 없앴고(#94) 점수에 넣지 않는다", example = "하체 한 날")
    @Size(max = 200)
    private String memo;

    @Schema(description = "공유 카드에 보이는 한마디. 280자까지", example = "오늘도 출석!")
    @Size(max = 280)
    private String shareComment;

    @Schema(description = "운동 종류. weight · cardio · stretch 중에서 3개까지(대소문자 구분 없음)", example = "[\"weight\", \"cardio\"]")
    @Size(max = 3)
    private List<String> workoutTypes;

    @Schema(description = "운동 강도. light · normal · hard 중 하나. 비워도 된다. 출석 화면에서는 입력란을 없앴고(#94) 점수에 넣지 않는다", example = "normal")
    @Size(max = 16)
    private String workoutIntensity;

    @Schema(description = "사진 · 영상 주소. 10개까지")
    @Size(max = 10)
    private List<String> mediaUrls;

    /** 운동 세션을 끝내며 출석할 때(WorkoutSessionService) */
    public static AttendanceUpsertRequest workout(List<String> workoutTypes, String memo) {
        AttendanceUpsertRequest r = new AttendanceUpsertRequest();
        r.didWorkout = true;
        r.workoutTypes = workoutTypes;
        r.memo = memo;
        return r;
    }
}
