package com.ajou.muscleup.service;

import com.ajou.muscleup.dto.ai.AiChatLogItem;
import com.ajou.muscleup.dto.brag.BragCommentResponse;
import com.ajou.muscleup.dto.brag.BragPostResponse;
import com.ajou.muscleup.dto.brag.MyPageResponse;
import com.ajou.muscleup.entity.BragLike;
import com.ajou.muscleup.entity.BragPost;
import com.ajou.muscleup.entity.User;
import com.ajou.muscleup.repository.BragCommentRepository;
import com.ajou.muscleup.repository.BragLikeRepository;
import com.ajou.muscleup.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MyPageServiceImpl implements MyPageService {
    private final UserRepository userRepository;
    private final BragCommentRepository commentRepository;
    private final BragLikeRepository likeRepository;
    private final BragPostService bragPostService;
    private final AiChatHistoryService aiChatHistoryService;

    @Override
    public MyPageResponse fetch(String userEmail) {
        User user = userRepository.findByEmail(userEmail)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "로그인이 필요합니다."));

        List<BragCommentResponse> comments = commentRepository.findTop20ByUser_IdOrderByCreatedAtDesc(user.getId())
                .stream().map(BragCommentResponse::from).toList();

        // 응원한 글 20개의 응원 수를 글마다 묻지 않고 한 번에 읽는다(#125)
        List<BragPost> likedPosts = likeRepository.findRecentByUser(user.getId()).stream()
                .limit(20)
                .map(BragLike::getBragPost)
                .toList();
        Map<Long, Long> likeCounts = new HashMap<>();
        if (!likedPosts.isEmpty()) {
            for (Object[] row : likeRepository.countByPostIds(likedPosts.stream().map(BragPost::getId).toList())) {
                likeCounts.put((Long) row[0], (Long) row[1]);
            }
        }
        List<BragPostResponse> likes = likedPosts.stream()
                .map(p -> BragPostResponse.from(p, likeCounts.getOrDefault(p.getId(), 0L)))
                .toList();

        List<AiChatLogItem> chats = aiChatHistoryService.getRecent(userEmail, null, 20);

        return new MyPageResponse(user.getEmail(), user.getNickname(), user.getCreatedAt(), comments, likes, chats);
    }
}
