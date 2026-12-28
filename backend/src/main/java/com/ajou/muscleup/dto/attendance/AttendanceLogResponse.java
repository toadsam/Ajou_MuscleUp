package com.ajou.muscleup.dto.attendance;

import com.ajou.muscleup.dto.character.CharacterChangeResponse;
import com.ajou.muscleup.dto.event.EventProgressResponse;
import com.ajou.muscleup.entity.AttendanceLog;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class AttendanceLogResponse {
    private LocalDate date;
    private boolean didWorkout;
    @Schema(description = "본인만 보는 메모")
    private String memo;
    @Schema(description = "공유 카드에 보이는 한마디")
    private String shareComment;
    @Schema(description = "운동 종류: weight · cardio · stretch", example = "[\"weight\"]")
    private List<String> workoutTypes;
    @Schema(description = "운동 강도: light · normal · hard. 없으면 null", example = "normal")
    private String workoutIntensity;
    private List<String> mediaUrls;
    @Schema(description = "공유 중인지")
    private boolean shared;
    @Schema(description = "공유 주소의 끝부분. 공유 중이 아니면 null")
    private String shareSlug;
    private int cheerCount;
    private int editCount;
    private LocalDateTime lastEditedAt;
    private LocalDateTime updatedAt;
    @Schema(description = "이번 저장으로 얻은 점수(주간 목표 보너스 포함). 조회 응답에서는 null", example = "30")
    private Integer expEarned;
    @Schema(description = "이번 저장으로 바뀐 이벤트 진행도. 조회 응답에서는 null")
    private List<EventProgressResponse> eventProgress;
    @Schema(description = "이번 저장으로 생긴 캐릭터 변화(레벨 · 경험치). 조회 응답에서는 null")
    private CharacterChangeResponse characterChange;
    /** 이번 출석으로 주간 목표를 처음 채웠으면 그 보너스(expEarned 에 이미 포함), 아니면 null */
    @Schema(description = "이번 출석으로 주간 목표를 처음 채웠을 때의 보너스(expEarned 에 이미 포함). 아니면 null")
    private Integer weeklyGoalBonus;
    /** 위와 함께: 연속 달성 주 수 */
    @Schema(description = "주간 목표 연속 달성 주 수. weeklyGoalBonus 가 있을 때만")
    private Integer weeklyGoalStreak;
    /** 이번 출석으로 받은 보상 상자: WEEKLY_GOAL(주간 목표) · LUCKY(행운) · null */
    @Schema(description = "이번 출석으로 받은 보상 상자: WEEKLY_GOAL · LUCKY. 없으면 null", example = "LUCKY")
    private String rewardBox;
    /** 이번 출석으로 새로 얻은 도감 업적(이름) */
    @Schema(description = "이번 출석으로 새로 얻은 도감 업적 이름. 없으면 null 이거나 빈 배열")
    private List<String> unlockedItems;

    /** 도감 보상(CollectionService.onWorkoutDay)을 붙인다 */
    public AttendanceLogResponse withReward(String box, List<String> unlocked) {
        this.rewardBox = box;
        this.unlockedItems = unlocked;
        return this;
    }

    public static AttendanceLogResponse from(AttendanceLog log) {
        return AttendanceLogResponse.builder()
                .date(log.getDate())
                .didWorkout(log.isDidWorkout())
                .memo(log.getMemo())
                .shareComment(log.getShareComment())
                .workoutTypes(splitWorkoutTypes(log.getWorkoutTypes()))
                .workoutIntensity(log.getWorkoutIntensity())
                .mediaUrls(splitMediaUrls(log.getMediaUrls()))
                .shared(log.isShared())
                .shareSlug(log.getShareSlug())
                .cheerCount(log.getCheerCount())
                .editCount(log.getEditCount())
                .lastEditedAt(log.getLastEditedAt())
                .updatedAt(log.getUpdatedAt())
                .build();
    }

    public static AttendanceLogResponse from(
            AttendanceLog log,
            List<EventProgressResponse> eventProgress,
            CharacterChangeResponse characterChange,
            Integer expEarned,
            Integer weeklyGoalBonus,
            Integer weeklyGoalStreak
    ) {
        return AttendanceLogResponse.builder()
                .date(log.getDate())
                .didWorkout(log.isDidWorkout())
                .memo(log.getMemo())
                .shareComment(log.getShareComment())
                .workoutTypes(splitWorkoutTypes(log.getWorkoutTypes()))
                .workoutIntensity(log.getWorkoutIntensity())
                .mediaUrls(splitMediaUrls(log.getMediaUrls()))
                .shared(log.isShared())
                .shareSlug(log.getShareSlug())
                .cheerCount(log.getCheerCount())
                .editCount(log.getEditCount())
                .lastEditedAt(log.getLastEditedAt())
                .updatedAt(log.getUpdatedAt())
                .expEarned(expEarned)
                .eventProgress(eventProgress)
                .characterChange(characterChange)
                .weeklyGoalBonus(weeklyGoalBonus)
                .weeklyGoalStreak(weeklyGoalStreak)
                .build();
    }

    private static List<String> splitWorkoutTypes(String raw) {
        if (raw == null || raw.isBlank()) {
            return Collections.emptyList();
        }
        return Arrays.stream(raw.split(","))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .toList();
    }

    private static List<String> splitMediaUrls(String raw) {
        if (raw == null || raw.isBlank()) {
            return Collections.emptyList();
        }
        return Arrays.stream(raw.split("\n"))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .toList();
    }
}
