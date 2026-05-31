package com.flamingo.session.infrastructure.engine;

/**
 * Subset of Engine's RFC 7807 problem {@code code}s that Session understands and reacts to.
 * Unknown codes degrade to {@link #UNKNOWN}, which the orchestrator treats as a fatal client error.
 */
public enum EngineErrorCode {
    GAME_NOT_FOUND("game-not-found"),
    GAME_ALREADY_EXISTS("game-already-exists"),
    GAME_FINISHED("game-finished"),
    CELL_OCCUPIED("cell-occupied"),
    WRONG_TURN("wrong-turn"),
    OUT_OF_BOUNDS("out-of-bounds"),
    INVALID_REQUEST("invalid-request"),
    UNKNOWN("unknown");

    private final String wire;

    EngineErrorCode(String wire) {
        this.wire = wire;
    }

    public static EngineErrorCode fromWire(String wire) {
        if (wire == null) return UNKNOWN;
        for (EngineErrorCode c : values()) {
            if (c.wire.equals(wire)) return c;
        }
        return UNKNOWN;
    }
}
