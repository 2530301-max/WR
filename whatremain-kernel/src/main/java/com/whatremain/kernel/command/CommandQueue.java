package com.whatremain.kernel.command;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * FIFO queue and typed dispatcher for inbound {@link GameCommand} instances.
 */
public final class CommandQueue {

    private final Deque<GameCommand> pending = new ArrayDeque<>();
    private final Map<Class<? extends GameCommand>, Consumer<GameCommand>> handlers = new HashMap<>();

    public void enqueue(GameCommand command) {
        Objects.requireNonNull(command, "command");
        pending.addLast(command);
    }

    @SuppressWarnings("unchecked")
    public <C extends GameCommand> void registerHandler(Class<C> commandType, Consumer<C> handler) {
        Objects.requireNonNull(commandType, "commandType");
        Objects.requireNonNull(handler, "handler");
        handlers.put(commandType, cmd -> handler.accept((C) cmd));
    }

    public List<GameCommand> drainAll() {
        if (pending.isEmpty()) {
            return List.of();
        }
        List<GameCommand> drained = new ArrayList<>(pending);
        pending.clear();
        return List.copyOf(drained);
    }

    public int processAll() {
        int processed = 0;
        while (!pending.isEmpty()) {
            GameCommand cmd = pending.removeFirst();
            Consumer<GameCommand> handler = handlers.get(cmd.getClass());
            if (handler != null) {
                handler.accept(cmd);
                processed++;
            }
        }
        return processed;
    }

    public int size() {
        return pending.size();
    }

    public boolean isEmpty() {
        return pending.isEmpty();
    }
}
