package com.whatremain.dialogue.component;

import com.whatremain.kernel.ecs.Component;

import java.util.Objects;

/**
 * Marks an NPC entity as capable of initiating a {@code DialogueTree} upon player interaction.
 */
public final class DialogueSpeakerComponent implements Component {

    private final String speakerName;
    private final String dialogueTreeId;

    public DialogueSpeakerComponent(String speakerName, String dialogueTreeId) {
        this.speakerName = Objects.requireNonNull(speakerName, "speakerName");
        this.dialogueTreeId = Objects.requireNonNull(dialogueTreeId, "dialogueTreeId");
    }

    public String speakerName() {
        return speakerName;
    }

    public String dialogueTreeId() {
        return dialogueTreeId;
    }
}
