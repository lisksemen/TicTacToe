package com.flamingo.engine.domain.exception;

import com.flamingo.engine.domain.GameStatus;

import java.util.UUID;

public class GameAlreadyFinishedException extends DomainException {
    public GameAlreadyFinishedException(UUID id, GameStatus status) {
        super("Game " + id + " is already finished with status " + status);
    }
}
