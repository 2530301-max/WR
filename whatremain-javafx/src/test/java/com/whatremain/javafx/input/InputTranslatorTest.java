package com.whatremain.javafx.input;

import com.whatremain.javafx.iso.Camera2D;
import com.whatremain.javafx.iso.IsometricProjection;
import com.whatremain.javafx.iso.ScreenPoint;
import com.whatremain.kernel.command.GameCommand;
import com.whatremain.runtime.command.AttackTargetCommand;
import com.whatremain.runtime.command.ChooseDialogueOptionCommand;
import com.whatremain.runtime.command.InteractWithEntityCommand;
import com.whatremain.runtime.command.MovePlayerDirectionCommand;
import com.whatremain.runtime.command.MovePlayerToCommand;
import com.whatremain.runtime.command.UseInventorySlotCommand;
import com.whatremain.runtime.snapshot.ActionState;
import com.whatremain.runtime.snapshot.ActiveDialogueView;
import com.whatremain.runtime.snapshot.DialogueOptionView;
import com.whatremain.runtime.snapshot.EntityKind;
import com.whatremain.runtime.snapshot.EntityView;
import com.whatremain.runtime.snapshot.FacingDirection;
import com.whatremain.runtime.snapshot.ItemSlotView;
import com.whatremain.runtime.snapshot.PlayerHudView;
import com.whatremain.runtime.snapshot.TileView;
import com.whatremain.runtime.snapshot.WorldSnapshot;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

class InputTranslatorTest {

    private final InputTranslator translator = new InputTranslator();

    @Test
    void primaryClickIssuesAttackInteractOrMoveDependingOnTarget() {
        Camera2D camera = new Camera2D(800.0, 600.0);
        camera.centerOnWorld(5.0, 5.0, 0.0);

        EntityView enemy = new EntityView(
                10L, "ghoul", "Ash Ghoul", EntityKind.ENEMY,
                6.5, 5.5, 0.0, FacingDirection.W, ActionState.IDLE, 30, 30, true);
        EntityView npc = new EntityView(
                20L, "chronicler", "Chronicler", EntityKind.NPC,
                3.5, 5.5, 0.0, FacingDirection.E, ActionState.IDLE, 100, 100, true);
        List<TileView> tiles = List.of(
                new TileView(2, 2, 0, "ash_wasteland", true, false),
                new TileView(6, 5, 0, "ash_wasteland", true, false),
                new TileView(3, 5, 0, "ash_wasteland", true, false));
        PlayerHudView hud = new PlayerHudView(
                1L, 100, 100, 80, 100, 10, 100, 1, 0, List.of(), null);
        WorldSnapshot snapshot = new WorldSnapshot(1L, 10, 10, tiles, List.of(enemy, npc), hud);

        // Click on enemy body -> AttackTargetCommand
        ScreenPoint enemyFoot = IsometricProjection.worldToScreen(6.5, 5.5, 0.0, camera);
        GameCommand enemyCmd = translator.translatePrimaryWorldClick(
                enemyFoot.x(), enemyFoot.y() - 20.0, camera, snapshot).orElseThrow();
        AttackTargetCommand attack = assertInstanceOf(AttackTargetCommand.class, enemyCmd);
        assertEquals(10L, attack.targetEntityId());

        // Click on NPC body -> InteractWithEntityCommand
        ScreenPoint npcFoot = IsometricProjection.worldToScreen(3.5, 5.5, 0.0, camera);
        GameCommand npcCmd = translator.translatePrimaryWorldClick(
                npcFoot.x(), npcFoot.y() - 20.0, camera, snapshot).orElseThrow();
        InteractWithEntityCommand interact = assertInstanceOf(InteractWithEntityCommand.class, npcCmd);
        assertEquals(20L, interact.targetEntityId());

        // Click on empty ground tile (2, 2) -> MovePlayerToCommand
        ScreenPoint groundCenter = IsometricProjection.tileCenterToScreen(2, 2, 0.0, camera);
        GameCommand moveCmd = translator.translatePrimaryWorldClick(
                groundCenter.x(), groundCenter.y(), camera, snapshot).orElseThrow();
        MovePlayerToCommand move = assertInstanceOf(MovePlayerToCommand.class, moveCmd);
        assertEquals(2.5, move.targetWorldX(), 1e-4);
        assertEquals(2.5, move.targetWorldY(), 1e-4);
    }

