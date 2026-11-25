package com.whatremain.runtime.command;

import com.whatremain.kernel.command.GameCommand;

/**
 * Orders the player survivor to approach (if out of range) and attack a target entity.
 */
public record AttackTargetCommand(long targetEntityId) implements GameCommand {
}
