package com.whatremain.javafx.input;

import com.whatremain.javafx.iso.Camera2D;
import com.whatremain.javafx.iso.IsometricProjection;
import com.whatremain.javafx.iso.WorldPoint;
import com.whatremain.kernel.command.GameCommand;
import com.whatremain.runtime.command.AttackTargetCommand;
import com.whatremain.runtime.command.ChooseDialogueOptionCommand;
import com.whatremain.runtime.command.InteractWithEntityCommand;
import com.whatremain.runtime.command.MovePlayerDirectionCommand;
import com.whatremain.runtime.command.MovePlayerToCommand;
import com.whatremain.runtime.command.UseInventorySlotCommand;
import com.whatremain.runtime.snapshot.ActiveDialogueView;
import com.whatremain.runtime.snapshot.DialogueOptionView;
import com.whatremain.runtime.snapshot.EntityKind;
import com.whatremain.runtime.snapshot.EntityView;
import com.whatremain.runtime.snapshot.ItemSlotView;
import com.whatremain.runtime.snapshot.WorldSnapshot;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Pure screen/keyboard-to-{@link GameCommand} translator with zero {@code javafx.*} imports.
 * Ensures input decision rules (entity targeting vs ground navigation, isometric WASD vectors,
 * and contextual hotkeys) are completely decoupled from JavaFX event types and unit-testable.
 */
public final class InputTranslator {

    /**
     * Translates a primary (left) click on the world canvas into a domain {@link GameCommand}.
     *
     * <ul>
     *   <li>Blocked while a modal branching dialogue is active.</li>
     *   <li>Clicking a live {@code ENEMY} issues {@link AttackTargetCommand}.</li>
     *   <li>Clicking a live {@code NPC} or {@code LOOT} issues {@link InteractWithEntityCommand}.</li>
     *   <li>Clicking empty terrain issues {@link MovePlayerToCommand} at the elevation-picked world point.</li>
     * </ul>
     */
    public Optional<GameCommand> translatePrimaryWorldClick(
            double screenX,
            double screenY,
            Camera2D camera,
            WorldSnapshot snapshot) {
        Objects.requireNonNull(camera, "camera");
        if (snapshot == null) {
            return Optional.empty();
        }
        if (snapshot.playerHud() != null && snapshot.playerHud().activeDialogue() != null) {
            return Optional.empty();
        }

        Optional<EntityView> hitEntity = IsometricProjection.pickEntity(
                screenX, screenY, snapshot.entities(), camera);
        if (hitEntity.isPresent()) {
            EntityView entity = hitEntity.get();
            if (entity.kind() == EntityKind.ENEMY) {
                return Optional.of(new AttackTargetCommand(entity.id()));
            }
            if (entity.kind() == EntityKind.NPC || entity.kind() == EntityKind.LOOT) {
                return Optional.of(new InteractWithEntityCommand(entity.id()));
            }
        }

        WorldPoint target = IsometricProjection.pickWorldPoint(screenX, screenY, snapshot.tiles(), camera);
        return Optional.of(new MovePlayerToCommand(target.worldX(), target.worldY()));
    }

    /**
     * Translates orthogonal screen-aligned directional keys (WASD / Arrow keys) into an isometric
     * normalized world-space movement vector {@link MovePlayerDirectionCommand}.
     *
     * <p>Mapping:
     * <ul>
     *   <li>Up (W): (-1, -1) normalized (visual North)</li>
     *   <li>Down (S): (+1, +1) normalized (visual South)</li>
     *   <li>Right (D): (+1, -1) normalized (visual East)</li>
     *   <li>Left (A): (-1, +1) normalized (visual West)</li>
     * </ul>
     */
    public Optional<GameCommand> translateDirectionalInput(
            boolean up,
            boolean down,
            boolean left,
            boolean right,
            WorldSnapshot snapshot) {
        if (snapshot != null && snapshot.playerHud() != null && snapshot.playerHud().activeDialogue() != null) {
            return Optional.empty();
        }

        double kx = (right ? 1.0 : 0.0) - (left ? 1.0 : 0.0);
        double ky = (down ? 1.0 : 0.0) - (up ? 1.0 : 0.0);
        if (kx == 0.0 && ky == 0.0) {
            return Optional.empty();
        }

        double rawWorldX = kx + ky;
        double rawWorldY = -kx + ky;
        double length = Math.hypot(rawWorldX, rawWorldY);
        if (length < 1e-9) {
            return Optional.empty();
        }
        return Optional.of(new MovePlayerDirectionCommand(rawWorldX / length, rawWorldY / length));
    }

    /**
     * Translates a keyboard/gamepad contextual {@code INTERACT_CONFIRM} press into an interaction
     * with the closest alive {@code NPC}, {@code LOOT}, or {@code ENEMY} within range of the player.
     */
    public Optional<GameCommand> translateContextInteractOrAttack(WorldSnapshot snapshot) {
        if (snapshot == null || snapshot.entities() == null) {
            return Optional.empty();
        }
        if (snapshot.playerHud() != null && snapshot.playerHud().activeDialogue() != null) {
            return translateNumberShortcut(0, snapshot);
        }

        EntityView player = null;
        for (EntityView entity : snapshot.entities()) {
            if (entity.kind() == EntityKind.PLAYER) {
                player = entity;
                break;
            }
        }
        if (player == null) {
            return Optional.empty();
        }

        EntityView closest = null;
        double closestDist = 4.5;
        for (EntityView entity : snapshot.entities()) {
            if (!entity.alive() || entity.kind() == EntityKind.PLAYER || entity.kind() == EntityKind.PROP) {
                continue;
            }
            double dist = Math.hypot(entity.worldX() - player.worldX(), entity.worldY() - player.worldY());
            if (dist <= closestDist) {
                closestDist = dist;
                closest = entity;
            }
        }
        if (closest == null) {
            return Optional.empty();
        }
        if (closest.kind() == EntityKind.ENEMY) {
            return Optional.of(new AttackTargetCommand(closest.id()));
        }
        if (closest.kind() == EntityKind.NPC || closest.kind() == EntityKind.LOOT) {
            return Optional.of(new InteractWithEntityCommand(closest.id()));
        }
        return Optional.empty();
    }

    /**
     * Translates number hotkeys (1..9, passed as zero-based index 0..8):
     * selects an available dialogue option when dialogue is open, otherwise uses the quick-belt item slot.
     */
    public Optional<GameCommand> translateNumberShortcut(int zeroBasedIndex, WorldSnapshot snapshot) {
        if (zeroBasedIndex < 0 || snapshot == null || snapshot.playerHud() == null) {
            return Optional.empty();
        }

        ActiveDialogueView dialogue = snapshot.playerHud().activeDialogue();
        if (dialogue != null) {
            List<DialogueOptionView> options = dialogue.options();
            if (options != null && zeroBasedIndex < options.size()) {
                DialogueOptionView option = options.get(zeroBasedIndex);
                if (option.available()) {
                    return Optional.of(new ChooseDialogueOptionCommand(option.optionId()));
                }
            }
            return Optional.empty();
        }

        List<ItemSlotView> inventory = snapshot.playerHud().inventory();
        if (inventory != null) {
            for (ItemSlotView slot : inventory) {
                if (slot.slotIndex() == zeroBasedIndex && slot.usable() && slot.quantity() > 0) {
                    return Optional.of(new UseInventorySlotCommand(slot.slotIndex()));
                }
            }
        }
        return Optional.empty();
    }
}
