package com.flamingo.engine.domain;

import com.flamingo.engine.domain.exception.CellOccupiedException;
import com.flamingo.engine.domain.exception.GameAlreadyFinishedException;
import com.flamingo.engine.domain.exception.OutOfBoundsException;
import com.flamingo.engine.domain.exception.WrongTurnException;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Rich aggregate. Self-validating. No public setters → impossible to reach an invalid state.
 */
public final class Game {

    private static final int SIZE = 3;

    private final UUID id;
    private final Symbol[][] board = new Symbol[SIZE][SIZE];
    private final List<Move> history = new ArrayList<>();
    private final Clock clock;

    private Symbol nextToMove = Symbol.X;
    private GameStatus status = GameStatus.IN_PROGRESS;
    private long version = 0L;

    public Game(UUID id) {
        this(id, Clock.systemUTC());
    }

    public Game(UUID id, Clock clock) {
        this.id = id;
        this.clock = clock;
    }

    public MoveResult applyMove(Symbol symbol, int row, int col) {
        if (status.isTerminal()) {
            throw new GameAlreadyFinishedException(id, status);
        }
        if (row < 0 || row >= SIZE || col < 0 || col >= SIZE) {
            throw new OutOfBoundsException(row, col);
        }
        if (symbol != nextToMove) {
            throw new WrongTurnException(symbol, nextToMove);
        }
        if (board[row][col] != null) {
            throw new CellOccupiedException(row, col);
        }

        board[row][col] = symbol;
        history.add(new Move(symbol, row, col, Instant.now(clock)));
        status = recomputeStatus();
        if (!status.isTerminal()) {
            nextToMove = nextToMove.opposite();
        }
        version++;
        return snapshot();
    }

    public MoveResult snapshot() {
        return new MoveResult(status, nextToMove, new BoardSnapshot(board), List.copyOf(history), version);
    }

    public UUID id() { return id; }
    public GameStatus status() { return status; }
    public Symbol nextToMove() { return nextToMove; }
    public long version() { return version; }
    public List<Move> history() { return Collections.unmodifiableList(history); }

    private GameStatus recomputeStatus() {
        // Rows, columns, diagonals — 8 lines total.
        for (int i = 0; i < SIZE; i++) {
            Symbol row = lineWinner(board[i][0], board[i][1], board[i][2]);
            if (row != null) return row == Symbol.X ? GameStatus.X_WON : GameStatus.O_WON;
            Symbol col = lineWinner(board[0][i], board[1][i], board[2][i]);
            if (col != null) return col == Symbol.X ? GameStatus.X_WON : GameStatus.O_WON;
        }
        Symbol diag1 = lineWinner(board[0][0], board[1][1], board[2][2]);
        if (diag1 != null) return diag1 == Symbol.X ? GameStatus.X_WON : GameStatus.O_WON;
        Symbol diag2 = lineWinner(board[0][2], board[1][1], board[2][0]);
        if (diag2 != null) return diag2 == Symbol.X ? GameStatus.X_WON : GameStatus.O_WON;

        return history.size() == SIZE * SIZE ? GameStatus.DRAW : GameStatus.IN_PROGRESS;
    }

    private static Symbol lineWinner(Symbol a, Symbol b, Symbol c) {
        return (a != null && a == b && b == c) ? a : null;
    }
}
