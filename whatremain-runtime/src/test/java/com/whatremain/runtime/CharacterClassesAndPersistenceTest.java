package com.whatremain.runtime;

import com.whatremain.combat.event.AttackExecutedEvent;
import com.whatremain.inventory.event.CorruptionChangedEvent;
import com.whatremain.inventory.event.ItemUseRejectedEvent;
import com.whatremain.inventory.event.ItemUsedEvent;
import com.whatremain.kernel.event.GameEvent;
import com.whatremain.runtime.command.AttackTargetCommand;
import com.whatremain.runtime.command.InteractWithEntityCommand;
import com.whatremain.runtime.command.MovePlayerToCommand;
import com.whatremain.runtime.command.UseClassAbilityCommand;
import com.whatremain.runtime.command.UseInventorySlotCommand;
import com.whatremain.runtime.snapshot.CharacterClassView;
import com.whatremain.runtime.snapshot.EntityKind;
import com.whatremain.runtime.snapshot.EntityView;
import com.whatremain.runtime.snapshot.EquippedItemView;
import com.whatremain.runtime.snapshot.ItemSlotView;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

public class CharacterClassesAndPersistenceTest {

    @Test
    public void availableClassesReturnsMagePaladinRogueWithSpanishMetadataAndDistinctStats() {
        List<CharacterClassView> classes = GameSession.availableClasses();
        assertEquals(3, classes.size());

        CharacterClassView mage = classes.get(0);
        assertEquals(CharacterClassId.MAGE, mage.classId());
        assertEquals("player_mage", mage.archetypeId());
        assertEquals("Mago", mage.displayName());
        assertEquals("Nova de Ceniza Arcana", mage.startingSkill().name());

        CharacterClassView paladin = classes.get(1);
        assertEquals(CharacterClassId.PALADIN, paladin.classId());
        assertEquals("player_paladin", paladin.archetypeId());
        assertEquals("Paladín", paladin.displayName());
        assertEquals("Égida Consagrada", paladin.startingSkill().name());

        CharacterClassView rogue = classes.get(2);
        assertEquals(CharacterClassId.ROGUE, rogue.classId());
        assertEquals("player_rogue", rogue.archetypeId());
        assertEquals("Ladrón", rogue.displayName());
        assertEquals("Paso Sombrío", rogue.startingSkill().name());

        assertTrue(paladin.baseHp() > rogue.baseHp() && rogue.baseHp() > mage.baseHp());
        assertTrue(rogue.moveSpeed() > mage.moveSpeed() && mage.moveSpeed() > paladin.moveSpeed());

        for (CharacterClassView view : classes) {
            GameSession session = GameSession.createNewSession(view.classId(), new Random(11L));
            assertEquals(view.classId(), session.playerClassId());
            EntityView playerEntity = findPlayer(session);
            assertEquals(view.archetypeId(), playerEntity.archetypeId());
            assertEquals(view.displayName(), playerEntity.displayName());
            assertEquals(view.baseHp(), session.snapshot().playerHud().maxHp());
            assertEquals(view.baseStamina(), session.snapshot().playerHud().maxStamina());
        }
    }

    @Test
    public void mageArcaneNovaHitsNearbyEnemiesAndEnforcesCooldownAndStamina() {
        GameSession session = GameSession.createNewSession(CharacterClassId.MAGE, new Random(21L));
        // Move Mage within 4.5 tiles of wasteland_ghoul at (9.5, 6.5) -> stand at (6.5, 5.5)
        session.submit(new MovePlayerToCommand(6.5, 5.5));
        advanceTicks(session, 160);

        int staminaBefore = session.snapshot().playerHud().stamina();
        session.submit(new UseClassAbilityCommand());
        List<GameEvent> events = advanceTicks(session, 1);

        assertTrue(events.stream().anyMatch(e -> e instanceof ClassAbilityUsedEvent ca
                && ca.classId() == CharacterClassId.MAGE));
        assertTrue(events.stream().anyMatch(e -> e instanceof AttackExecutedEvent));
        assertTrue(session.snapshot().playerHud().stamina() < staminaBefore);
        assertTrue(session.classAbilityCooldownRemaining() > 4.0);

        // Submitting again while on cooldown does nothing
        session.submit(new UseClassAbilityCommand());
        List<GameEvent> onCooldownEvents = advanceTicks(session, 1);
        assertFalse(onCooldownEvents.stream().anyMatch(e -> e instanceof ClassAbilityUsedEvent));
    }

