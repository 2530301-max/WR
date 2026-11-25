package com.whatremain.runtime.command;

import com.whatremain.kernel.command.GameCommand;

/**
 * Consumes or equips the item located at {@code slotIndex} in the player's inventory.
 */
public record UseInventorySlotCommand(int slotIndex) implements GameCommand {
}
