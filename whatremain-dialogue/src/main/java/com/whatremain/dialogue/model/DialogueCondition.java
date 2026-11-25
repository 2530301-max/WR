package com.whatremain.dialogue.model;

import java.util.Objects;

/**
 * Composable predicate controlling option visibility or availability in a {@link DialogueTree}.
 */
@FunctionalInterface
public interface DialogueCondition {

    boolean isMet(DialogueContext context);

    static DialogueCondition always() {
        return ctx -> true;
    }

    static DialogueCondition requiresFlag(String flag) {
        Objects.requireNonNull(flag, "flag");
        return ctx -> ctx.hasFlag(flag);
    }

    static DialogueCondition missingFlag(String flag) {
        Objects.requireNonNull(flag, "flag");
        return ctx -> !ctx.hasFlag(flag);
    }

    static DialogueCondition requiresItem(String itemId, int minQuantity) {
        Objects.requireNonNull(itemId, "itemId");
        return ctx -> ctx.hasItem(itemId, minQuantity);
    }

    static DialogueCondition minStat(String statName, int minimum) {
        Objects.requireNonNull(statName, "statName");
        return ctx -> ctx.stat(statName) >= minimum;
    }

    default DialogueCondition and(DialogueCondition other) {
        Objects.requireNonNull(other, "other");
        return ctx -> this.isMet(ctx) && other.isMet(ctx);
    }
}
