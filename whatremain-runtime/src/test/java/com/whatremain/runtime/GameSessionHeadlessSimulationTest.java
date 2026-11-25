package com.whatremain.runtime;

import com.whatremain.combat.event.AttackExecutedEvent;
import com.whatremain.combat.event.EntityDiedEvent;
import com.whatremain.dialogue.event.DialogueEndedEvent;
import com.whatremain.dialogue.event.DialogueStartedEvent;
import com.whatremain.inventory.event.ItemAcquiredEvent;
import com.whatremain.inventory.event.ItemUsedEvent;
import com.whatremain.inventory.event.LevelUpEvent;
import com.whatremain.kernel.event.GameEvent;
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
import com.whatremain.runtime.snapshot.ItemSlotView;
import com.whatremain.runtime.snapshot.WorldSnapshot;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

public class GameSessionHeadlessSimulationTest {

    @Test
    public void demoSessionExposesRichInitialSnapshotAndSupportsMovementAndElevationClimb() {
        GameSession session = GameSession.createDemoSession(new Random(100L));
        WorldSnapshot initial = session.snapshot();

        assertEquals(0L, initial.tickNumber());
        assertEquals(16, initial.mapWidth());
        assertEquals(16, initial.mapHeight());
        assertEquals(256, initial.tiles().size());
        assertNull(initial.playerHud().activeDialogue());
        assertEquals(100, initial.playerHud().hp());
        assertFalse(initial.playerHud().inventory().isEmpty());

        // Test WASD directional nudge East
        EntityView playerBefore = findPlayer(initial);
        session.submit(new MovePlayerDirectionCommand(1.0, 0.0));
        session.tick(0.10);
        EntityView playerAfterDir = findPlayer(session.snapshot());
        assertTrue(playerAfterDir.worldX() > playerBefore.worldX());

        // Navigate via A* to elevated sanctuary platform at (12.5, 13.5), elevation 2
        session.submit(new MovePlayerToCommand(12.5, 13.5));
        for (int i = 0; i < 450; i++) {
            session.tick(1.0 / 60.0);
        }
        EntityView climbed = findPlayer(session.snapshot());
        assertEquals(12, (int) Math.floor(climbed.worldX()));
        assertEquals(13, (int) Math.floor(climbed.worldY()));
        assertEquals(2.0, climbed.worldZ(), 1e-4, "Player should stand at elevation 2 on sanctuary dais");
    }

    @Test
    public void lootingEquippingAndSlayingEnemyWorksEndToEndHeadless() {
        GameSession session = GameSession.createDemoSession(new Random(77L));

        // 1. Loot nearby supply crate containing relic_blade
        EntityView supplyCrate = session.snapshot().entities().stream()
                .filter(e -> e.kind() == EntityKind.LOOT && "loot_supply_crate".equals(e.archetypeId()))
                .findFirst()
                .orElseThrow();

        session.submit(new InteractWithEntityCommand(supplyCrate.id()));
        List<GameEvent> collectedEvents = advanceTicks(session, 180);
        assertTrue(collectedEvents.stream().anyMatch(e -> e instanceof ItemAcquiredEvent ia && "relic_blade".equals(ia.itemId())));

        // 2. Equip relic_blade from inventory
        ItemSlotView bladeSlot = session.snapshot().playerHud().inventory().stream()
                .filter(s -> "relic_blade".equals(s.itemId()))
                .findFirst()
                .orElseThrow();
        session.submit(new UseInventorySlotCommand(bladeSlot.slotIndex()));
        List<GameEvent> equipEvents = advanceTicks(session, 2);
        assertTrue(equipEvents.stream().anyMatch(e -> e instanceof ItemUsedEvent));

        // 3. Approach and slay the wasteland ghoul
        EntityView ghoul = session.snapshot().entities().stream()
                .filter(e -> e.kind() == EntityKind.ENEMY && "wasteland_ghoul".equals(e.archetypeId()))
                .findFirst()
                .orElseThrow();

        session.submit(new AttackTargetCommand(ghoul.id()));
        List<GameEvent> combatEvents = advanceTicks(session, 420);

        assertTrue(combatEvents.stream().anyMatch(e -> e instanceof AttackExecutedEvent));
        assertTrue(combatEvents.stream().anyMatch(e -> e instanceof EntityDiedEvent ed && ed.entityId().value() == ghoul.id()));

        EntityView deadGhoul = session.snapshot().entities().stream()
                .filter(e -> e.id() == ghoul.id())
                .findFirst()
                .orElseThrow();
        assertFalse(deadGhoul.alive());
        assertEquals(ActionState.DEAD, deadGhoul.actionState());
        assertTrue(session.snapshot().playerHud().xp() > 0);
    }

