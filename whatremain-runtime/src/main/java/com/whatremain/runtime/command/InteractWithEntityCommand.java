package com.whatremain.runtime.command;

import com.whatremain.kernel.command.GameCommand;

/**
 * Orders the player survivor to approach (if out of range) and interact with an NPC or loot container.
 */
public record InteractWithEntityCommand(long targetEntityId) implements GameCommand {
}
