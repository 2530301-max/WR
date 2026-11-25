package com.whatremain.runtime.command;

import com.whatremain.kernel.command.GameCommand;

/**
 * Selects a response option inside the player's active dialogue conversation.
 */
public record ChooseDialogueOptionCommand(String optionId) implements GameCommand {
}
