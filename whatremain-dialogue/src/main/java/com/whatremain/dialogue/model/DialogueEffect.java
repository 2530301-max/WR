package com.whatremain.dialogue.model;

/**
 * Declarative domain effects triggered when choosing a {@link DialogueOption}.
 * Interpreted by the runtime coordinator so {@code whatremain-dialogue} remains pure and decoupled.
 */
public sealed interface DialogueEffect {

    record SetFlagEffect(String flag) implements DialogueEffect {
    }

    record GrantItemEffect(String itemId, int quantity) implements DialogueEffect {
    }

    record ConsumeItemEffect(String itemId, int quantity) implements DialogueEffect {
    }

    record GrantXpEffect(int amount) implements DialogueEffect {
    }

    record ModifyCorruptionEffect(int delta) implements DialogueEffect {
    }

    record HealPlayerEffect(int amount) implements DialogueEffect {
    }
}
