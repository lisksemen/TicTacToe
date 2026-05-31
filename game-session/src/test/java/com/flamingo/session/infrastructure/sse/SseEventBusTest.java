package com.flamingo.session.infrastructure.sse;

import com.flamingo.session.domain.GameStatus;
import com.flamingo.session.domain.Symbol;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Same-package test so it can read the package-private {@code subscriberCount} seam and assert the
 * registration / cleanup that the class Javadoc promises (the emitter-leak prevention). The wire-level
 * fan-out and ordering are covered by the {@code @SpringBootTest} SSE flow.
 */
class SseEventBusTest {

    private final SseEventBus bus = new SseEventBus();

    @Test
    void subscribe_registersExactlyOneEmitter() {
        UUID id = UUID.randomUUID();
        bus.subscribe(id);
        assertThat(bus.subscriberCount(id)).isEqualTo(1);
    }

    @Test
    void publishToUnknownSession_isANoOp() {
        assertThatCode(() -> bus.publish(UUID.randomUUID(), new GameEvent.SessionStarted(UUID.randomUUID())))
                .doesNotThrowAnyException();
    }

    @Test
    void publishToSubscribedSession_deliversWithoutDroppingTheEmitter() {
        UUID id = UUID.randomUUID();
        bus.subscribe(id);
        bus.publish(id, new GameEvent.MoveMade(id, 0, Symbol.X, 0, 0, new String[3][3], GameStatus.IN_PROGRESS));
        assertThat(bus.subscriberCount(id)).isEqualTo(1);
    }

    @Test
    void complete_clearsSubscribers_soEmittersDoNotLeak() {
        UUID id = UUID.randomUUID();
        bus.subscribe(id);
        bus.subscribe(id);
        assertThat(bus.subscriberCount(id)).isEqualTo(2);

        bus.complete(id);

        assertThat(bus.subscriberCount(id)).isZero();
    }
}
