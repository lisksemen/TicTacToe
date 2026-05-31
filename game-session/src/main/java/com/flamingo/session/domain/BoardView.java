package com.flamingo.session.domain;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Immutable projection of the 3x3 board, handed to {@link com.flamingo.session.domain.strategy.MoveStrategy}
 * so a strategy can inspect <em>both</em> sides' positions — not just the empty cells. This makes
 * the strategy interface forward-compatible with rule-based and minimax strategies without
 * touching the contract again.
 *
 * <p>Built from Engine's wire format ({@code String[][]}) at the orchestrator boundary, so the
 * domain layer never deals with raw strings.
 */
public final class BoardView {

    public static final int SIZE = 3;

    private final Symbol[][] cells;

    public BoardView(Symbol[][] cells) {
        this.cells = deepCopy(cells);
    }

    public static BoardView empty() {
        return new BoardView(new Symbol[SIZE][SIZE]);
    }

    public static BoardView fromStrings(String[][] src) {
        Symbol[][] dst = new Symbol[SIZE][SIZE];
        for (int r = 0; r < SIZE; r++) {
            for (int c = 0; c < SIZE; c++) {
                String v = src[r][c];
                dst[r][c] = (v == null) ? null : Symbol.valueOf(v);
            }
        }
        return new BoardView(dst);
    }

    public Symbol at(int row, int col) { return cells[row][col]; }
    public boolean isEmpty(int row, int col) { return cells[row][col] == null; }
    public int size() { return SIZE; }

    public List<Position> emptyCells() {
        List<Position> out = new ArrayList<>(SIZE * SIZE);
        for (int r = 0; r < SIZE; r++) {
            for (int c = 0; c < SIZE; c++) {
                if (cells[r][c] == null) out.add(new Position(r, c));
            }
        }
        return out;
    }

    public List<Position> cellsOf(Symbol symbol) {
        List<Position> out = new ArrayList<>(SIZE * SIZE);
        for (int r = 0; r < SIZE; r++) {
            for (int c = 0; c < SIZE; c++) {
                if (cells[r][c] == symbol) out.add(new Position(r, c));
            }
        }
        return out;
    }

    private static Symbol[][] deepCopy(Symbol[][] src) {
        Symbol[][] dst = new Symbol[SIZE][SIZE];
        for (int i = 0; i < SIZE; i++) dst[i] = Arrays.copyOf(src[i], SIZE);
        return dst;
    }
}
