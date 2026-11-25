package com.whatremain.kernel.asset;

/**
 * Contract for immutable logical game content definitions (terrains, items, archetypes, dialogues).
 */
public interface Definition<ID> {
    ID id();
}