    @Test
    public void npcDialogueSupportsConditionalQuestBranchingAndRewards() {
        GameSession session = GameSession.createDemoSession(new Random(99L));

        EntityView npc = session.snapshot().entities().stream()
                .filter(e -> e.kind() == EntityKind.NPC)
                .findFirst()
                .orElseThrow();

        // Interact with Cronista Vael
        session.submit(new InteractWithEntityCommand(npc.id()));
        List<GameEvent> startEvents = advanceTicks(session, 120);
        assertTrue(startEvents.stream().anyMatch(e -> e instanceof DialogueStartedEvent));

        ActiveDialogueView dlg = session.snapshot().playerHud().activeDialogue();
        assertNotNull(dlg);
        DialogueOptionView shardOptBefore = dlg.options().stream()
                .filter(o -> "deliver_shard".equals(o.optionId()))
                .findFirst()
                .orElseThrow();
        assertFalse(shardOptBefore.available(), "Relic shard option must be unavailable before looting shard");

        // Request medical aid -> grants stimpak_salve
        session.submit(new ChooseDialogueOptionCommand("request_aid"));
        session.tick(1.0 / 60.0);
        assertNotNull(session.snapshot().playerHud().activeDialogue());

        // Close conversation
        session.submit(new ChooseDialogueOptionCommand("thanks_close"));
        List<GameEvent> endEvents = advanceTicks(session, 2);
        assertTrue(endEvents.stream().anyMatch(e -> e instanceof DialogueEndedEvent));
        assertNull(session.snapshot().playerHud().activeDialogue());

        // Loot Bastion Reliquary to obtain ancient_relic_shard, then immediately return to Vael
        EntityView reliquary = session.snapshot().entities().stream()
                .filter(e -> e.kind() == EntityKind.LOOT && "loot_reliquary".equals(e.archetypeId()))
                .findFirst()
                .orElseThrow();
        session.submit(new InteractWithEntityCommand(reliquary.id()));
        for (int i = 0; i < 450; i++) {
            session.tick(1.0 / 60.0);
            session.drainEvents();
            boolean hasShard = session.snapshot().playerHud().inventory().stream()
                    .anyMatch(s -> "ancient_relic_shard".equals(s.itemId()));
            if (hasShard) {
                break;
            }
        }
        assertTrue(session.snapshot().playerHud().inventory().stream()
                .anyMatch(s -> "ancient_relic_shard".equals(s.itemId())), "Player should have looted ancient_relic_shard");

        session.submit(new InteractWithEntityCommand(npc.id()));
        for (int i = 0; i < 500; i++) {
            session.tick(1.0 / 60.0);
            session.drainEvents();
            if (session.snapshot().playerHud().hp() < 60) {
                session.snapshot().playerHud().inventory().stream()
                        .filter(s -> "stimpak_salve".equals(s.itemId()))
                        .findFirst()
                        .ifPresent(salve -> session.submit(new UseInventorySlotCommand(salve.slotIndex())));
            }
            if (session.snapshot().playerHud().activeDialogue() != null) {
                break;
            }
        }

        ActiveDialogueView dlgWithShard = session.snapshot().playerHud().activeDialogue();
        assertNotNull(dlgWithShard, "Expected active dialogue with Vael; player HP=" + session.snapshot().playerHud().hp());
        DialogueOptionView shardOptAfter = dlgWithShard.options().stream()
                .filter(o -> "deliver_shard".equals(o.optionId()))
                .findFirst()
                .orElseThrow();
        assertTrue(shardOptAfter.available(), "Relic shard option must unlock once shard is in inventory");

        session.submit(new ChooseDialogueOptionCommand("deliver_shard"));
        List<GameEvent> rewardEvents = advanceTicks(session, 2);
        assertTrue(rewardEvents.stream().anyMatch(e -> e instanceof LevelUpEvent));
        assertTrue(session.snapshot().playerHud().level() >= 2);
    }

    @Test
    public void allSixLogicModulesContainZeroUiToolkitReferences() throws IOException {
        Path repoRoot = Path.of("..").toAbsolutePath().normalize();
        if (!Files.isDirectory(repoRoot.resolve("whatremain-kernel"))) {
            repoRoot = Path.of(".").toAbsolutePath().normalize();
        }
        String forbiddenPkg = "java" + "fx";
        String forbiddenGroup = "org.open" + "jfx";
        List<String> logicModules = List.of(
                "whatremain-kernel",
                "whatremain-world",
                "whatremain-combat",
                "whatremain-inventory",
                "whatremain-dialogue",
                "whatremain-runtime"
        );

        for (String mod : logicModules) {
            Path modDir = repoRoot.resolve(mod);
            assertTrue(Files.isDirectory(modDir), "Expected module directory: " + modDir);
            try (Stream<Path> walk = Files.walk(modDir)) {
                List<Path> checkedFiles = walk
                        .filter(Files::isRegularFile)
                        .filter(p -> !p.toString().contains("target"))
                        .filter(p -> p.toString().endsWith(".java") || p.getFileName().toString().equals("pom.xml"))
                        .toList();

                for (Path file : checkedFiles) {
                    String content = Files.readString(file);
                    assertFalse(content.contains(forbiddenPkg),
                            "Forbidden UI package reference found in logic file: " + file);
                    assertFalse(content.contains(forbiddenGroup),
                            "Forbidden UI artifact reference found in logic file: " + file);
                }
            }
        }
    }

    private static EntityView findPlayer(WorldSnapshot snapshot) {
        return snapshot.entities().stream()
                .filter(e -> e.kind() == EntityKind.PLAYER)
                .findFirst()
                .orElseThrow();
    }

    private static List<GameEvent> advanceTicks(GameSession session, int ticks) {
        List<GameEvent> all = new ArrayList<>();
        for (int i = 0; i < ticks; i++) {
            session.tick(1.0 / 60.0);
            all.addAll(session.drainEvents());
        }
        return all;
    }
}
