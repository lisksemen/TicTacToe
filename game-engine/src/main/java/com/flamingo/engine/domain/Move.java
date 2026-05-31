package com.flamingo.engine.domain;

import java.time.Instant;

public record Move(Symbol symbol, int row, int col, Instant at) {}
