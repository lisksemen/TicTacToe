package com.flamingo.session.infrastructure.sse;

import com.flamingo.session.domain.GameStatus;
import com.flamingo.session.domain.SessionStatus;
import com.flamingo.session.domain.Symbol;

import java.util.UUID;

/**
 * Tagged union of events the session pushes to UI. Discriminated by {@code type} on the wire.
 *
 * <p>Why one event type per situation (not "moveCount + statusCode" mish-mash): each event
 * has a stable schema that the UI can dispatch on. Adds an event type → add a frontend handler;
 * never breaks existing ones.
 */
public sealed interface GameEvent {

    String type();

    record SessionStarted(UUID sessionId) implements GameEvent {
        public String type() { return "SESSION_STARTED"; }
    }

    record MoveMade(UUID sessionId, int moveIndex, Symbol symbol, int row, int col,
                    String[][] board, GameStatus gameStatus) implements GameEvent {
        public String type() { return "MOVE_MADE"; }
    }

    record GameOver(UUID sessionId, GameStatus gameStatus, SessionStatus sessionStatus) implements GameEvent {
        public String type() { return "GAME_OVER"; }
    }

    record SessionFailed(UUID sessionId, String reason) implements GameEvent {
        public String type() { return "SESSION_FAILED"; }
    }
}
