package com.whatremain.runtime;

import com.whatremain.combat.event.EntityDiedEvent;
import com.whatremain.kernel.event.GameEvent;
import com.whatremain.runtime.command.AttackTargetCommand;
import com.whatremain.runtime.command.InteractWithEntityCommand;
import com.whatremain.runtime.command.MovePlayerToCommand;
import com.whatremain.runtime.command.UseClassAbilityCommand;
import com.whatremain.runtime.content.CampaignLevelFactory;
import com.whatremain.runtime.snapshot.EntityKind;
import com.whatremain.runtime.snapshot.EntityView;
import com.whatremain.runtime.snapshot.WorldSnapshot;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FiveLevelCampaignProgressionTest {

    @Test
    void fiveLevelsScaleMapDimensionsAndEnemyCountsMonotonically() {
        int[] expectedSizes = {28, 32, 36, 40, 44};
        int prevTiles = 256; // Original 16x16 demo slice
        int prevEnemies = 3;

        for (int lvl = 1; lvl <= 5; lvl++) {
            GameSession session = GameSession.createNewSession(CharacterClassId.PALADIN, lvl, new Random(10L + lvl));
            WorldSnapshot snap = session.snapshot();

            assertEquals(lvl, session.currentCampaignLevel());
            assertEquals(5, session.totalCampaignLevels());
            assertEquals(expectedSizes[lvl - 1], snap.mapWidth());
            assertEquals(expectedSizes[lvl - 1], snap.mapHeight());
            assertTrue(snap.tiles().size() > prevTiles, "Level " + lvl + " must be larger than previous");
            prevTiles = snap.tiles().size();

            int enemies = snap.playerHud().livingEnemies();
            assertTrue(enemies > prevEnemies, "Level " + lvl + " enemy count (" + enemies + ") must grow");
            prevEnemies = enemies;

            assertTrue(snap.entities().stream().anyMatch(e -> e.archetypeId().contains("shrine")));
            assertTrue(snap.entities().stream().anyMatch(e -> "collectible_glyph".equals(e.archetypeId())));
            assertTrue(snap.entities().stream().anyMatch(
                    e -> "level_portal".equals(e.archetypeId()) || "victory_altar".equals(e.archetypeId())));
        }
    }

    @Test
    void shrinePowerUpGlyphUnlockPortalTransitionAndCampaignSaveRoundTrip(@TempDir Path tempDir) {
        GameSession session = GameSession.createNewSession(CharacterClassId.PALADIN, 1, new Random(91L));
        int initialMaxHp = session.snapshot().playerHud().maxHp();

        // 1. Activate Vitality Shrine (16, 4) -> permanently increases MaxHP
        EntityView shrine = session.snapshot().entities().stream()
                .filter(e -> e.archetypeId().startsWith("shrine_"))
                .findFirst()
                .orElseThrow();
        session.submit(new InteractWithEntityCommand(shrine.id()));
        advanceTicks(session, 450);
        int boostedMaxHp = session.snapshot().playerHud().maxHp();
        assertTrue(boostedMaxHp > initialMaxHp, "Shrine blessing should permanently increase MaxHP");

        // 2. Touching portal before collecting required glyph keeps player on Level 1
        EntityView portal = session.snapshot().entities().stream()
                .filter(e -> "level_portal".equals(e.archetypeId()))
                .findFirst()
                .orElseThrow();
        session.submit(new InteractWithEntityCommand(portal.id()));
        List<GameEvent> lockedEvents = advanceTicks(session, 520);
        assertEquals(1, session.currentCampaignLevel());
        assertTrue(lockedEvents.stream().anyMatch(WorldInteractionNoticeEvent.class::isInstance));

        // 3. Collect nearby Southern Runic Glyph (11, 21) -> unlocks Level 1 portal requirement
        EntityView glyph = session.snapshot().entities().stream()
                .filter(e -> "collectible_glyph".equals(e.archetypeId()) && e.worldY() > 15.0)
                .findFirst()
                .orElseThrow();
        session.submit(new InteractWithEntityCommand(glyph.id()));
        advanceTicks(session, 450);
        assertTrue(session.collectedGlyphs() >= session.requiredGlyphs());

        // 4. Interact with unlocked Runic Portal -> transitions into Level 2 (32x32) carrying boosted MaxHP
        EntityView unlockedPortal = session.snapshot().entities().stream()
                .filter(e -> "level_portal".equals(e.archetypeId()))
                .findFirst()
                .orElseThrow();
        session.submit(new InteractWithEntityCommand(unlockedPortal.id()));
        List<GameEvent> transitionEvents = advanceTicks(session, 520);

        assertEquals(2, session.currentCampaignLevel());
        assertEquals(32, session.snapshot().mapWidth());
        assertEquals(boostedMaxHp, session.snapshot().playerHud().maxHp());
        assertTrue(transitionEvents.stream().anyMatch(
                e -> e instanceof LevelTransitionedEvent lt && lt.newLevel() == 2 && !lt.campaignCompleted()));

        // 5. Save and reload on Level 3 -> preserves campaignLevel and class gear
        session.advanceToLevel(3);
        Path saveFile = tempDir.resolve("campaign_lvl3.properties");
        session.saveToFile(saveFile);

        GameSession reloaded = GameSession.loadFromFile(saveFile).orElseThrow();
        assertEquals(3, reloaded.currentCampaignLevel());
        assertEquals(36, reloaded.snapshot().mapWidth());
        assertEquals(CharacterClassId.PALADIN, reloaded.playerClassId());
        assertEquals(boostedMaxHp, reloaded.snapshot().playerHud().maxHp());
        assertFalse(reloaded.snapshot().playerHud().equippedItems().isEmpty());
    }

    @Test
    void playerDeathRestartsCurrentLevelWithFullHealthZeroCorruptionAndResetLevelEntities() {
        // Start Mage on Level 2 (32x32), collect a glyph on Level 2, then die inside blighted mire + enemy ambush
        GameSession session = GameSession.createNewSession(CharacterClassId.MAGE, 2, new Random(123L));
        int initialMaxHp = session.snapshot().playerHud().maxHp();
        EntityView initialPlayer = session.snapshot().entities().stream()
                .filter(e -> e.kind() == EntityKind.PLAYER)
                .findFirst()
                .orElseThrow();
        double spawnX = initialPlayer.worldX();
        double spawnY = initialPlayer.worldY();

        // Collect a glyph on Level 2 first so we can verify level progress resets on death
        EntityView glyph = session.snapshot().entities().stream()
                .filter(e -> "collectible_glyph".equals(e.archetypeId()) && e.worldX() < 8.0)
                .findFirst()
                .orElseThrow();
        session.submit(new InteractWithEntityCommand(glyph.id()));
        advanceTicks(session, 900);
        assertEquals(1, session.collectedGlyphs());

        // Move into the toxic blighted_mire (col 9, row 22) where enemies + critical corruption DoT kill the Mage
        session.submit(new MovePlayerToCommand(9.5, 22.5));
        boolean restarted = false;
        boolean sawEntityDied = false;
        for (int i = 0; i < 3600; i++) {
            session.tick(1.0 / 60.0);
            for (GameEvent ev : session.drainEvents()) {
                if (ev instanceof EntityDiedEvent died && died.entityId().value() == initialPlayer.id()) {
                    sawEntityDied = true;
                }
                if (ev instanceof LevelRestartedEvent lr && lr.levelNumber() == 2) {
                    restarted = true;
                }
            }
            if (restarted) {
                break;
            }
        }

        assertTrue(sawEntityDied, "Player death must emit EntityDiedEvent before restarting");
        assertTrue(restarted, "Player death on Level 2 must emit LevelRestartedEvent for Level 2");
        assertEquals(2, session.currentCampaignLevel(), "Must stay on Level 2 when Level 2 restarts");
        assertEquals(0, session.collectedGlyphs(), "Level 2 glyphs must reset after dying in Level 2");

        EntityView respawned = session.snapshot().entities().stream()
                .filter(e -> e.kind() == EntityKind.PLAYER)
                .findFirst()
                .orElseThrow();
        assertTrue(respawned.alive());
        assertEquals(spawnX, respawned.worldX(), 1e-4);
        assertEquals(spawnY, respawned.worldY(), 1e-4);
        assertEquals(initialMaxHp, session.snapshot().playerHud().hp());
        assertEquals(session.snapshot().playerHud().maxStamina(), session.snapshot().playerHud().stamina());
        assertEquals(0, session.snapshot().playerHud().corruption());
        assertEquals(12, session.snapshot().playerHud().livingEnemies());
        assertEquals(3L, session.snapshot().entities().stream()
                .filter(e -> "collectible_glyph".equals(e.archetypeId()))
                .count());
    }

    @Test
    void defeatingHerebosFielEmitsLaughAndClassSpecificWeaponProphecy(@TempDir Path tempDir) {
        String[] expectedWeaponWords = {"báculo", "espada", "daga"};
        CharacterClassId[] classes = {CharacterClassId.MAGE, CharacterClassId.PALADIN, CharacterClassId.ROGUE};

        for (int i = 0; i < classes.length; i++) {
            CharacterClassId classId = classes[i];
            String expectedWeapon = expectedWeaponWords[i];

            GameSession session = GameSession.createNewSession(classId, 5, new Random(300L + i));
            session.enterHerebosTreasureHall();
            List<GameEvent> hallEvents = session.drainEvents();
            assertTrue(session.isHerebosHallActive());
            assertTrue(hallEvents.stream().anyMatch(
                    e -> e instanceof HerebosEncounterTriggeredEvent ev && ev.playerClassId() == classId));

            // Confirm Golden Treasure Hall assets & reinforced Herebos Fiel boss (>= 400 HP) are spawned
            EntityView herebos = session.snapshot().entities().stream()
                    .filter(e -> CampaignLevelFactory.HEREBOS_ARCHETYPE_ID.equals(e.archetypeId()))
                    .findFirst()
                    .orElseThrow();
            assertTrue(herebos.maxHp() >= 400, "Herebos Fiel must have increased boss HP");
            assertTrue(session.snapshot().entities().stream()
                    .anyMatch(e -> "prop_treasure_pile".equals(e.archetypeId())));

            // Defeat Herebos Fiel using class attacks and abilities
            HerebosFinalWordsEvent capturedFinalWords = null;
            for (int tick = 0; tick < 3600 && capturedFinalWords == null; tick++) {
                if (tick % 60 == 0) {
                    session.submit(new AttackTargetCommand(herebos.id()));
                }
                if (tick % 120 == 0 && session.snapshot().playerHud().stamina() >= 30) {
                    session.submit(new UseClassAbilityCommand());
                }
                if (session.snapshot().playerHud().hp() < session.snapshot().playerHud().maxHp() * 0.55) {
                    session.snapshot().playerHud().inventory().stream()
                            .filter(s -> s.usable())
                            .findFirst()
                            .ifPresent(s -> session.submit(new com.whatremain.runtime.command.UseInventorySlotCommand(s.slotIndex())));
                }
                session.tick(1.0 / 60.0);
                for (GameEvent ev : session.drainEvents()) {
                    if (ev instanceof HerebosFinalWordsEvent fw) {
                        capturedFinalWords = fw;
                    }
                }
            }

            assertTrue(capturedFinalWords != null,
                    "Defeating Herebos Fiel as " + classId + " must emit HerebosFinalWordsEvent");
            assertEquals(classId, capturedFinalWords.playerClassId());
            assertEquals(expectedWeapon, capturedFinalWords.weaponWordEs());
            assertTrue(capturedFinalWords.laughAndWarningEs().contains("Ja, ja, ja"));
            assertTrue(capturedFinalWords.laughAndWarningEs().contains(expectedWeapon));
            assertFalse(session.isCampaignCompleted(),
                    "Demo completion must wait until player enters the center exit spawned after killing Herebos");

            EntityView exitPortal = session.snapshot().entities().stream()
                    .filter(e -> CampaignLevelFactory.HEREBOS_EXIT_ARCHETYPE_ID.equals(e.archetypeId()))
                    .findFirst()
                    .orElseThrow();
            assertEquals(session.snapshot().mapWidth() / 2.0 + 0.5, exitPortal.worldX(), 1e-4);
            assertEquals(session.snapshot().mapHeight() / 2.0 + 0.5, exitPortal.worldY(), 1e-4);

            // Save before touching portal to verify finishing invalidates/clears Continuar
            Path runSave = tempDir.resolve("run_" + classId.name() + ".properties");
            session.saveToFile(runSave);
            assertTrue(GameSession.hasSavedSession(runSave));

            // Simply walk onto (touch) the boss exit portal without needing InteractWithEntityCommand
            session.submit(new MovePlayerToCommand(exitPortal.worldX(), exitPortal.worldY()));
            List<GameEvent> exitEvents = advanceTicks(session, 450);
            assertTrue(session.isCampaignCompleted(),
                    "Touching the center exit portal must mark the run completed");
            assertTrue(exitEvents.stream().anyMatch(
                    e -> e instanceof LevelTransitionedEvent lt && lt.campaignCompleted()));

            // Completed run must NOT allow Continuar (neither via saved completed state nor after clearSavedSession)
            session.saveToFile(runSave);
            assertFalse(GameSession.hasSavedSession(runSave),
                    "Completed session must not appear as resumable in Continuar");
            assertTrue(GameSession.loadFromFile(runSave).isEmpty(),
                    "Completed session must not be loadable via Continuar");

            GameSession.clearSavedSession(runSave);
            assertFalse(GameSession.hasSavedSession(runSave));
        }

        // Also verify saving/loading inside Herebos Hall restores Herebos Hall cleanly
        GameSession hallSaveSession = GameSession.createNewSession(CharacterClassId.PALADIN, 5, new Random(400L));
        hallSaveSession.enterHerebosTreasureHall();
        hallSaveSession.drainEvents();
        Path saveFile = tempDir.resolve("herebos_hall.properties");
        hallSaveSession.saveToFile(saveFile);

        GameSession reloaded = GameSession.loadFromFile(saveFile).orElseThrow();
        assertTrue(reloaded.isHerebosHallActive());
        assertTrue(reloaded.snapshot().entities().stream()
                .anyMatch(e -> CampaignLevelFactory.HEREBOS_ARCHETYPE_ID.equals(e.archetypeId())));
    }

    private static List<GameEvent> advanceTicks(GameSession session, int ticks) {
        List<GameEvent> events = new ArrayList<>();
        for (int i = 0; i < ticks; i++) {
            session.tick(1.0 / 60.0);
            events.addAll(session.drainEvents());
        }
        return events;
    }
}
