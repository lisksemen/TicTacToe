package com.flamingo.session.infrastructure.engine.dto;

import com.flamingo.session.domain.GameStatus;
import com.flamingo.session.domain.Symbol;

import java.util.UUID;

public record EngineGameResponse(
        UUID gameId,
        GameStatus status,
        Symbol nextToMove,
        String[][] board,
        long version
) {}
