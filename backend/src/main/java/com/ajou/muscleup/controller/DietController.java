package com.ajou.muscleup.controller;

import com.ajou.muscleup.entity.User;
import com.ajou.muscleup.repository.UserRepository;
import com.ajou.muscleup.service.BarcodeService;
import com.ajou.muscleup.service.DietService;
import com.ajou.muscleup.service.FoodCatalogService;
import com.ajou.muscleup.service.FoodPhotoService;
import com.ajou.muscleup.service.MyFoodService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

/**
 * 식단 기록(본인만).
 *   GET    /api/diet/day?date=           하루 기록 · 합계 · 목표
 *   GET    /api/diet/summary?from=&to=   날짜별 합계(최대 31일, 기본 최근 7일)
 *   GET    /api/diet/recent-foods        최근 적은 음식(다시 넣기)
 *   GET    /api/diet/foods?q=            음식 검색(공공 영양 DB, 100g · 100ml 기준 값, 최대 30개)
 *   GET    /api/diet/barcode/{code}      포장 바코드 → 제품 이름 + 영양값 후보(식약처 바코드 정보 → 음식 검색, 저장 안 함, 하루 100번)
 *   GET    /api/diet/my-foods            내 음식(검색에 없는 음식을 저장해 둔 것)
 *   POST   /api/diet/my-foods            내 음식 저장(같은 이름이면 새 값으로) { name, amount, kcal, proteinG, carbG, fatG }
 *   PUT    /api/diet/my-foods/{id}       고치기
 *   DELETE /api/diet/my-foods/{id}       지우기
 *   POST   /api/diet/photo (image)       음식 사진 → 후보(저장 안 함, 하루 10번) — 확인 뒤 entries 에 source=PHOTO 로 저장
 *   POST   /api/diet/entries             기록 추가 { date, mealType, name, amount, kcal, proteinG, carbG, fatG }
 *   PUT    /api/diet/entries/{id}        고치기
 *   DELETE /api/diet/entries/{id}        지우기
 *   GET    /api/diet/goal                목표(없으면 체중으로 만든 제안, 둘 다 없으면 빈 응답)
 *   PUT    /api/diet/goal                목표 저장 { kcal, proteinG, carbG, fatG, source: MANUAL|INBODY }
 *   DELETE /api/diet/goal                목표 지우기
 */
@Tag(name = "식단", description = "하루 식단 기록 · 음식 검색 · 바코드 · 사진 분석 · 내 음식 · 영양 목표. 모두 본인 것만 읽고 쓴다")
@RestController
@RequestMapping("/api/diet")
@RequiredArgsConstructor
public class DietController {
    private final DietService dietService;
    private final FoodCatalogService foodCatalogService;
    private final FoodPhotoService foodPhotoService;
    private final BarcodeService barcodeService;
    private final MyFoodService myFoodService;
    private final UserRepository userRepository;

