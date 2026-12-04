package com.whatremain.runtime.command;

import com.whatremain.kernel.command.GameCommand;

/**
 * Triggers the active player class's signature starting ability (subject to stamina and cooldown).
 */
public record UseClassAbilityCommand() implements GameCommand {
}
