package com.ajou.muscleup.dto.crew;

import com.ajou.muscleup.entity.CrewJoinPolicy;
import com.ajou.muscleup.entity.WorkoutCrewMemberRole;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class CrewDetailResponse {
    private Long id;
    private String name;
    private String description;
    private String ownerNickname;
    // 모임 멤버(모임장 포함)에게만 채운다. 멤버가 아니면 null.
    @Schema(description = "멤버에게만 채운다. 아니면 null")
    private String inviteCode;
    private CrewJoinPolicy joinPolicy;
    @Schema(description = "내가 멤버인지")
    private boolean joined;
    // 관리 화면을 볼 수 있는지(모임장 · 운영진 · 앱 운영자)
    @Schema(description = "관리 화면을 쓸 수 있는지(모임장 · 운영진 · 앱 운영자)")
    private boolean leader;
    // 이 모임에서 내 역할(OWNER · STAFF · MEMBER), 멤버가 아니면 null
    @Schema(description = "이 모임에서 내 역할. OWNER · STAFF · MEMBER, 멤버가 아니면 null")
    private WorkoutCrewMemberRole myRole;
    @Schema(description = "조회한 달. YYYY-MM", example = "2026-12")
    private String month;
    @Schema(description = "출석률의 기준 일수. 이번 달이면 1일부터 오늘까지, 다른 달이면 그 달 전체", example = "28")
    private int targetDays;
    // 멤버가 아니어도 보이는 모임 전체 집계.
    private int memberCount;
    @Schema(description = "그 달 멤버 전원의 운동 일수 합", example = "96")
    private long monthWorkoutTotal;
    @Schema(description = "멤버별 출석률(%)의 평균. 소수 첫째 자리까지", example = "57.1")
    private double averageAttendanceRate;
    // false 면 members · challenges[].members · kingTitles · competitionBoard 가 빈 목록이다(개인별 출석은 멤버만 본다).
    @Schema(description = "멤버별 정보를 볼 수 있는지(멤버만 true). false 면 members · kingTitles · competitionBoard · 챌린지의 members 가 빈 배열")
    private boolean memberDetailVisible;
    private List<CrewMemberAttendanceResponse> members;
    private List<CrewChallengeResponse> challenges;
    private List<CrewKingTitleResponse> kingTitles;
    private List<CrewCompetitionEntryResponse> competitionBoard;
}
