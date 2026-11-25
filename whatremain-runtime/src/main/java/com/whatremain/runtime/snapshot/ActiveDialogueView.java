package com.whatremain.runtime.snapshot;

import java.util.List;

/**
 * Immutable read-model for an active NPC dialogue box (null in {@link PlayerHudView} when inactive).
 */
public record ActiveDialogueView(
        long speakerEntityId,
        String speakerName,
        String text,
        List<DialogueOptionView> options
) {
    public ActiveDialogueView {
        options = options == null ? List.of() : List.copyOf(options);
    }
}
