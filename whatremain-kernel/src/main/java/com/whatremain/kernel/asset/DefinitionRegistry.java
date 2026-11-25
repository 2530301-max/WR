package com.whatremain.kernel.asset;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Optional;

/**
 * Typed catalog of logical game content definitions, decoupled from presentation assets.
 */
public final class DefinitionRegistry<ID, T extends Definition<ID>> {

    private final String registryName;
    private final Map<ID, T> entries = new LinkedHashMap<>();

    public DefinitionRegistry(String registryName) {
        this.registryName = Objects.requireNonNull(registryName, "registryName");
    }

    public void register(T definition) {
        Objects.requireNonNull(definition, "definition");
        ID id = Objects.requireNonNull(definition.id(), "definition.id()");
        if (entries.containsKey(id)) {
            throw new IllegalStateException("Duplicate definition '" + id + "' in registry '" + registryName + "'");
        }
        entries.put(id, definition);
    }

    public Optional<T> find(ID id) {
        return Optional.ofNullable(entries.get(id));
    }

    public T getOrThrow(ID id) {
        T found = entries.get(id);
        if (found == null) {
            throw new NoSuchElementException("Unknown definition '" + id + "' in registry '" + registryName + "'");
        }
        return found;
    }

    public boolean contains(ID id) {
        return entries.containsKey(id);
    }

    public Collection<T> all() {
        return Collections.unmodifiableCollection(entries.values());
    }

    public int size() {
        return entries.size();
    }

    public String registryName() {
        return registryName;
    }
}
