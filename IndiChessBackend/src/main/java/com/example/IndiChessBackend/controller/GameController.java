package com.example.IndiChessBackend.controller;

import com.example.IndiChessBackend.model.DTO.*;
import com.example.IndiChessBackend.model.GameType;
import com.example.IndiChessBackend.service.GameService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.messaging.handler.annotation.*;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.web.bind.annotation.*;

import java.security.Principal;
import java.util.*;

@RestController
@RequestMapping("/api/games")
@RequiredArgsConstructor
@CrossOrigin(origins = "http://localhost:3000", allowCredentials = "true")
public class GameController {

    private final GameService gameService;

    /* ===================== REST ===================== */

    // Get full game details (includes mode + clocks)
    @GetMapping("/{matchId}")
    public ResponseEntity<GameDTO> getGame(
            @PathVariable Long matchId,
            @CookieValue(value = "JWT", required = false) String token) {

        GameDTO game = gameService.getGameDetails(matchId, token);
        return ResponseEntity.ok(game);
    }

    /* ===================== WEBSOCKET ===================== */

    // Handle move
    @MessageMapping("/game/{matchId}/move")
    @SendTo("/topic/moves/{matchId}")
    public MoveDTO handleMove(@DestinationVariable Long matchId,
                              @Payload MoveRequest moveRequest,
                              Principal principal) {

        MoveDTO move = gameService.processMove(matchId, moveRequest, principal);

        // MoveDTO must now include clocks
        return move;
    }

    // Player join
    @MessageMapping("/game/{matchId}/join")
    @SendTo("/topic/game/{matchId}")
    public GameStatusDTO handlePlayerJoin(@DestinationVariable Long matchId,
                                          @Payload JoinRequest joinRequest,
                                          Principal principal) {

        return gameService.handlePlayerJoin(matchId, joinRequest, principal);
    }

    // Resign
    @MessageMapping("/game/{matchId}/resign")
    @SendTo("/topic/game-state/{matchId}")
    public Map<String, Object> handleResign(@DestinationVariable Long matchId,
                                            Principal principal) {

        gameService.handleResignation(matchId, principal.getName());

        Map<String, Object> response = new HashMap<>();
        response.put("type", "RESIGNATION");
        response.put("player", principal.getName());
        response.put("matchId", matchId);
        response.put("timestamp", System.currentTimeMillis());

        return response;
    }

    // Draw offer
    @MessageMapping("/game/{matchId}/draw")
    @SendToUser("/queue/draw-offers")
    public Map<String, Object> handleDrawOffer(@DestinationVariable Long matchId,
                                               Principal principal) {

        gameService.handleDrawOffer(matchId, principal.getName());

        Map<String, Object> response = new HashMap<>();
        response.put("type", "DRAW_OFFER_SENT");
        response.put("matchId", matchId);
        response.put("timestamp", System.currentTimeMillis());

        return response;
    }

    // Draw accept
    @MessageMapping("/game/{matchId}/draw/accept")
    @SendTo("/topic/game-state/{matchId}")
    public Map<String, Object> handleDrawAccept(@DestinationVariable Long matchId,
                                                Principal principal) {

        Map<String, Object> response = new HashMap<>();
        response.put("type", "DRAW_ACCEPTED");
        response.put("player", principal.getName());
        response.put("matchId", matchId);
        response.put("status", "DRAW");
        response.put("timestamp", System.currentTimeMillis());

        return response;
    }

    // Chat
    @MessageMapping("/game/{matchId}/chat")
    @SendTo("/topic/chat/{matchId}")
    public Map<String, Object> handleChatMessage(@DestinationVariable Long matchId,
                                                 @Payload Map<String, String> chatMessage,
                                                 Principal principal) {

        Map<String, Object> response = new HashMap<>();
        response.put("type", "CHAT_MESSAGE");
        response.put("from", principal.getName());
        response.put("message", chatMessage.get("message"));
        response.put("matchId", matchId);
        response.put("timestamp", System.currentTimeMillis());

        return response;
    }

    /* ===================== STATUS ===================== */

    @GetMapping("/{matchId}/status")
    public ResponseEntity<Map<String, Object>> getGameStatus(@PathVariable Long matchId) {

        Map<String, Object> status = new HashMap<>();
        status.put("matchId", matchId);
        status.put("isActive", true);
        status.put("timestamp", System.currentTimeMillis());

        return ResponseEntity.ok(status);
    }

    /* ===================== MOVE HISTORY ===================== */

    @GetMapping("/{matchId}/moves")
    public ResponseEntity<Map<String, Object>> getMoveHistory(@PathVariable Long matchId) {

        Map<String, Object> response = new HashMap<>();
        response.put("matchId", matchId);
        response.put("moves", List.of());
        response.put("count", 0);

        return ResponseEntity.ok(response);
    }
}
