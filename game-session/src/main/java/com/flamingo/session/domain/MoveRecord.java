package com.flamingo.session.domain;

import java.time.Instant;

public record MoveRecord(int index, Symbol symbol, int row, int col, Instant at) {}
