package com.flamingo.engine.domain.exception;

public class OutOfBoundsException extends DomainException {
    public OutOfBoundsException(int row, int col) {
        super("Move (" + row + "," + col + ") is out of bounds [0..2]");
    }
}
