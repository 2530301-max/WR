package com.whatremain.dialogue.model;

/**
 * Decoupled read-only evaluation context for branching dialogue checks.
 * Avoids coupling {@code whatremain-dialogue} to {@code inventory} or {@code combat}.
 */
public interface DialogueContext {
    boolean hasFlag(String flag);

    boolean hasItem(String itemId, int minQuantity);

    int stat(String statName);
}
