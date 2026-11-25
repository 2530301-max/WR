package com.whatremain.kernel.ecs;

import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Lightweight typed Entity-Component container.
 * Uses deterministic insertion order ({@link LinkedHashSet} / {@link LinkedHashMap}) so
 * headless simulation ticks and tests are 100% reproducible.
 */
public final class EntityWorld {

    private long nextId = 1L;
    private final Set<EntityId> aliveEntities = new LinkedHashSet<>();
    private final Map<Class<? extends Component>, Map<EntityId, Component>> stores = new HashMap<>();

    public EntityId createEntity() {
        EntityId id = new EntityId(nextId++);
        aliveEntities.add(id);
        return id;
    }

    public boolean destroyEntity(EntityId entityId) {
        Objects.requireNonNull(entityId, "entityId");
        boolean removed = aliveEntities.remove(entityId);
        if (removed) {
            for (Map<EntityId, Component> store : stores.values()) {
                store.remove(entityId);
            }
        }
        return removed;
    }

    public boolean exists(EntityId entityId) {
        return aliveEntities.contains(entityId);
    }

    public int entityCount() {
        return aliveEntities.size();
    }

    public Set<EntityId> allEntities() {
        return Collections.unmodifiableSet(new LinkedHashSet<>(aliveEntities));
    }

    public <C extends Component> void addComponent(EntityId entityId, C component) {
        Objects.requireNonNull(entityId, "entityId");
        Objects.requireNonNull(component, "component");
        if (!aliveEntities.contains(entityId)) {
            throw new IllegalStateException("Cannot attach component to non-existent entity: " + entityId);
        }
        stores.computeIfAbsent(component.getClass(), k -> new LinkedHashMap<>())
                .put(entityId, component);
    }

    public <C extends Component> Optional<C> getComponent(EntityId entityId, Class<C> type) {
        Objects.requireNonNull(entityId, "entityId");
        Objects.requireNonNull(type, "type");
        Map<EntityId, Component> store = stores.get(type);
        if (store == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(type.cast(store.get(entityId)));
    }

    public <C extends Component> C requireComponent(EntityId entityId, Class<C> type) {
        return getComponent(entityId, type).orElseThrow(() ->
                new NoSuchElementException("Entity " + entityId + " missing required component " + type.getSimpleName()));
    }

    public boolean hasComponent(EntityId entityId, Class<? extends Component> type) {
        Map<EntityId, Component> store = stores.get(type);
        return store != null && store.containsKey(entityId);
    }

    public <C extends Component> Optional<C> removeComponent(EntityId entityId, Class<C> type) {
        Map<EntityId, Component> store = stores.get(type);
        if (store == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(type.cast(store.remove(entityId)));
    }

    @SafeVarargs
    public final List<EntityId> entitiesWith(Class<? extends Component>... componentTypes) {
        if (componentTypes.length == 0) {
            return List.copyOf(aliveEntities);
        }
        Class<? extends Component> anchorType = componentTypes[0];
        Map<EntityId, Component> anchorStore = stores.get(anchorType);
        if (anchorStore == null || anchorStore.isEmpty()) {
            return List.of();
        }
        for (int i = 1; i < componentTypes.length; i++) {
            Map<EntityId, Component> candidate = stores.get(componentTypes[i]);
            if (candidate == null || candidate.isEmpty()) {
                return List.of();
            }
            if (candidate.size() < anchorStore.size()) {
                anchorStore = candidate;
            }
        }
        Set<EntityId> matches = new LinkedHashSet<>();
        outer:
        for (EntityId entityId : anchorStore.keySet()) {
            if (!aliveEntities.contains(entityId)) {
                continue;
            }
            for (Class<? extends Component> required : componentTypes) {
                if (!hasComponent(entityId, required)) {
                    continue outer;
                }
            }
            matches.add(entityId);
        }
        return List.copyOf(matches);
    }
}
