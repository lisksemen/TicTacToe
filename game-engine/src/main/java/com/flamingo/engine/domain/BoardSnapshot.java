package com.flamingo.engine.domain;

import java.util.Arrays;

public record BoardSnapshot(Symbol[][] cells) {
    public BoardSnapshot {
        cells = deepCopy(cells);
    }

    public Symbol[][] cells() {
        return deepCopy(cells);
    }

    private static Symbol[][] deepCopy(Symbol[][] src) {
        Symbol[][] dst = new Symbol[3][3];
        for (int i = 0; i < 3; i++) {
            dst[i] = Arrays.copyOf(src[i], 3);
        }
        return dst;
    }
}