    @Test
    public void paladinConsecratedAegisPurgesCorruptionAndHeals() {
        GameSession session = GameSession.createNewSession(CharacterClassId.PALADIN, new Random(31L));
        // Walk onto blighted_mire at (6.5, 6.5) to accumulate ambient corruption
        session.submit(new MovePlayerToCommand(6.5, 6.5));
        advanceTicks(session, 240);
        int corruptionBefore = session.snapshot().playerHud().corruption();
        assertTrue(corruptionBefore > 0, "Standing on blighted mire should build corruption");

        session.submit(new UseClassAbilityCommand());
        List<GameEvent> events = advanceTicks(session, 1);

        assertTrue(events.stream().anyMatch(e -> e instanceof ClassAbilityUsedEvent ca
                && ca.classId() == CharacterClassId.PALADIN));
        assertTrue(events.stream().anyMatch(e -> e instanceof CorruptionChangedEvent));
        assertTrue(session.snapshot().playerHud().corruption() < corruptionBefore);
    }

    @Test
    public void rogueShadowStepTeleportsToEnemyAndDeliversGuaranteedCriticalStrike() {
        GameSession session = GameSession.createNewSession(CharacterClassId.ROGUE, new Random(41L));
        // Move Rogue toward wasteland_ghoul until just inside 4.8-tile shadow-step range
        session.submit(new MovePlayerToCommand(6.5, 5.5));
        for (int i = 0; i < 120; i++) {
            session.tick(1.0 / 60.0);
            session.drainEvents();
            EntityView p = findPlayer(session);
            EntityView g = session.snapshot().entities().stream()
                    .filter(e -> e.kind() == EntityKind.ENEMY && "wasteland_ghoul".equals(e.archetypeId()))
                    .findFirst()
                    .orElseThrow();
            if (Math.hypot(p.worldX() - g.worldX(), p.worldY() - g.worldY()) <= 4.8) {
                break;
            }
        }

        EntityView ghoulBefore = session.snapshot().entities().stream()
                .filter(e -> e.kind() == EntityKind.ENEMY && "wasteland_ghoul".equals(e.archetypeId()))
                .findFirst()
                .orElseThrow();
        EntityView playerBefore = findPlayer(session);
        double distBefore = Math.hypot(
                playerBefore.worldX() - ghoulBefore.worldX(),
                playerBefore.worldY() - ghoulBefore.worldY()
        );
        assertTrue(distBefore > 2.2);

        session.submit(new UseClassAbilityCommand());
        List<GameEvent> events = advanceTicks(session, 1);

        AttackExecutedEvent critHit = events.stream()
                .filter(AttackExecutedEvent.class::isInstance)
                .map(AttackExecutedEvent.class::cast)
                .filter(a -> a.attackerId().value() == playerBefore.id())
                .findFirst()
                .orElseThrow();
        assertTrue(critHit.resolution().critical(), "Rogue Paso Sombrío should land a guaranteed critical strike");

        EntityView playerAfter = findPlayer(session);
        double distAfter = Math.hypot(
                playerAfter.worldX() - ghoulBefore.worldX(),
                playerAfter.worldY() - ghoulBefore.worldY()
        );
        assertTrue(distAfter < 1.6, "Rogue should shadow-step adjacent to the target enemy");
    }

    @Test
    public void saveToFileAndLoadFromFileRoundTripsClassPositionStatsAndInventory(@TempDir Path tempDir) throws Exception {
        Path saveFile = tempDir.resolve("saves").resolve("continue.properties");
        assertFalse(GameSession.hasSavedSession(saveFile));
        assertTrue(GameSession.loadFromFile(saveFile).isEmpty());

        GameSession original = GameSession.createNewSession(CharacterClassId.ROGUE, new Random(55L));
        // Loot crate and equip relic_blade, then walk onto mire to change corruption/position
        EntityView crate = original.snapshot().entities().stream()
                .filter(e -> e.kind() == EntityKind.LOOT && "loot_supply_crate".equals(e.archetypeId()))
                .findFirst()
                .orElseThrow();
        original.submit(new InteractWithEntityCommand(crate.id()));
        advanceTicks(original, 150);

        ItemSlotView bladeSlot = original.snapshot().playerHud().inventory().stream()
                .filter(s -> "relic_blade".equals(s.itemId()))
                .findFirst()
                .orElseThrow();
        original.submit(new UseInventorySlotCommand(bladeSlot.slotIndex()));
        original.submit(new MovePlayerToCommand(6.5, 6.5));
        advanceTicks(original, 220);

        EntityView savedPlayer = findPlayer(original);
        int savedHp = original.snapshot().playerHud().hp();
        int savedStamina = original.snapshot().playerHud().stamina();
        int savedCorruption = original.snapshot().playerHud().corruption();
        int savedSlotCount = original.snapshot().playerHud().inventory().size();

        original.saveToFile(saveFile);
        assertTrue(Files.isRegularFile(saveFile));
        assertTrue(GameSession.hasSavedSession(saveFile));

        Optional<GameSession> loadedOpt = GameSession.loadFromFile(saveFile);
        assertTrue(loadedOpt.isPresent());
        GameSession loaded = loadedOpt.get();

        assertEquals(CharacterClassId.ROGUE, loaded.playerClassId());
        EntityView loadedPlayer = findPlayer(loaded);
        assertEquals("player_rogue", loadedPlayer.archetypeId());
        assertEquals(savedPlayer.worldX(), loadedPlayer.worldX(), 1e-5);
        assertEquals(savedPlayer.worldY(), loadedPlayer.worldY(), 1e-5);
        assertEquals(savedPlayer.worldZ(), loadedPlayer.worldZ(), 1e-5);
        assertEquals(savedHp, loaded.snapshot().playerHud().hp());
        assertEquals(savedStamina, loaded.snapshot().playerHud().stamina());
        assertEquals(savedCorruption, loaded.snapshot().playerHud().corruption());
        assertEquals(savedSlotCount, loaded.snapshot().playerHud().inventory().size());

        // Corrupt file gracefully returns false / Optional.empty()
        Path corruptFile = tempDir.resolve("corrupt.properties");
        Files.writeString(corruptFile, "whatremain.format=999\nplayer.classId=UNKNOWN\n");
        assertFalse(GameSession.hasSavedSession(corruptFile));
        assertTrue(GameSession.loadFromFile(corruptFile).isEmpty());
    }

