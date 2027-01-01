package com.ajou.muscleup.controller;

import com.ajou.muscleup.config.TimeConfig;
import com.ajou.muscleup.entity.BragComment;
import com.ajou.muscleup.entity.BragLike;
import com.ajou.muscleup.entity.BragPost;
import com.ajou.muscleup.entity.BragVisibility;
import com.ajou.muscleup.entity.CmsEvent;
import com.ajou.muscleup.entity.CmsEventStatus;
import com.ajou.muscleup.entity.CrewJoinRequestStatus;
import com.ajou.muscleup.entity.FriendChatRoom;
import com.ajou.muscleup.entity.FriendRequest;
import com.ajou.muscleup.entity.FriendRequestStatus;
import com.ajou.muscleup.entity.Friendship;
import com.ajou.muscleup.entity.User;
import com.ajou.muscleup.entity.WorkoutCrew;
import com.ajou.muscleup.entity.WorkoutCrewJoinRequest;
import com.ajou.muscleup.entity.WorkoutCrewMember;
import com.ajou.muscleup.entity.WorkoutCrewMemberRole;
import com.ajou.muscleup.entity.WorkoutSession;
import com.ajou.muscleup.entity.WorkoutSet;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 목록 API 가 줄 수만큼 SQL 을 더 보내지 않는지 본다(#125, N+1).
 * 3줄일 때와 9줄일 때 요청 한 번에 나간 SQL 횟수가 같아야 한다.
 * 횟수를 숫자로 고정하지 않는 이유: 조회가 하나 늘어도 깨지지 않고, 줄 수를 따라 늘 때만 깨지게.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ListQueryCountTest {

    @Autowired MockMvc mvc;
    @Autowired EntityManager em;
    @Autowired EntityManagerFactory emf;

    private static final String LIST = "$.length()";
    private static final String PAGE = "$.content.length()";

    @Value("${spring.jpa.properties.hibernate.default_batch_fetch_size}") String batchSize;

    private Statistics stats;
    private User me;
    private int seq;

    @BeforeEach
    void setUp() {
        stats = emf.unwrap(SessionFactory.class).getStatistics();
        stats.setStatisticsEnabled(true);
        me = user("me");
    }

    private User user(String tag) {
        int n = ++seq;
        User u = User.builder().name("qc").email("qc-" + tag + "-" + n + "@test.local").password("x").role("ROLE_USER")
                .nickname("qc" + tag + n).createdAt(LocalDateTime.now()).build();
        em.persist(u);
        return u;
    }

    private static RequestPostProcessor as(User u) {
        return authentication(new UsernamePasswordAuthenticationToken(u.getEmail(), null, List.of(new SimpleGrantedAuthority("ROLE_USER"))));
    }

    /** 요청 한 번에 나간 SQL 횟수. 먼저 영속성 컨텍스트를 비워야 한다 — 안 비우면 방금 넣은 객체를 그대로 써서 DB 에 묻지 않는다 */
    private long sqlCount(String url, String rowsPath, int rows) throws Exception {
        em.flush();
        em.clear();
        stats.clear();
        // 줄 수도 같이 본다 — 목록이 비어 있으면 횟수가 같아도 아무것도 확인한 게 아니다
        mvc.perform(get(url).with(as(me))).andExpect(status().isOk()).andExpect(jsonPath(rowsPath).value(rows));
        return stats.getPrepareStatementCount();
    }

    /** 3줄을 넣고 세고, 6줄을 더 넣어 9줄로 다시 센다. 두 횟수가 같아야 한다 */
    private void assertSameAt3And9(String url, String rowsPath, Runnable addRow) throws Exception {
        for (int i = 0; i < 3; i++) addRow.run();
        long at3 = sqlCount(url, rowsPath, 3);
        for (int i = 0; i < 6; i++) addRow.run();
        long at9 = sqlCount(url, rowsPath, 9);
        assertEquals(at3, at9, url + " — 3줄일 때 SQL " + at3 + "번, 9줄일 때 " + at9 + "번");
    }

    private BragPost brag(User author) {
        BragPost p = BragPost.builder().user(author).title("자랑 " + (++seq)).content("본문")
                .mediaUrls(new ArrayList<>(List.of("/m.png"))).visibility(BragVisibility.PUBLIC).build();
        em.persist(p);
        return p;
    }

    private void pair(User other, boolean chatRoom) {
        User low = me.getId() < other.getId() ? me : other;
        User high = low == me ? other : me;
        if (chatRoom) em.persist(FriendChatRoom.builder().userLow(low).userHigh(high).build());
        else em.persist(Friendship.builder().userLow(low).userHigh(high).build());
    }

    private WorkoutCrew gym() {
        int n = ++seq;
        WorkoutCrew g = WorkoutCrew.builder().name("횟수 짐 " + n).slug("qc-gym-" + n).owner(me).build();
        em.persist(g);
        return g;
    }

    /** 테스트는 운영용 application.properties 를 읽지 않는다. 운영 파일에도 같은 값이 있는지 따로 본다 */
    @Test
    void productionConfigHasSameBatchSize() throws Exception {
        Properties main = new Properties();
        try (InputStream in = Files.newInputStream(Path.of("src/main/resources/application.properties"))) {
            main.load(in);
        }
        assertEquals(batchSize, main.getProperty("spring.jpa.properties.hibernate.default_batch_fetch_size"));
    }

    @Test
    void brags() throws Exception {
        assertSameAt3And9("/api/brags?size=30", PAGE, () -> brag(user("author")));
    }

    @Test
    void bragComments() throws Exception {
        BragPost post = brag(me);
        assertSameAt3And9("/api/brags/" + post.getId() + "/comments", LIST,
                () -> em.persist(BragComment.builder().bragPost(post).user(user("commenter")).content("멋져요").build()));
    }

    @Test
    void friends() throws Exception {
        assertSameAt3And9("/api/friends", LIST, () -> pair(user("friend"), false));
    }

    @Test
    void incomingFriendRequests() throws Exception {
        assertSameAt3And9("/api/friends/requests/incoming", LIST,
                () -> em.persist(FriendRequest.builder().requester(user("asker")).receiver(me).status(FriendRequestStatus.PENDING).build()));
    }

    @Test
    void friendChatRooms() throws Exception {
        assertSameAt3And9("/api/friends/chat/rooms", LIST, () -> pair(user("chat"), true));
    }

    @Test
    void workouts() throws Exception {
        LocalDate today = LocalDate.now(TimeConfig.KST);
        assertSameAt3And9("/api/workouts?month=" + YearMonth.from(today), LIST, () -> {
            LocalDateTime start = today.atTime(6, 0).plusMinutes(++seq);
            WorkoutSession s = WorkoutSession.builder().user(me).performedOn(today).startedAt(start).endedAt(start.plusMinutes(30))
                    .durationSec(1800).totalVolume(500).totalSets(1).build();
            s.getSets().add(WorkoutSet.builder().session(s).exercise("SQUAT").exerciseOrder(0).setOrder(0).weightKg(100).reps(5).build());
            em.persist(s);
        });
    }

    @Test
    void crewJoinRequests() throws Exception {
        WorkoutCrew crew = WorkoutCrew.builder().name("횟수 모임").owner(me).build();
        em.persist(crew);
        em.persist(WorkoutCrewMember.builder().crew(crew).user(me).role(WorkoutCrewMemberRole.OWNER).build());
        assertSameAt3And9("/api/crew/groups/" + crew.getId() + "/join-requests", LIST,
                () -> em.persist(WorkoutCrewJoinRequest.builder().crew(crew).user(user("joiner")).status(CrewJoinRequestStatus.PENDING).build()));
    }

    @Test
    void events() throws Exception {
        LocalDateTime now = LocalDateTime.now();
        // 행사마다 다른 짐에 속하게 한다 — 같은 짐이면 한 번만 읽어서 N+1 이 드러나지 않는다
        assertSameAt3And9("/api/events?size=30", PAGE, () -> em.persist(CmsEvent.builder().gym(gym())
                .title("행사 " + (++seq)).summary("요약").content("내용").thumbnailUrl("/t.png")
                .startAt(now.minusDays(1)).endAt(now.plusDays(7)).status(CmsEventStatus.ACTIVE)
                .ctaText("보기").ctaLink("/events").tags(new ArrayList<>(List.of("태그"))).build()));
    }

    /* ---------- 반복문 안에서 직접 조회하던 곳 (#125 2/3) ---------- */

    private WorkoutCrew gymOf(User owner, String name) {
        int n = ++seq;
        WorkoutCrew g = WorkoutCrew.builder().name(name + " " + n).slug("qc-gym-" + n).owner(owner).build();
        em.persist(g);
        return g;
    }

    private void join(WorkoutCrew g, WorkoutCrewMemberRole role) {
        em.persist(WorkoutCrewMember.builder().crew(g).user(me).role(role).build());
    }

    @Test
    void myPageLikes() throws Exception {
        assertSameAt3And9("/api/mypage", "$.recentLikes.length()",
                () -> em.persist(BragLike.builder().bragPost(brag(user("author"))).user(me).build()));
    }

    // 짐 주인은 남이어야 한다 — 내가 주인이면 역할을 DB 에 묻지 않아 N+1 이 드러나지 않는다
    @Test
    void gymSearch() throws Exception {
        assertSameAt3And9("/api/gyms?q=qcfind", LIST, () -> gymOf(user("owner"), "qcfind"));
    }

    @Test
    void myGyms() throws Exception {
        assertSameAt3And9("/api/gyms/mine", LIST, () -> join(gymOf(user("owner"), "qcmine"), WorkoutCrewMemberRole.MEMBER));
    }

    /** 역할을 한 번에 읽어도 응답의 역할은 그대로여야 한다: 주인 · 스태프 · 멤버 · 가입 안 함 */
    @Test
    void gymListsKeepMyRole() throws Exception {
        User other = user("owner");
        WorkoutCrew mineAsOwner = gymOf(me, "qcrole-owner");
        join(mineAsOwner, WorkoutCrewMemberRole.OWNER);
        // 주인인데 멤버 표에는 MEMBER 로 적힌 경우 — 주인이 이긴다
        join(gymOf(me, "qcrole-ownerfirst"), WorkoutCrewMemberRole.MEMBER);
        join(gymOf(other, "qcrole-staff"), WorkoutCrewMemberRole.STAFF);
        join(gymOf(other, "qcrole-member"), WorkoutCrewMemberRole.MEMBER);
        gymOf(other, "qcrole-none");
        em.flush();
        em.clear();

        mvc.perform(get("/api/gyms?q=qcrole").with(as(me))).andExpect(status().isOk())
                .andExpect(jsonPath(LIST).value(5))
                .andExpect(jsonPath("$[?(@.name =~ /qcrole-owner .*/)].myRole").value("OWNER"))
                .andExpect(jsonPath("$[?(@.name =~ /qcrole-ownerfirst .*/)].myRole").value("OWNER"))
                .andExpect(jsonPath("$[?(@.name =~ /qcrole-staff .*/)].myRole").value("STAFF"))
                .andExpect(jsonPath("$[?(@.name =~ /qcrole-member .*/)].myRole").value("MEMBER"))
                .andExpect(jsonPath("$[?(@.name =~ /qcrole-member .*/)].joined").value(true))
                .andExpect(jsonPath("$[?(@.name =~ /qcrole-none .*/)].joined").value(false))
                .andExpect(jsonPath("$[?(@.name =~ /qcrole-none .*/ && @.myRole != null)]").isEmpty());
        em.clear();
        mvc.perform(get("/api/gyms/mine").with(as(me))).andExpect(status().isOk())
                .andExpect(jsonPath(LIST).value(4))
                .andExpect(jsonPath("$[?(@.name =~ /qcrole-owner .*/)].myRole").value("OWNER"))
                .andExpect(jsonPath("$[?(@.name =~ /qcrole-ownerfirst .*/)].myRole").value("OWNER"))
                .andExpect(jsonPath("$[?(@.name =~ /qcrole-staff .*/)].myRole").value("STAFF"))
                .andExpect(jsonPath("$[?(@.name =~ /qcrole-member .*/)].myRole").value("MEMBER"));
        // 로그인하지 않으면 역할이 없다
        mvc.perform(get("/api/gyms?q=qcrole")).andExpect(status().isOk())
                .andExpect(jsonPath(LIST).value(5))
                .andExpect(jsonPath("$[?(@.myRole != null)]").isEmpty());
    }
}
