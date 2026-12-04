package com.whatremain.runtime;

import com.whatremain.combat.event.AttackExecutedEvent;
import com.whatremain.kernel.event.GameEvent;
import com.whatremain.runtime.command.AttackTargetCommand;
import com.whatremain.runtime.command.MovePlayerDirectionCommand;
import com.whatremain.runtime.command.MovePlayerToCommand;
import com.whatremain.runtime.command.UseInventorySlotCommand;
import com.whatremain.runtime.content.CampaignLevelFactory;
import com.whatremain.runtime.snapshot.EntityKind;
import com.whatremain.runtime.snapshot.EntityView;
import com.whatremain.runtime.snapshot.TileView;
import com.whatremain.runtime.snapshot.WorldSnapshot;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HerebosBossFightTest {

    @Test
    void herebosMovesDiagonallyFormsGoldenCageAndDealsExact15GoldSplashDamage() {
        GameSession session = GameSession.createNewSession(CharacterClassId.PALADIN, 5, new Random(77L));
        session.enterHerebosTreasureHall();
        session.drainEvents();

        // Move Paladin further away horizontally/diagonally so Herebos must traverse several tiles diagonally
        session.submit(new MovePlayerToCommand(4.5, 11.5));
        for (int i = 0; i < 65; i++) {
            session.tick(1.0 / 60.0);
            session.drainEvents();
        }

        EntityView bossStart = findHerebos(session.snapshot());
        int startCol = (int) Math.floor(bossStart.worldX());
        int startRow = (int) Math.floor(bossStart.worldY());

        boolean sawDiagonalStep = false;
        boolean sawCageTelegraph = false;
        boolean sawUnwalkableGoldenCageTiles = false;
        Integer goldSplashDamageObserved = null;
        int prevCol = startCol;
        int prevRow = startRow;

        for (int tick = 0; tick < 360; tick++) {
            session.tick(1.0 / 60.0);
            WorldSnapshot snap = session.snapshot();
            EntityView bossNow = findHerebos(snap);
            int currCol = (int) Math.floor(bossNow.worldX());
            int currRow = (int) Math.floor(bossNow.worldY());
            if (currCol != prevCol && currRow != prevRow) {
                sawDiagonalStep = true;
            }
            if (currCol != prevCol || currRow != prevRow) {
                prevCol = currCol;
                prevRow = currRow;
            }

            if (snap.tiles().stream().anyMatch(t -> "golden_cage".equals(t.terrainId()) && !t.walkable())) {
                sawUnwalkableGoldenCageTiles = true;
            }

            List<GameEvent> events = session.drainEvents();
            for (int i = 0; i < events.size(); i++) {
                GameEvent ev = events.get(i);
                if (ev instanceof HerebosAbilityTriggeredEvent hab && "golden_cage_telegraph".equals(hab.abilityId())) {
                    sawCageTelegraph = true;
                }
                if (ev instanceof HerebosAbilityTriggeredEvent hab && "gold_splash".equals(hab.abilityId())) {
                    for (int j = i + 1; j < events.size(); j++) {
                        if (events.get(j) instanceof AttackExecutedEvent atk
                                && atk.targetId().value() == snap.playerHud().playerId()) {
                            goldSplashDamageObserved = atk.resolution().finalDamage();
                            break;
                        }
                    }
                }
            }

            if (sawDiagonalStep && sawCageTelegraph && sawUnwalkableGoldenCageTiles && goldSplashDamageObserved != null) {
                break;
            }
        }

        assertTrue(sawDiagonalStep, "Herebos Fiel must relocate diagonally when chasing the player");
        assertTrue(sawCageTelegraph, "Herebos must telegraph Jaula de Oro on map tiles");
        assertTrue(sawUnwalkableGoldenCageTiles, "Jaula de Oro must spawn non-walkable golden_cage perimeter tiles");
        assertNotNull(goldSplashDamageObserved, "Gold Splash must hit the trapped player");
        assertEquals(15, goldSplashDamageObserved.intValue(), "Gold Splash must inflict exactly 15 damage");
    }

    @Test
    void herebosShiftsToPhase2AtHalfHpCracksGoldenMapTilesAndBuriesPlayerWithGoldenSuffocation() {
        // Mage fights from range, drops Herebos <= 50% HP, then stands still so directional Sofocación Dorada buries Mage
        GameSession session = GameSession.createNewSession(CharacterClassId.MAGE, 5, new Random(88L));
        session.enterHerebosTreasureHall();
        session.drainEvents();

        EntityView boss = findHerebos(session.snapshot());
        boolean sawPhase2 = false;
        boolean sawGoldenFissureTiles = false;
        boolean sawSuffocationPitTiles = false;
        boolean sawBuriedEvent = false;
        boolean verifiedImmobilizedWhileBuried = false;

        for (int tick = 0; tick < 900; tick++) {
            WorldSnapshot beforeSnap = session.snapshot();
            EntityView bossBefore = findHerebos(beforeSnap);
            int phase = beforeSnap.playerHud().activeBossPhase();

            // Attack until Phase 2 triggers, then hold ground inside Sofocación Dorada corridor (healing if needed)
            if (phase == 1 && bossBefore.alive()) {
                if (tick % 30 == 0) {
                    session.submit(new AttackTargetCommand(boss.id()));
                }
            }
            if (beforeSnap.playerHud().hp() < beforeSnap.playerHud().maxHp() * 0.50) {
                beforeSnap.playerHud().inventory().stream()
                        .filter(s -> s.itemId().contains("ether") || s.itemId().contains("ward"))
                        .findFirst()
                        .ifPresent(s -> session.submit(new UseInventorySlotCommand(s.slotIndex())));
            }

            EntityView playerBeforeMoveAttempt = findPlayer(beforeSnap);
            if (beforeSnap.playerHud().playerBuried() && !verifiedImmobilizedWhileBuried) {
                session.submit(new MovePlayerDirectionCommand(-1.0, 0.0));
                session.tick(1.0 / 60.0);
                EntityView playerAfter = findPlayer(session.snapshot());
                assertEquals(playerBeforeMoveAttempt.worldX(), playerAfter.worldX(), 1e-6,
                        "Buried player must remain immobilized along X");
                assertEquals(playerBeforeMoveAttempt.worldY(), playerAfter.worldY(), 1e-6,
                        "Buried player must remain immobilized along Y");
                verifiedImmobilizedWhileBuried = true;
            } else {
                session.tick(1.0 / 60.0);
            }

            WorldSnapshot snap = session.snapshot();
            for (TileView t : snap.tiles()) {
                if ("golden_fissure".equals(t.terrainId())) {
                    sawGoldenFissureTiles = true;
                } else if ("golden_suffocation_pit".equals(t.terrainId())) {
                    sawSuffocationPitTiles = true;
                }
            }

            for (GameEvent ev : session.drainEvents()) {
                if (ev instanceof HerebosPhaseChangedEvent pc && pc.newPhase() == 2) {
                    sawPhase2 = true;
                } else if (ev instanceof PlayerBuriedStatusEvent pbs && pbs.buried()) {
                    sawBuriedEvent = true;
                }
            }

            if (sawPhase2 && sawGoldenFissureTiles && sawSuffocationPitTiles
                    && sawBuriedEvent && verifiedImmobilizedWhileBuried) {
                break;
            }
        }

        assertTrue(sawPhase2, "Herebos must transition to Phase 2 at <= 50% HP");
        assertTrue(sawGoldenFissureTiles, "Sofocación Dorada must visibly crack map tiles into golden_fissure");
        assertTrue(sawSuffocationPitTiles, "Sofocación Dorada eruption must create golden_suffocation_pit map tiles");
        assertTrue(sawBuriedEvent, "Sofocación Dorada impact must emit PlayerBuriedStatusEvent(buried=true)");
        assertTrue(verifiedImmobilizedWhileBuried, "Buried player must be immobilized while entombed in gold");
    }

    @Test
    void steppingOffCrackedGoldenFissuresBeforeEruptionAvoidsGoldenSuffocationBury() {
        GameSession session = GameSession.createNewSession(CharacterClassId.PALADIN, 5, new Random(99L));
        session.enterHerebosTreasureHall();
        session.drainEvents();

        EntityView boss = findHerebos(session.snapshot());
        boolean sawTelegraphAndDodged = false;
        boolean buried = false;
        boolean sawImpactAfterDodge = false;

        for (int tick = 0; tick < 900; tick++) {
            WorldSnapshot snap = session.snapshot();
            if (snap.playerHud().activeBossPhase() == 1 && findHerebos(snap).alive() && tick % 25 == 0) {
                session.submit(new AttackTargetCommand(boss.id()));
            }
            if (snap.playerHud().hp() < snap.playerHud().maxHp() * 0.5) {
                snap.playerHud().inventory().stream()
                        .filter(s -> s.usable())
                        .findFirst()
                        .ifPresent(s -> session.submit(new UseInventorySlotCommand(s.slotIndex())));
            }

            session.tick(1.0 / 60.0);
            for (GameEvent ev : session.drainEvents()) {
                if (ev instanceof HerebosAbilityTriggeredEvent hab
                        && "golden_suffocation_telegraph".equals(hab.abilityId())) {
                    // Pick nearest walkable floor tile NOT in the cracked golden corridor (simulating player reading the map)
                    WorldSnapshot s = session.snapshot();
                    EntityView p = findPlayer(s);
                    EntityView hb = findHerebos(s);
                    java.util.Set<String> hazardKeys = new java.util.HashSet<>();
                    for (HerebosAbilityTriggeredEvent.AffectedTile at : hab.affectedTiles()) {
                        hazardKeys.add(at.col() + "," + at.row());
                    }
                    int bossCol = (int) Math.floor(hb.worldX());
                    int bossRow = (int) Math.floor(hb.worldY());
                    TileView safeTile = s.tiles().stream()
                            .filter(t -> t.walkable() && t.elevation() == 1)
                            .filter(t -> !hazardKeys.contains(t.col() + "," + t.row()))
                            .filter(t -> !(t.col() == bossCol && t.row() == bossRow))
                            .filter(t -> {
                                // Ensure at least 1-tile margin from hazard tiles
                                for (HerebosAbilityTriggeredEvent.AffectedTile at : hab.affectedTiles()) {
                                    if (Math.hypot((t.col() + 0.5) - (at.col() + 0.5), (t.row() + 0.5) - (at.row() + 0.5)) < 1.2) {
                                        return false;
                                    }
                                }
                                return true;
                            })
                            .min(java.util.Comparator.comparingDouble(
                                    t -> Math.hypot((t.col() + 0.5) - p.worldX(), (t.row() + 0.5) - p.worldY())))
                            .orElseThrow();
                    session.submit(new MovePlayerToCommand(safeTile.col() + 0.5, safeTile.row() + 0.5));
                    sawTelegraphAndDodged = true;
                } else if (ev instanceof HerebosAbilityTriggeredEvent hab
                        && "golden_suffocation_impact".equals(hab.abilityId()) && sawTelegraphAndDodged) {
                    sawImpactAfterDodge = true;
                } else if (ev instanceof PlayerBuriedStatusEvent pbs && pbs.buried()) {
                    buried = true;
                }
            }
            if (sawImpactAfterDodge) {
                break;
            }
        }

        assertTrue(sawTelegraphAndDodged, "Phase 2 Sofocación Dorada telegraph must occur");
        assertTrue(sawImpactAfterDodge, "Sofocación Dorada impact must trigger after telegraph");
        assertFalse(buried, "Moving out of the cracked golden map corridor must avoid getting buried");
    }

    private static EntityView findHerebos(WorldSnapshot snap) {
        return snap.entities().stream()
                .filter(e -> CampaignLevelFactory.HEREBOS_ARCHETYPE_ID.equals(e.archetypeId()))
                .findFirst()
                .orElseThrow();
    }

    private static EntityView findPlayer(WorldSnapshot snap) {
        return snap.entities().stream()
                .filter(e -> e.kind() == EntityKind.PLAYER)
                .findFirst()
                .orElseThrow();
    }
}