    @Test
    public void eachClassStartsWithTailoredGearAndMageOnlyUsesVigorConsumingMagicalItems() {
        GameSession mage = GameSession.createNewSession(CharacterClassId.MAGE, new Random(71L));
        List<String> mageEquippedIds = mage.snapshot().playerHud().equippedItems().stream()
                .map(EquippedItemView::itemId)
                .toList();
        assertEquals(List.of("mage_ash_staff", "mage_runic_grimoire", "mage_arcane_robe"), mageEquippedIds);

        GameSession paladin = GameSession.createNewSession(CharacterClassId.PALADIN, new Random(71L));
        List<String> paladinEquippedIds = paladin.snapshot().playerHud().equippedItems().stream()
                .map(EquippedItemView::itemId)
                .toList();
        assertEquals(List.of("paladin_sun_mace", "paladin_aegis_shield", "paladin_bastion_plate"), paladinEquippedIds);

        GameSession rogue = GameSession.createNewSession(CharacterClassId.ROGUE, new Random(71L));
        List<String> rogueEquippedIds = rogue.snapshot().playerHud().equippedItems().stream()
                .map(EquippedItemView::itemId)
                .toList();
        assertEquals(List.of("rogue_twin_daggers", "rogue_parry_dirk", "rogue_shadow_cloak"), rogueEquippedIds);

        // Mage loots physical gear/medicine (relic_blade, stimpak_salve) -> marked non-usable and rejected
        EntityView crate = mage.snapshot().entities().stream()
                .filter(e -> e.kind() == EntityKind.LOOT && "loot_supply_crate".equals(e.archetypeId()))
                .findFirst()
                .orElseThrow();
        mage.submit(new InteractWithEntityCommand(crate.id()));
        advanceTicks(mage, 160);

        ItemSlotView physicalSword = mage.snapshot().playerHud().inventory().stream()
                .filter(s -> "relic_blade".equals(s.itemId()))
                .findFirst()
                .orElseThrow();
        assertFalse(physicalSword.usable(), "Non-magical sword must be unusable for Mage");

        mage.submit(new UseInventorySlotCommand(physicalSword.slotIndex()));
        List<GameEvent> rejectEvents = advanceTicks(mage, 1);
        assertTrue(rejectEvents.stream().anyMatch(e -> e instanceof ItemUseRejectedEvent rej
                && "relic_blade".equals(rej.itemId())));

        // Move Mage near ghoul and trigger magical Orb (consumes 20 vigor + deals arcane AoE damage)
        mage.submit(new MovePlayerToCommand(6.5, 5.5));
        advanceTicks(mage, 120);

        ItemSlotView orbSlot = mage.snapshot().playerHud().inventory().stream()
                .filter(s -> "mage_arcane_orb".equals(s.itemId()))
                .findFirst()
                .orElseThrow();
        assertTrue(orbSlot.usable());

        int staminaBeforeOrb = mage.snapshot().playerHud().stamina();
        mage.submit(new UseInventorySlotCommand(orbSlot.slotIndex()));
        List<GameEvent> orbEvents = advanceTicks(mage, 1);

        assertTrue(orbEvents.stream().anyMatch(e -> e instanceof ItemUsedEvent used
                && "mage_arcane_orb".equals(used.itemId())));
        assertTrue(orbEvents.stream().anyMatch(AttackExecutedEvent.class::isInstance));
        assertTrue(mage.snapshot().playerHud().stamina() <= staminaBeforeOrb - 20);
    }

    private static EntityView findPlayer(GameSession session) {
        return session.snapshot().entities().stream()
                .filter(e -> e.kind() == EntityKind.PLAYER)
                .findFirst()
                .orElseThrow();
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
