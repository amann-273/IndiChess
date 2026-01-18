package com.example.IndiChessBackend.service;

import com.example.IndiChessBackend.config.GameTimeConfig;
import com.example.IndiChessBackend.model.GameType;
import com.example.IndiChessBackend.model.Match;
import com.example.IndiChessBackend.model.User;
import com.example.IndiChessBackend.repo.MatchRepo;
import com.example.IndiChessBackend.repo.UserRepo;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import static com.example.IndiChessBackend.model.MatchStatus.IN_PROGRESS;

@Service
@RequiredArgsConstructor
public class MatchService {

    /* ===================== MATCHMAKING STATE ===================== */

    // gameType -> waiting usernames
    private static final Map<GameType, Set<String>> waitingPlayers =
            new ConcurrentHashMap<>();

    // matchId -> players
    private static final Map<Long, String[]> matchPlayers =
            new ConcurrentHashMap<>();

    static {
        for (GameType type : GameType.values()) {
            waitingPlayers.put(type, ConcurrentHashMap.newKeySet());
        }
    }

    /* ===================== DEPENDENCIES ===================== */

    private final JwtService jwtService;
    private final UserRepo userRepo;
    private final MatchRepo matchRepo;
    private final GameService gameService;

    /* ===================== UTILS ===================== */

    private String getJwtFromCookie(HttpServletRequest request) {
        if (request.getCookies() == null) return null;
        for (Cookie cookie : request.getCookies()) {
            if ("JWT".equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    /* ===================== MATCH CREATION ===================== */

    public Optional<Long> createMatch(HttpServletRequest request, GameType gameType) {

        String token = getJwtFromCookie(request);
        String username = jwtService.extractUsername(token);

        if (username == null) return Optional.empty();

        synchronized (this) {

            Set<String> queue = waitingPlayers.get(gameType);

            for (String waitingUser : queue) {
                if (!waitingUser.equals(username)) {

                    User player1 = userRepo.getUserByUsername(waitingUser);
                    User player2 = userRepo.getUserByUsername(username);

                    if (player1 == null || player2 == null) continue;

                    long initialTime = GameTimeConfig.getTime(gameType);

                    Match match = new Match(
                            player1,
                            player2,
                            IN_PROGRESS,
                            0,
                            gameType,
                            initialTime
                    );

                    match = matchRepo.save(match);
                    Long matchId = match.getId();

                    matchPlayers.put(matchId, new String[]{waitingUser, username});
                    queue.remove(waitingUser);

                    // ✅ FIX IS HERE
                    gameService.getGameDetails(matchId, token);

                    return Optional.of(matchId);
                }
            }

            queue.add(username);
            return Optional.of(-1L);
        }
    }

    /* ===================== MATCH CHECK ===================== */

    public Optional<Long> checkMatch(HttpServletRequest request) {

        String token = getJwtFromCookie(request);
        String username = jwtService.extractUsername(token);

        if (username == null) return Optional.empty();

        synchronized (this) {
            for (Map.Entry<Long, String[]> entry : matchPlayers.entrySet()) {
                String[] players = entry.getValue();
                if (players[0].equals(username) || players[1].equals(username)) {

                    Long matchId = entry.getKey();
                    matchPlayers.remove(matchId);

                    return Optional.of(matchId);
                }
            }
        }

        return Optional.of(-1L);
    }

    /* ===================== CANCEL WAITING ===================== */

    public boolean cancelWaiting(HttpServletRequest request, GameType gameType) {

        String token = getJwtFromCookie(request);
        String username = jwtService.extractUsername(token);

        if (username == null) return false;

        return waitingPlayers.get(gameType).remove(username);
    }

    /* ===================== GAME DETAILS ===================== */

    public Map<String, Object> getGameDetailsForFrontend(Long matchId, HttpServletRequest request) {

        String token = getJwtFromCookie(request);
        String username = jwtService.extractUsername(token);

        Match match = matchRepo.findById(matchId)
                .orElseThrow(() -> new RuntimeException("Match not found"));

        boolean isPlayer1 = match.getPlayer1().getUsername().equals(username);
        boolean isPlayer2 = match.getPlayer2().getUsername().equals(username);

        if (!isPlayer1 && !isPlayer2) {
            throw new RuntimeException("Unauthorized");
        }

        boolean isWhiteTurn = match.getCurrentPly() % 2 == 0;
        boolean isMyTurn = (isPlayer1 && isWhiteTurn) || (isPlayer2 && !isWhiteTurn);

        Map<String, Object> response = new HashMap<>();
        response.put("matchId", match.getId());
        response.put("gameType", match.getGameType());

        response.put("whiteTimeMs", match.getWhiteTimeMs());
        response.put("blackTimeMs", match.getBlackTimeMs());

        response.put("playerColor", isPlayer1 ? "white" : "black");
        response.put("isMyTurn", isMyTurn);

        response.put("fenCurrent", match.getFenCurrent());
        response.put("currentPly", match.getCurrentPly());
        response.put("status", match.getStatus().toString());

        return response;
    }
}
