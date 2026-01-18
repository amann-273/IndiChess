package com.example.IndiChessBackend.service;

import com.example.IndiChessBackend.model.DTO.*;
import com.example.IndiChessBackend.model.GameType;
import com.example.IndiChessBackend.model.Match;
import com.example.IndiChessBackend.repo.MatchRepo;
import lombok.*;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;

import java.security.Principal;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Service
@RequiredArgsConstructor
public class GameService {

    private final MatchRepo matchRepo;
    private final JwtService jwtService;
    private final SimpMessagingTemplate messagingTemplate;
    private final MyUserDetailsService userDetailsService;

    private final Map<Long, GameState> activeGames = new ConcurrentHashMap<>();

    /* ===================== GAME STATE ===================== */

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    private static class GameState {
        private String[][] board;
        private boolean whiteTurn;
        private String status;
        private String whitePlayer;
        private String blackPlayer;
        private LocalDateTime lastMoveTime;
        private long whiteTimeMs;
        private long blackTimeMs;
        private GameType gameType;
    }

    /* ===================== GAME DETAILS ===================== */

    public GameDTO getGameDetails(Long matchId, String token) {

        String username = jwtService.extractUsername(token);
        Match match = matchRepo.findById(matchId)
                .orElseThrow(() -> new RuntimeException("Game not found"));

        GameState state = activeGames.computeIfAbsent(matchId, id -> initializeGameState(match));

        boolean isWhite = match.getPlayer1().getUsername().equals(username);

        GameDTO dto = new GameDTO();
        dto.setId(matchId);
        dto.setPlayer1(match.getPlayer1());
        dto.setPlayer2(match.getPlayer2());
        dto.setPlayerColor(isWhite ? "white" : "black");
        dto.setMyTurn(state.whiteTurn == isWhite);
        dto.setBoard(state.board);
        dto.setFen(convertBoardToFEN(state.board, state.whiteTurn));
        dto.setGameType(match.getGameType().name());
        dto.setWhiteTimeMs(state.whiteTimeMs);
        dto.setBlackTimeMs(state.blackTimeMs);
        dto.setStatus(state.status);

        return dto;
    }

    /* ===================== MOVE ===================== */

    public synchronized MoveDTO processMove(Long matchId, MoveRequest req, Principal principal) {

        GameState state = activeGames.get(matchId);
        if (state == null) throw new RuntimeException("Game not active");

        boolean isWhiteMove = state.whiteTurn;
        String expectedUser = isWhiteMove ? state.whitePlayer : state.blackPlayer;

        if (!principal.getName().equals(expectedUser)) {
            throw new RuntimeException("Not your turn");
        }

        /* ===== TIME DEDUCTION ===== */
        LocalDateTime now = LocalDateTime.now();
        long elapsedMs = Duration.between(state.lastMoveTime, now).toMillis();

        if (isWhiteMove) {
            state.whiteTimeMs -= elapsedMs;
            if (state.whiteTimeMs <= 0) {
                state.status = "BLACK_WON_TIME";
            }
        } else {
            state.blackTimeMs -= elapsedMs;
            if (state.blackTimeMs <= 0) {
                state.status = "WHITE_WON_TIME";
            }
        }

        state.lastMoveTime = now;

        /* ===== BOARD UPDATE ===== */
        state.board = req.getBoard();
        state.whiteTurn = !state.whiteTurn;

        /* ===== DB SYNC ===== */
        Match match = matchRepo.findById(matchId).orElseThrow();
        match.setWhiteTimeMs(state.whiteTimeMs);
        match.setBlackTimeMs(state.blackTimeMs);
        match.setFenCurrent(req.getFenAfter());
        match.setCurrentPly(match.getCurrentPly() + 1);
        matchRepo.save(match);

        /* ===== RESPONSE ===== */
        MoveDTO dto = new MoveDTO();
        dto.setMatchId(matchId);
        dto.setBoard(state.board);
        dto.setWhiteTimeMs(state.whiteTimeMs);
        dto.setBlackTimeMs(state.blackTimeMs);
        dto.setIsWhiteTurn(state.whiteTurn);
        dto.setPlayerUsername(principal.getName());
        dto.setMoveNotation(createUCI(req));

        return dto;
    }

