package com.whatremain.runtime.command;

import com.whatremain.kernel.command.GameCommand;

/**
 * Requests A* navigation of the player survivor to the target logical world coordinate.
 */
public record MovePlayerToCommand(double targetWorldX, double targetWorldY) implements GameCommand {
}
