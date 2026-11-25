package com.whatremain.runtime.snapshot;

/**
 * Immutable read-model for a player response option inside an active dialogue.
 */
public record DialogueOptionView(
        String optionId,
        String label,
        boolean available
) {
}
