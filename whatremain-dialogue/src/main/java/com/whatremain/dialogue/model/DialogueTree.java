package com.whatremain.dialogue.model;

import com.whatremain.kernel.asset.Definition;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;

/**
 * Immutable directed graph of {@link DialogueNode}s representing an NPC conversation.
 */
public record DialogueTree(
        String id,
        String rootNodeId,
        Map<String, DialogueNode> nodes
) implements Definition<String> {

    public DialogueTree {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(rootNodeId, "rootNodeId");
        Objects.requireNonNull(nodes, "nodes");
        nodes = Map.copyOf(nodes);
        if (!nodes.containsKey(rootNodeId)) {
            throw new IllegalArgumentException("DialogueTree '" + id + "' missing root node: " + rootNodeId);
        }
    }

    public static DialogueTree ofNodes(String id, String rootNodeId, List<DialogueNode> nodeList) {
        Map<String, DialogueNode> map = new LinkedHashMap<>();
        for (DialogueNode node : nodeList) {
            map.put(node.id(), node);
        }
        return new DialogueTree(id, rootNodeId, map);
    }

    public DialogueNode nodeOrThrow(String nodeId) {
        DialogueNode node = nodes.get(nodeId);
        if (node == null) {
            throw new NoSuchElementException("Unknown node '" + nodeId + "' in dialogue '" + id + "'");
        }
        return node;
    }
}
