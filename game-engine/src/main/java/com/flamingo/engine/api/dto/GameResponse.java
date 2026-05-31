package com.flamingo.engine.api.dto;

import com.flamingo.engine.domain.GameStatus;
import com.flamingo.engine.domain.Move;
import com.flamingo.engine.domain.MoveResult;
import com.flamingo.engine.domain.Symbol;

import java.util.List;
import java.util.UUID;

public record GameResponse(
        UUID gameId,
        GameStatus status,
        Symbol nextToMove,
        String[][] board,
        List<MoveDto> history,
        long version
) {
    public static GameResponse from(UUID gameId, MoveResult r) {
        Symbol[][] cells = r.board().cells();
        String[][] flat = new String[3][3];
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                flat[i][j] = cells[i][j] == null ? null : cells[i][j].name();
            }
        }
        List<MoveDto> hist = r.history().stream().map(MoveDto::from).toList();
        return new GameResponse(gameId, r.status(), r.nextToMove(), flat, hist, r.version());
    }

    public record MoveDto(Symbol symbol, int row, int col, String at) {
        static MoveDto from(Move m) {
            return new MoveDto(m.symbol(), m.row(), m.col(), m.at().toString());
        }
    }
}
