package com.flamingo.engine.domain;

import java.util.List;

public record MoveResult(
        GameStatus status,
        Symbol nextToMove,
        BoardSnapshot board,
        List<Move> history,
        long version
) {}
