package com.example.IndiChessBackend.config;

import com.example.IndiChessBackend.model.GameType;

import java.util.Map;

public class GameTimeConfig {

    public static final Map<GameType, Long> TIME_CONTROL_MS = Map.of(
            GameType.STANDARD, 30 * 60 * 1000L,
            GameType.RAPID, 10 * 60 * 1000L,
            GameType.BLITZ,  3 * 60 * 1000L
    );

    public static long getTime(GameType type) {
        return TIME_CONTROL_MS.get(type);
    }
}
