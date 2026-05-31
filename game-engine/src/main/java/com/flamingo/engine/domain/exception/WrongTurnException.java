package com.flamingo.engine.domain.exception;

import com.flamingo.engine.domain.Symbol;

public class WrongTurnException extends DomainException {
    public WrongTurnException(Symbol attempted, Symbol expected) {
        super("It is " + expected + "'s turn, but " + attempted + " tried to move");
    }
}
