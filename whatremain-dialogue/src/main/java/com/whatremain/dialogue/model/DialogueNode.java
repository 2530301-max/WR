package com.whatremain.dialogue.model;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Single NPC speech node within a {@link DialogueTree}.
 */
public record DialogueNode(
        String id,
        String text,
        List<DialogueOption> options
) {
    public DialogueNode {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(text, "text");
        options = List.copyOf(Objects.requireNonNull(options, "options"));
    }

    public Optional<DialogueOption> findOption(String optionId) {
        return options.stream().filter(o -> o.id().equals(optionId)).findFirst();
    }
}
