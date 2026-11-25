package com.whatremain.dialogue.model;

import java.util.List;
import java.util.Objects;

/**
 * Branching player response inside a {@link DialogueNode}.
 * A {@code null} {@code nextNodeId} terminates the conversation.
 */
public record DialogueOption(
        String id,
        String label,
        String nextNodeId,
        DialogueCondition visibilityCondition,
        DialogueCondition availabilityCondition,
        List<DialogueEffect> effects
) {
    public DialogueOption {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(label, "label");
        visibilityCondition = visibilityCondition == null ? DialogueCondition.always() : visibilityCondition;
        availabilityCondition = availabilityCondition == null ? DialogueCondition.always() : availabilityCondition;
        effects = effects == null ? List.of() : List.copyOf(effects);
    }

    public static DialogueOption simple(String id, String label, String nextNodeId, DialogueEffect... effects) {
        return new DialogueOption(id, label, nextNodeId, DialogueCondition.always(), DialogueCondition.always(), List.of(effects));
    }
}