    @Test
    void directionalInputMapsOrthogonalScreenKeysToIsometricWorldVectors() {
        double invSqrt2 = 1.0 / Math.sqrt(2.0);

        // W (Up) -> visual North (-X, -Y), projecting to isoX = 0, isoY < 0
        MovePlayerDirectionCommand up = assertInstanceOf(
                MovePlayerDirectionCommand.class,
                translator.translateDirectionalInput(true, false, false, false, null).orElseThrow());
        assertEquals(-invSqrt2, up.dx(), 1e-6);
        assertEquals(-invSqrt2, up.dy(), 1e-6);
        ScreenPoint upIso = IsometricProjection.worldToIso(up.dx(), up.dy(), 0.0);
        assertEquals(0.0, upIso.x(), 1e-6);
        assertTrue(upIso.y() < 0.0);

        // D (Right) -> visual East (+X, -Y), projecting to isoX > 0, isoY = 0
        MovePlayerDirectionCommand right = assertInstanceOf(
                MovePlayerDirectionCommand.class,
                translator.translateDirectionalInput(false, false, false, true, null).orElseThrow());
        ScreenPoint rightIso = IsometricProjection.worldToIso(right.dx(), right.dy(), 0.0);
        assertTrue(rightIso.x() > 0.0);
        assertEquals(0.0, rightIso.y(), 1e-6);

        // W + D (Up-Right) -> -Y axis (0, -1)
        MovePlayerDirectionCommand upRight = assertInstanceOf(
                MovePlayerDirectionCommand.class,
                translator.translateDirectionalInput(true, false, false, true, null).orElseThrow());
        assertEquals(0.0, upRight.dx(), 1e-6);
        assertEquals(-1.0, upRight.dy(), 1e-6);

        // S + D (Down-Right) -> +X axis (1, 0)
        MovePlayerDirectionCommand downRight = assertInstanceOf(
                MovePlayerDirectionCommand.class,
                translator.translateDirectionalInput(false, true, false, true, null).orElseThrow());
        assertEquals(1.0, downRight.dx(), 1e-6);
        assertEquals(0.0, downRight.dy(), 1e-6);
    }

    @Test
    void numberShortcutSwitchesBetweenInventorySlotAndActiveDialogueOption() {
        List<ItemSlotView> items = List.of(
                new ItemSlotView(0, "bandage", "Ashen Bandage", 2, true));
        PlayerHudView explorationHud = new PlayerHudView(
                1L, 80, 100, 90, 100, 5, 100, 1, 0, items, null);
        WorldSnapshot explorationSnap = new WorldSnapshot(1L, 8, 8, List.of(), List.of(), explorationHud);

        UseInventorySlotCommand useSlot = assertInstanceOf(
                UseInventorySlotCommand.class,
                translator.translateNumberShortcut(0, explorationSnap).orElseThrow());
        assertEquals(0, useSlot.slotIndex());

        ActiveDialogueView dialogue = new ActiveDialogueView(
                20L, "Chronicler", "What seeks the wanderer?",
                List.of(
                        new DialogueOptionView("ask_ruins", "Ask about the ruins", true),
                        new DialogueOptionView("locked_lore", "[Lore 5] Decipher seal", false)));
        PlayerHudView dialogueHud = new PlayerHudView(
                1L, 80, 100, 90, 100, 5, 100, 1, 0, items, dialogue);
        WorldSnapshot dialogueSnap = new WorldSnapshot(2L, 8, 8, List.of(), List.of(), dialogueHud);

        ChooseDialogueOptionCommand choose = assertInstanceOf(
                ChooseDialogueOptionCommand.class,
                translator.translateNumberShortcut(0, dialogueSnap).orElseThrow());
        assertEquals("ask_ruins", choose.optionId());

        // Unavailable option index 1 must be ignored
        assertTrue(translator.translateNumberShortcut(1, dialogueSnap).isEmpty());
        // World movement click must also be suppressed while dialogue is open
        Optional<GameCommand> suppressedClick = translator.translatePrimaryWorldClick(
                100.0, 100.0, new Camera2D(800, 600), dialogueSnap);
        assertTrue(suppressedClick.isEmpty());
    }

    @Test
    void contextInteractOrAttackTargetsClosestNearbyEntity() {
        EntityView player = new EntityView(
                1L, "player_paladin", "Paladín", EntityKind.PLAYER,
                5.0, 5.0, 0.0, FacingDirection.SE, ActionState.IDLE, 100, 100, true);
        EntityView farEnemy = new EntityView(
                10L, "wasteland_ghoul", "Necrófago", EntityKind.ENEMY,
                8.0, 5.0, 0.0, FacingDirection.W, ActionState.IDLE, 30, 30, true);
        EntityView closeNpc = new EntityView(
                20L, "npc_chronicler", "Cronista Vael", EntityKind.NPC,
                6.0, 5.2, 0.0, FacingDirection.W, ActionState.IDLE, 100, 100, true);
        PlayerHudView hud = new PlayerHudView(
                1L, 100, 100, 80, 100, 0, 100, 1, 0, List.of(), null);
        WorldSnapshot snapshot = new WorldSnapshot(1L, 10, 10, List.of(), List.of(player, farEnemy, closeNpc), hud);

        InteractWithEntityCommand interact = assertInstanceOf(
                InteractWithEntityCommand.class,
                translator.translateContextInteractOrAttack(snapshot).orElseThrow());
        assertEquals(20L, interact.targetEntityId());
    }
}