    /* ===================== INIT ===================== */

    private GameState initializeGameState(Match match) {

        String[][] board = {
                {"r","n","b","q","k","b","n","r"},
                {"p","p","p","p","p","p","p","p"},
                {"","","","","","","",""},
                {"","","","","","","",""},
                {"","","","","","","",""},
                {"","","","","","","",""},
                {"P","P","P","P","P","P","P","P"},
                {"R","N","B","Q","K","B","N","R"}
        };

        return new GameState(
                board,
                true,
                "IN_PROGRESS",
                match.getPlayer1().getUsername(),
                match.getPlayer2().getUsername(),
                LocalDateTime.now(),
                match.getWhiteTimeMs(),
                match.getBlackTimeMs(),
                match.getGameType()
        );
    }

    /* ===================== UTILS ===================== */

    private String createUCI(MoveRequest m) {
        return "" + (char)('a'+m.getFromCol()) + (8-m.getFromRow()) +
                (char)('a'+m.getToCol()) + (8-m.getToRow());
    }

    private String convertBoardToFEN(String[][] board, boolean whiteTurn) {
        StringBuilder fen = new StringBuilder();
        for (int r = 0; r < 8; r++) {
            int empty = 0;
            for (int c = 0; c < 8; c++) {
                String p = board[r][c];
                if (p == null || p.isEmpty()) empty++;
                else {
                    if (empty > 0) fen.append(empty);
                    empty = 0;
                    fen.append(p);
                }
            }
            if (empty > 0) fen.append(empty);
            if (r < 7) fen.append("/");
        }
        return fen + (whiteTurn ? " w" : " b") + " KQkq - 0 1";
    }

    public GameStatusDTO handlePlayerJoin(
            Long matchId,
            JoinRequest joinRequest,
            Principal principal
    ) {
        Match match = matchRepo.findById(matchId)
                .orElseThrow(() -> new RuntimeException("Match not found"));

        GameState state = activeGames.computeIfAbsent(
                matchId,
                id -> initializeGameState(match)
        );

        GameStatusDTO dto = new GameStatusDTO();
        dto.setMatchId(matchId);
        dto.setStatus(state.getStatus());
        dto.setPlayerColor(joinRequest.getPlayerColor());
        dto.setMyTurn(
                (joinRequest.getPlayerColor().equals("white") && state.isWhiteTurn()) ||
                        (joinRequest.getPlayerColor().equals("black") && !state.isWhiteTurn())
        );
        dto.setBoard(state.getBoard());
        dto.setFen(convertBoardToFEN(state.getBoard(), state.isWhiteTurn()));

        return dto;
    }

    public void handleResignation(Long matchId, String username) {

        GameState state = activeGames.get(matchId);
        if (state == null) return;

        boolean isWhite = state.getWhitePlayer().equals(username);

        state.setStatus(isWhite ? "BLACK_WON_RESIGNATION" : "WHITE_WON_RESIGNATION");

        Match match = matchRepo.findById(matchId).orElseThrow();
        match.setStatus(
                isWhite
                        ? com.example.IndiChessBackend.model.MatchStatus.PLAYER2_WON
                        : com.example.IndiChessBackend.model.MatchStatus.PLAYER1_WON
        );
        matchRepo.save(match);

        GameStatusDTO dto = new GameStatusDTO();
        dto.setMatchId(matchId);
        dto.setStatus(state.getStatus());

        messagingTemplate.convertAndSend(
                "/topic/game-state/" + matchId,
                dto
        );
    }

    public void handleDrawOffer(Long matchId, String username) {

        GameState state = activeGames.get(matchId);
        if (state == null) return;

        String opponent =
                state.getWhitePlayer().equals(username)
                        ? state.getBlackPlayer()
                        : state.getWhitePlayer();

        Map<String, Object> drawOffer = new HashMap<>();
        drawOffer.put("type", "DRAW_OFFER");
        drawOffer.put("from", username);
        drawOffer.put("matchId", matchId);

        messagingTemplate.convertAndSendToUser(
                opponent,
                "/queue/draw-offers",
                drawOffer
        );
    }

}
