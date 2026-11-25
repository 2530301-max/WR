package com.whatremain.runtime.command;

import com.whatremain.kernel.command.GameCommand;

/**
 * Applies direct continuous movement input (e.g. WASD vector in logical world coordinates).
 */
public record MovePlayerDirectionCommand(double dx, double dy) implements GameCommand {
}
