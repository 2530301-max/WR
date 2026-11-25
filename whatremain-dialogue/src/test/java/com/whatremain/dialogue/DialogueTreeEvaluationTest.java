package com.whatremain.dialogue;

import com.whatremain.dialogue.component.ActiveDialogueComponent;
import com.whatremain.dialogue.model.DialogueCondition;
import com.whatremain.dialogue.model.DialogueContext;
import com.whatremain.dialogue.model.DialogueEffect.GrantXpEffect;
import com.whatremain.dialogue.model.DialogueNode;
import com.whatremain.dialogue.model.DialogueOption;
import com.whatremain.dialogue.model.DialogueTree;
import com.whatremain.kernel.ecs.EntityId;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

public class DialogueTreeEvaluationTest {

    @Test
    public void conditionsEvaluateAgainstDecoupledDialogueContextAndAdvanceNodes() {
        DialogueOption gatedOption = new DialogueOption(
                "give_key",
                "Use Vault Key",
                "unlocked",
                DialogueCondition.missingFlag("door_opened"),
                DialogueCondition.requiresItem("vault_key", 1).and(DialogueCondition.minStat("level", 2)),
                List.of(new GrantXpEffect(50))
        );
        DialogueNode start = new DialogueNode("start", "The sealed gate hums.", List.of(gatedOption));
        DialogueNode unlocked = new DialogueNode(
                "unlocked",
                "The mechanism yields.",
                List.of(DialogueOption.simple("exit", "Step through", null))
        );
        DialogueTree tree = DialogueTree.ofNodes("gate_dlg", "start", List.of(start, unlocked));

        DialogueContext lackingKey = stubContext(Set.of(), false, 2);
        assertTrue(gatedOption.visibilityCondition().isMet(lackingKey));
        assertFalse(gatedOption.availabilityCondition().isMet(lackingKey));

        DialogueContext qualified = stubContext(Set.of(), true, 2);
        assertTrue(gatedOption.availabilityCondition().isMet(qualified));

        ActiveDialogueComponent state = new ActiveDialogueComponent();
        state.startConversation(new EntityId(9), "Gatekeeper", tree);
        assertTrue(state.isInConversation());
        assertEquals("start", state.currentNode().id());

        state.advanceToNode("unlocked");
        assertEquals("unlocked", state.currentNode().id());

        state.advanceToNode(null);
        assertFalse(state.isInConversation());
    }

    private static DialogueContext stubContext(Set<String> flags, boolean hasKey, int level) {
        return new DialogueContext() {
            @Override
            public boolean hasFlag(String flag) {
                return flags.contains(flag);
            }

            @Override
            public boolean hasItem(String itemId, int minQuantity) {
                return "vault_key".equals(itemId) && hasKey && minQuantity <= 1;
            }

            @Override
            public int stat(String statName) {
                return "level".equals(statName) ? level : 0;
            }
        };
    }
}