    @Operation(
            summary = "하루 식단 보기",
            description = "그날 적은 기록과 합계, 목표를 한 번에 돌려준다. "
                    + "기록은 끼니 순서(아침 · 점심 · 저녁 · 간식)이고 같은 끼니 안에서는 적은 순서다. "
                    + "`goal` 은 `GET /goal` 과 같은 값이며 저장한 목표도 제안도 없으면 null 이다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "그날의 기록 · 합계 · 목표(기록이 없으면 빈 배열과 0)"),
                    @ApiResponse(responseCode = "400", description = "date 형식이 YYYY-MM-DD 가 아님", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @GetMapping("/day")
    public DietService.DayView day(@AuthenticationPrincipal String email,
                                   @Parameter(description = "볼 날짜. YYYY-MM-DD 형식. 비우면 오늘(한국 시간)", example = "2026-12-28")
                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return dietService.day(me(email), date);
    }

    @Operation(
            summary = "날짜별 합계",
            description = "기간 안의 모든 날짜를 오름차순으로 돌려준다. 기록이 없는 날도 합계 0 으로 들어 있다. "
                    + "`to` 를 비우면 오늘, `from` 을 비우면 `to` 의 6일 전(7일치)이다. 한 번에 31일까지 볼 수 있다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "날짜별 합계 목록"),
                    @ApiResponse(responseCode = "400", description = "날짜 형식 오류, from 이 to 보다 뒤, 기간이 31일을 넘음", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @GetMapping("/summary")
    public List<DietService.DaySummary> summary(@AuthenticationPrincipal String email,
                                                @Parameter(description = "시작 날짜. YYYY-MM-DD 형식", example = "2026-12-22")
                                                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                @Parameter(description = "끝 날짜(포함). YYYY-MM-DD 형식", example = "2026-12-28")
                                                @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return dietService.summary(me(email), from, to);
    }

    @Operation(
            summary = "최근 적은 음식",
            description = "다시 넣기용. 최근 기록 200개 안에서 이름이 같은 것(대소문자 구분 없음)은 가장 최근 값 하나만 남기고, "
                    + "최근 순으로 20개까지 돌려준다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "최근 음식 목록(없으면 빈 배열)"),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @GetMapping("/recent-foods")
    public List<DietService.RecentFood> recentFoods(@AuthenticationPrincipal String email) {
        return dietService.recentFoods(me(email));
    }

    @Operation(
            summary = "음식 검색",
            description = """
                    음식 이름 · 제조사로 찾는다. 영양값은 100g 또는 100ml 기준이다(`basis`).

                    - 띄어 쓴 낱말(앞에서 4개까지)이 모두 들어간 음식만 찾는다. 띄어쓰기 · 괄호 · 쉼표 · 대소문자는 무시한다.
                    - 30개까지 돌려준다. 이름이 검색어와 같은 것, 검색어로 시작하는 것이 앞에 온다.
                    - 검색어가 비어 있으면 빈 목록이다.
                    - `ready` 가 false 면 서버가 음식 데이터를 아직 읽는 중이다. 잠시 뒤 다시 찾는다.
                    """,
            responses = {
                    @ApiResponse(responseCode = "200", description = "검색 결과"),
                    @ApiResponse(responseCode = "400", description = "검색어가 40자를 넘음", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @GetMapping("/foods")
    public FoodCatalogService.SearchResult foods(@AuthenticationPrincipal String email,
                                                 @Parameter(description = "검색어. 40자까지", example = "닭가슴살")
                                                 @RequestParam(required = false) String q) {
        me(email);
        if (q != null && q.length() > 40) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "검색어는 40자까지예요.");
        }
        return foodCatalogService.search(q);
    }

    @Operation(
            summary = "바코드로 제품 찾기",
            description = """
                    포장 바코드로 제품 이름 · 회사를 찾고, 그 이름으로 음식 검색을 돌려 영양값 후보를 붙인다. 저장하지 않는다.

                    - 등록되지 않은 바코드는 오류가 아니라 200 에 `found` false 로 온다.
                    - `matches` 는 5개까지이고 첫 번째가 가장 잘 맞는다. 비어 있으면 이름만 채우고 영양값은 직접 적는다.
                    - 한 사람이 하루 100번까지 조회할 수 있다(서버 기본 설정).
                    """,
            responses = {
                    @ApiResponse(responseCode = "200", description = "제품 정보와 영양값 후보"),
                    @ApiResponse(responseCode = "400", description = "바코드가 숫자 8~14자리가 아님", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "429", description = "하루 조회 횟수를 넘음", content = @Content),
                    @ApiResponse(responseCode = "502", description = "바코드 정보를 가져오지 못함. 잠시 뒤 다시 보낸다", content = @Content),
                    @ApiResponse(responseCode = "503", description = "이 서버에서 바코드 조회가 꺼져 있음", content = @Content)
            }
    )
    @GetMapping("/barcode/{code}")
    public BarcodeService.BarcodeResult barcode(@AuthenticationPrincipal String email,
                                                @Parameter(description = "바코드 숫자. 8~14자리", example = "8801043014809")
                                                @PathVariable String code) {
        return barcodeService.lookup(me(email), code);
    }

    @Operation(
            summary = "내 음식 목록",
            description = "검색에 없는 음식을 저장해 둔 것. 이름 오름차순으로 돌려준다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "내 음식 목록(없으면 빈 배열)"),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @GetMapping("/my-foods")
    public List<MyFoodService.FoodView> myFoods(@AuthenticationPrincipal String email) {
        return myFoodService.list(me(email));
    }

    @Operation(
            summary = "내 음식 저장",
            description = "같은 이름(띄어쓰기 · 대소문자 무시)의 내 음식이 이미 있으면 새로 만들지 않고 그 음식을 보낸 값으로 바꾼다. "
                    + "내 음식은 100개까지 둘 수 있다. 새로 만들어도 응답은 200 이다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "저장된 내 음식"),
                    @ApiResponse(responseCode = "400", description = "이름 없음 · 60자 초과, 양 30자 초과, 영양값 범위 밖, 100개를 넘음", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @PostMapping("/my-foods")
    public MyFoodService.FoodView saveMyFood(@AuthenticationPrincipal String email, @RequestBody MyFoodService.FoodRequest req) {
        return myFoodService.save(me(email), req);
    }

    @Operation(
            summary = "내 음식 고치기",
            description = "보낸 값으로 통째로 바꾼다. 빼고 보낸 양 · 영양값은 비워진다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "고친 내 음식"),
                    @ApiResponse(responseCode = "400", description = "이름 없음 · 60자 초과, 양 30자 초과, 영양값 범위 밖", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "404", description = "그 번호의 내 음식이 없음(남의 것도 404)", content = @Content),
                    @ApiResponse(responseCode = "409", description = "같은 이름의 다른 내 음식이 있음", content = @Content)
            }
    )
    @PutMapping("/my-foods/{id}")
    public MyFoodService.FoodView updateMyFood(@AuthenticationPrincipal String email, @PathVariable Long id,
                                               @RequestBody MyFoodService.FoodRequest req) {
        return myFoodService.update(me(email), id, req);
    }

    @Operation(
            summary = "내 음식 지우기",
            description = "이미 적은 식단 기록은 그대로 남는다.",
            responses = {
                    @ApiResponse(responseCode = "204", description = "지워짐(본문 없음)"),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "404", description = "그 번호의 내 음식이 없음(남의 것도 404)", content = @Content)
            }
    )
    @DeleteMapping("/my-foods/{id}")
    public ResponseEntity<Void> deleteMyFood(@AuthenticationPrincipal String email, @PathVariable Long id) {
        myFoodService.delete(me(email), id);
        return ResponseEntity.noContent().build();
    }

    @Operation(
            summary = "음식 사진 분석",
            description = """
                    사진 속 음식 후보를 돌려준다. 기록도 사진도 저장하지 않는다. 확인한 뒤 `POST /entries` 에 `source` PHOTO 로 저장한다.

                    - `image` 는 JPG · PNG · WEBP, 6MB 까지. 파일 이름이나 Content-Type 이 아니라 파일 내용으로 형식을 판별한다.
                    - 후보마다 음식 검색 결과(`matches`)가 3개까지 붙는다. 비어 있으면 `ai…` 추정값을 쓴다.
                    - 음식이 없는 사진은 오류가 아니라 200 에 `food` false 로 온다.
                    - 한 사람이 하루에 분석할 수 있는 횟수는 응답의 `dailyLimit` 이다(서버 기본 설정 10번).
                    """,
            responses = {
                    @ApiResponse(responseCode = "200", description = "음식 후보"),
                    @ApiResponse(responseCode = "400", description = "사진이 없거나 비어 있음, JPG · PNG · WEBP 가 아님", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "413", description = "사진이 6MB 를 넘음", content = @Content),
                    @ApiResponse(responseCode = "429", description = "하루 분석 횟수를 넘음", content = @Content),
                    @ApiResponse(responseCode = "502", description = "분석에 실패함. 잠시 뒤 다시 보낸다", content = @Content),
                    @ApiResponse(responseCode = "503", description = "사진 분석을 지금 쓸 수 없음. 직접 적는다", content = @Content)
            }
    )
    @PostMapping(value = "/photo", consumes = "multipart/form-data")
    public FoodPhotoService.PhotoResult photo(@AuthenticationPrincipal String email, @RequestPart("image") MultipartFile image)
            throws IOException {
        return foodPhotoService.analyze(me(email), image == null ? null : image.getBytes());
    }

    @Operation(
            summary = "식단 기록 추가",
            description = """
                    음식 하나를 기록한다.

                    - `mealType` · `name` 은 필수다. 영양값과 양은 비워도 된다.
                    - `date` 를 비우면 오늘(한국 시간)이다. 미래 날짜와 2020-01-01 보다 앞선 날짜는 받지 않는다.
                    - 하루에 60개까지 기록할 수 있다.
                    - `source` 는 PHOTO 일 때만 PHOTO 로 남고, 비우거나 다른 값이면 MANUAL 이다.
                    """,
            responses = {
                    @ApiResponse(responseCode = "201", description = "저장된 기록"),
                    @ApiResponse(responseCode = "400", description = "끼니 · 이름 없음, 길이 초과, 영양값 범위 밖, 받지 않는 날짜, 하루 60개를 넘음", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @PostMapping("/entries")
    public ResponseEntity<DietService.EntryView> add(@AuthenticationPrincipal String email, @RequestBody DietService.EntryRequest req) {
        return ResponseEntity.status(HttpStatus.CREATED).body(dietService.add(me(email), req));
    }

    @Operation(
            summary = "식단 기록 고치기",
            description = "`date` · `mealType` 은 빼고 보내면 원래 값을 둔다. `name` 은 항상 보내야 하고, "
                    + "빼고 보낸 양 · 영양값은 비워진다. `source` 는 바뀌지 않는다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "고친 기록"),
                    @ApiResponse(responseCode = "400", description = "이름 없음, 길이 초과, 영양값 범위 밖, 받지 않는 날짜", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "404", description = "그 번호의 기록이 없음(남의 기록도 404)", content = @Content)
            }
    )
    @PutMapping("/entries/{id}")
    public DietService.EntryView update(@AuthenticationPrincipal String email, @PathVariable Long id,
                                        @RequestBody DietService.EntryRequest req) {
        return dietService.update(me(email), id, req);
    }

    @Operation(
            summary = "식단 기록 지우기",
            description = "기록 하나를 지운다.",
            responses = {
                    @ApiResponse(responseCode = "204", description = "지워짐(본문 없음)"),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content),
                    @ApiResponse(responseCode = "404", description = "그 번호의 기록이 없음(남의 기록도 404)", content = @Content)
            }
    )
    @DeleteMapping("/entries/{id}")
    public ResponseEntity<Void> delete(@AuthenticationPrincipal String email, @PathVariable Long id) {
        dietService.delete(me(email), id);
        return ResponseEntity.noContent().build();
    }

    @Operation(
            summary = "하루 영양 목표 보기",
            description = """
                    - 저장한 목표가 있으면 그 값(`saved` true).
                    - 없고 체중 기록이 있으면 제안을 돌려준다(`saved` false, `source` BODY_STATS). \
                    제안은 단백질만 있고(체중 kg × 1.6 g) 나머지는 null 이다.
                    - 둘 다 없으면 본문 없이 204.
                    """,
            responses = {
                    @ApiResponse(responseCode = "200", description = "저장한 목표 또는 제안"),
                    @ApiResponse(responseCode = "204", description = "목표도 체중 기록도 없음(본문 없음)", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @GetMapping("/goal")
    public ResponseEntity<DietService.GoalView> goal(@AuthenticationPrincipal String email) {
        DietService.GoalView goal = dietService.goal(me(email));
        return goal == null ? ResponseEntity.noContent().build() : ResponseEntity.ok(goal);
    }

    @Operation(
            summary = "하루 영양 목표 저장",
            description = "목표는 한 사람에 하나다. 보낸 값으로 통째로 바꾸므로 빼고 보낸 항목은 비워진다. 네 값 중 하나는 있어야 한다. "
                    + "`source` 는 INBODY 일 때만 INBODY 로 남고, 비우거나 다른 값이면 MANUAL 이다.",
            responses = {
                    @ApiResponse(responseCode = "200", description = "저장된 목표"),
                    @ApiResponse(responseCode = "400", description = "네 값이 모두 비어 있음, 범위 밖의 값", content = @Content),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @PutMapping("/goal")
    public DietService.GoalView saveGoal(@AuthenticationPrincipal String email, @RequestBody DietService.GoalRequest req) {
        return dietService.saveGoal(me(email), req);
    }

    @Operation(
            summary = "하루 영양 목표 지우기",
            description = "저장한 목표가 없어도 204 다. 지운 뒤 `GET /goal` 은 체중 기록이 있으면 다시 제안을 돌려준다.",
            responses = {
                    @ApiResponse(responseCode = "204", description = "지워짐(본문 없음)"),
                    @ApiResponse(responseCode = "401", description = "로그인 필요", content = @Content)
            }
    )
    @DeleteMapping("/goal")
    public ResponseEntity<Void> deleteGoal(@AuthenticationPrincipal String email) {
        dietService.deleteGoal(me(email));
        return ResponseEntity.noContent().build();
    }

    private User me(String email) {
        if (email == null || email.isBlank() || "anonymousUser".equals(email)) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "로그인이 필요해요.");
        }
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "로그인이 필요해요."));
    }
}
