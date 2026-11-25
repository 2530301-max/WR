package com.whatremain.dialogue.component;

import com.whatremain.dialogue.model.DialogueNode;
import com.whatremain.dialogue.model.DialogueTree;
import com.whatremain.kernel.ecs.Component;
import com.whatremain.kernel.ecs.EntityId;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Attached to the player entity to store persistent narrative flags and any active conversation session.
 */
public final class ActiveDialogueComponent implements Component {

    private final Set<String> flags = new LinkedHashSet<>();
    private EntityId speakerId;
    private String speakerName;
    private DialogueTree activeTree;
    private String currentNodeId;

    public void startConversation(EntityId speakerId, String speakerName, DialogueTree tree) {
        this.speakerId = Objects.requireNonNull(speakerId, "speakerId");
        this.speakerName = Objects.requireNonNull(speakerName, "speakerName");
        this.activeTree = Objects.requireNonNull(tree, "tree");
        this.currentNodeId = tree.rootNodeId();
    }

    public void advanceToNode(String nextNodeId) {
        if (nextNodeId == null) {
            endConversation();
        } else if (activeTree != null) {
            activeTree.nodeOrThrow(nextNodeId);
            this.currentNodeId = nextNodeId;
        }
    }

    public void endConversation() {
        this.speakerId = null;
        this.speakerName = null;
        this.activeTree = null;
        this.currentNodeId = null;
    }

    public boolean isInConversation() {
        return activeTree != null && currentNodeId != null && speakerId != null;
    }

    public EntityId speakerId() {
        return speakerId;
    }

    public String speakerName() {
        return speakerName;
    }

    public DialogueTree activeTree() {
        return activeTree;
    }

    public DialogueNode currentNode() {
        return isInConversation() ? activeTree.nodeOrThrow(currentNodeId) : null;
    }

    public void addFlag(String flag) {
        flags.add(Objects.requireNonNull(flag, "flag"));
    }

    public boolean hasFlag(String flag) {
        return flags.contains(flag);
    }

    public Set<String> flags() {
        return Collections.unmodifiableSet(flags);
    }
}
