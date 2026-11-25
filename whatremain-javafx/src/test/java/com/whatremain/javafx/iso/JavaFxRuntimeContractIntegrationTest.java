package com.whatremain.javafx.iso;

import com.whatremain.javafx.input.InputTranslator;
import com.whatremain.kernel.command.GameCommand;
import com.whatremain.runtime.GameSession;
import com.whatremain.runtime.command.AttackTargetCommand;
import com.whatremain.runtime.command.InteractWithEntityCommand;
import com.whatremain.runtime.command.MovePlayerToCommand;
import com.whatremain.runtime.snapshot.EntityKind;
import com.whatremain.runtime.snapshot.EntityView;
import com.whatremain.runtime.snapshot.TileView;
import com.whatremain.runtime.snapshot.WorldSnapshot;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JavaFxRuntimeContractIntegrationTest {

    @Test
    void demoSessionSnapshotProjectsCullsSortsAndTranslatesClicksEndToEnd() {
        GameSession session = GameSession.createDemoSession();
        WorldSnapshot initial = session.snapshot();
        assertNotNull(initial);
        assertFalse(initial.tiles().isEmpty());
        assertFalse(initial.entities().isEmpty());

        EntityView player = initial.entities().stream()
                .filter(e -> e.kind() == EntityKind.PLAYER)
                .findFirst()
                .orElseThrow();

        Camera2D camera = new Camera2D(1280.0, 760.0);
        camera.centerOnWorld(player.worldX(), player.worldY(), player.worldZ());

        int maxElev = initial.tiles().stream().mapToInt(TileView::elevation).max().orElse(0);
        TileBounds bounds = IsometricProjection.computeVisibleTileBounds(
                camera, initial.mapWidth(), initial.mapHeight(), maxElev, 2);
        assertFalse(bounds.isEmpty());
        assertTrue(bounds.contains((int) Math.floor(player.worldX()), (int) Math.floor(player.worldY())));

        // Verify Painter's Algorithm sorting over real demo walls + entities
        List<RenderableItem> renderQueue = new ArrayList<>();
        for (TileView t : initial.tiles()) {
            if (t.blocksSight()) {
                renderQueue.add(RenderableItem.ofFootprint(
                        10_000L + t.row() * 100L + t.col(),
                        RenderSubLayer.WALL_OCCLUDER,
                        t.col(), t.row(), t.col() + 1.0, t.row() + 1.0,
                        t.elevation(), true, t));
            }
        }
        for (EntityView e : initial.entities()) {
            renderQueue.add(RenderableItem.ofPoint(
                    e.id(), RenderSubLayer.ACTOR, e.worldX(), e.worldY(), e.worldZ(), false, e));
        }
        List<RenderableItem> sorted = RenderQueueSorter.sort(renderQueue);
        assertFalse(sorted.isEmpty());
        for (int i = 1; i < sorted.size(); i++) {
            assertTrue(sorted.get(i).frontDepth() + 1e-4 >= sorted.get(i - 1).frontDepth());
        }

        // Verify InputTranslator targeting real Enemy & NPC entities from demo session
        InputTranslator translator = new InputTranslator();
        EntityView enemy = initial.entities().stream()
                .filter(e -> e.kind() == EntityKind.ENEMY && e.alive())
                .findFirst()
                .orElseThrow();
        ScreenPoint enemyScreen = IsometricProjection.worldToScreen(
                enemy.worldX(), enemy.worldY(), enemy.worldZ(), camera);
        GameCommand attackCmd = translator.translatePrimaryWorldClick(
                enemyScreen.x(), enemyScreen.y() - 18.0, camera, initial).orElseThrow();
        assertInstanceOf(AttackTargetCommand.class, attackCmd);

        EntityView npc = initial.entities().stream()
                .filter(e -> e.kind() == EntityKind.NPC && e.alive())
                .findFirst()
                .orElseThrow();
        ScreenPoint npcScreen = IsometricProjection.worldToScreen(
                npc.worldX(), npc.worldY(), npc.worldZ(), camera);
        GameCommand interactCmd = translator.translatePrimaryWorldClick(
                npcScreen.x(), npcScreen.y() - 18.0, camera, initial).orElseThrow();
        assertInstanceOf(InteractWithEntityCommand.class, interactCmd);

        // Submit a ground movement command through the fixed-step clock and advance simulation
        TileView walkableTile = initial.tiles().stream()
                .filter(TileView::walkable)
                .findFirst()
                .orElseThrow();
        ScreenPoint tileScreen = IsometricProjection.tileCenterToScreen(
                walkableTile.col(), walkableTile.row(), walkableTile.elevation(), camera);
        GameCommand moveCmd = translator.translatePrimaryWorldClick(
                tileScreen.x(), tileScreen.y(), camera, initial).orElse(null);
        if (moveCmd instanceof MovePlayerToCommand) {
            session.submit(moveCmd);
        } else {
            session.submit(new MovePlayerToCommand(walkableTile.col() + 0.5, walkableTile.row() + 0.5));
        }

        FixedStepClock clock = new FixedStepClock();
        clock.onPulse(0L);
        FixedStepClock.StepResult pulse = clock.onPulse(Math.round(FixedStepClock.FIXED_DT * 3 * 1e9));
        for (int i = 0; i < pulse.stepsToExecute(); i++) {
            session.tick(pulse.fixedDt());
        }
        assertTrue(session.snapshot().tickNumber() > initial.tickNumber());
    }
}
