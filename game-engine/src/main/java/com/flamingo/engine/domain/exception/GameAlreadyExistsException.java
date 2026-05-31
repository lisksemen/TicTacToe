package com.flamingo.engine.domain.exception;

import java.util.UUID;

public class GameAlreadyExistsException extends DomainException {
    public GameAlreadyExistsException(UUID id) {
        super("Game already exists: " + id);
    }
}
