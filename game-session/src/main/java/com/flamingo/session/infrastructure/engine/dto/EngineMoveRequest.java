package com.flamingo.session.infrastructure.engine.dto;

import com.flamingo.session.domain.Symbol;

public record EngineMoveRequest(Symbol symbol, int row, int col) {}
