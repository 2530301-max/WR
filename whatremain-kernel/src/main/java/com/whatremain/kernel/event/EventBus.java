package com.whatremain.kernel.event;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Synchronous in-domain event bus paired with a bounded outbound buffer so external
 * presentation adapters or headless tests can drain events emitted since the last frame.
 */
public final class EventBus {

    private static final int DEFAULT_MAX_OUTBOUND = 4096;

    private final int maxOutbound;
    private final Map<Class<? extends GameEvent>, List<Consumer<GameEvent>>> subscribers = new HashMap<>();
    private final Deque<GameEvent> outboundBuffer = new ArrayDeque<>();

    public EventBus() {
        this(DEFAULT_MAX_OUTBOUND);
    }

    public EventBus(int maxOutbound) {
        if (maxOutbound <= 0) {
            throw new IllegalArgumentException("maxOutbound must be positive");
        }
        this.maxOutbound = maxOutbound;
    }

    @SuppressWarnings("unchecked")
    public <E extends GameEvent> void subscribe(Class<E> eventType, Consumer<E> listener) {
        Objects.requireNonNull(eventType, "eventType");
        Objects.requireNonNull(listener, "listener");
        subscribers.computeIfAbsent(eventType, k -> new ArrayList<>())
                .add(evt -> listener.accept((E) evt));
    }

    public void publish(GameEvent event) {
        Objects.requireNonNull(event, "event");
        if (outboundBuffer.size() >= maxOutbound) {
            outboundBuffer.removeFirst();
        }
        outboundBuffer.addLast(event);

        List<Consumer<GameEvent>> exact = subscribers.get(event.getClass());
        if (exact != null) {
            for (Consumer<GameEvent> listener : List.copyOf(exact)) {
                listener.accept(event);
            }
        }
        if (event.getClass() != GameEvent.class) {
            List<Consumer<GameEvent>> wildcard = subscribers.get(GameEvent.class);
            if (wildcard != null) {
                for (Consumer<GameEvent> listener : List.copyOf(wildcard)) {
                    listener.accept(event);
                }
            }
        }
    }

    public List<GameEvent> drainOutbound() {
        if (outboundBuffer.isEmpty()) {
            return List.of();
        }
        List<GameEvent> drained = new ArrayList<>(outboundBuffer);
        outboundBuffer.clear();
        return List.copyOf(drained);
    }

    public int pendingOutboundCount() {
        return outboundBuffer.size();
    }
}
