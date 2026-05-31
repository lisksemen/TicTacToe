package com.flamingo.session.api.dto;

import com.flamingo.session.domain.GameStatus;
import com.flamingo.session.domain.MoveRecord;
import com.flamingo.session.domain.Session;
import com.flamingo.session.domain.SessionStatus;
import com.flamingo.session.domain.Symbol;

import java.util.List;
import java.util.UUID;

/**
 * Session details for {@code GET /sessions/{id}}: status, the move history, and the current 3x3
 * board. The board is <em>derived</em> from the move history (replayed below), not stored — Engine
 * remains the source of truth, and the history is the projection Session keeps for the UI.
 */
public record SessionResponse(
        UUID sessionId,
        SessionStatus sessionStatus,
        GameStatus gameStatus,
        String createdAt,
        String failureReason,
        String[][] board,
        List<MoveDto> moves
) {

    public static SessionResponse from(Session s) {
        Session.View v = s.toView();
        return new SessionResponse(
                v.id(),
                v.status(),
                v.gameStatus(),
                v.createdAt().toString(),
                v.failureReason(),
                renderBoard(v.history()),
                v.history().stream().map(MoveDto::from).toList());
    }

    /** Replays the move history into a 3x3 grid; empty cells stay null. */
    private static String[][] renderBoard(List<MoveRecord> history) {
        String[][] board = new String[3][3];
        for (MoveRecord m : history) {
            board[m.row()][m.col()] = m.symbol().name();
        }
        return board;
    }

    public record MoveDto(int index, Symbol symbol, int row, int col, String at) {
        static MoveDto from(MoveRecord m) {
            return new MoveDto(m.index(), m.symbol(), m.row(), m.col(), m.at().toString());
        }
    }
}
