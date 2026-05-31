package com.flamingo.engine.domain.exception;

public class CellOccupiedException extends DomainException {
    public CellOccupiedException(int row, int col) {
        super("Cell (" + row + "," + col + ") is already occupied");
    }
}
