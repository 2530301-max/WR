package com.whatremain.runtime;

import com.whatremain.combat.component.AiBehaviorComponent;
import com.whatremain.combat.component.AiState;
import com.whatremain.combat.component.CombatActionComponent;
import com.whatremain.combat.component.CombatPosture;
import com.whatremain.combat.component.CombatStatsComponent;
import com.whatremain.combat.component.HealthComponent;
import com.whatremain.combat.damage.CombatResolver;
import com.whatremain.combat.damage.DamagePacket;
import com.whatremain.combat.damage.DamageResolution;
import com.whatremain.combat.damage.DamageType;
import com.whatremain.combat.damage.ResistanceProfile;
import com.whatremain.combat.event.AttackExecutedEvent;
import com.whatremain.inventory.component.EquipmentComponent;
import com.whatremain.inventory.event.CorruptionChangedEvent;
import com.whatremain.inventory.survival.SurvivalStatsComponent;
import com.whatremain.kernel.ecs.EntityId;
import com.whatremain.kernel.ecs.EntityWorld;
import com.whatremain.kernel.event.EventBus;
import com.whatremain.runtime.HerebosAbilityTriggeredEvent.AffectedTile;
import com.whatremain.runtime.content.CampaignLevelFactory;
import com.whatremain.runtime.content.CoreContentCatalog;
import com.whatremain.world.component.IdentityComponent;
import com.whatremain.world.component.NavigationComponent;
import com.whatremain.world.component.TransformComponent;
import com.whatremain.world.coord.CompassDirection;
import com.whatremain.world.coord.GridCoord;
import com.whatremain.world.coord.WorldPos;
import com.whatremain.world.map.IsometricMap;
import com.whatremain.world.map.LogicalTile;
import com.whatremain.world.map.TerrainDefinition;
import com.whatremain.world.pathfinding.Pathfinder;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Coordinates the multi-phase dungeon boss mechanics of Herebos Fiel:
 * <ul>
 *   <li>Diagonal tactical movement and flanking</li>
 *   <li>Phase 1 & 2: "Jaula de Oro" enclosure followed by "Gold Splash" (15 exact damage)</li>
 *   <li>Phase 2 (&le; 50% HP): "Sofocación Dorada" cracking golden map tiles in the player's direction and burying the player</li>
 * </ul>
 */
final class HerebosBossController {

    static final int GOLD_SPLASH_DAMAGE = 15;
    static final double BURIED_DURATION_SECONDS = 1.80;

    private static final double CAGE_TELEGRAPH_SECONDS = 0.75;
    private static final double GOLD_SPLASH_WINDUP_SECONDS = 0.95;
    private static final double CAGE_LOCK_DURATION_SECONDS = GOLD_SPLASH_WINDUP_SECONDS + 0.05;
    private static final double SUFFOCATION_TELEGRAPH_SECONDS = 0.90;
    private static final double SUFFOCATION_PIT_DURATION_SECONDS = 2.20;
    private static final double DIAGONAL_REPATH_SECONDS = 0.30;

    private enum PendingStage {
        NONE,
        CAGE_TELEGRAPH,
        GOLD_SPLASH_WINDUP
    }

    private record TimedTileState(LogicalTile originalTile, String activeTerrainId, double remainingSeconds) {
        TimedTileState tick(double dt) {
            return new TimedTileState(originalTile, activeTerrainId, remainingSeconds - dt);
        }
    }

    private final CoreContentCatalog catalog;
    private final EventBus eventBus;
    private final CombatResolver combatResolver;
    private final Pathfinder pathfinder;
    private final BiConsumer<EntityId, Integer> onPlayerDefeatedCallback;

    private IsometricMap map;
    private EntityWorld world;
    private EntityId playerId;
    private EntityId bossId;

    private int phase = 1;
    private int diagonalParity = 1;
    private double diagonalRepathTimer;
    private double castPauseRemaining;

    private PendingStage cageStage = PendingStage.NONE;
    private double cageStageTimer;
    private double cageCooldownRemaining = 1.20;
    private GridCoord pendingCageCenter;
    private List<GridCoord> pendingCagePerimeter = List.of();
    private List<GridCoord> pendingCageInterior = List.of();

    private boolean suffocationTelegraphActive;
    private double suffocationTelegraphTimer;
    private double suffocationCooldownRemaining = 0.65;
    private List<GridCoord> pendingSuffocationTiles = List.of();

    private double playerBuriedRemaining;
    private String activeAbilityBannerEs = "";
    private double activeAbilityBannerTimer;
    private final Map<GridCoord, TimedTileState> activeTileMutations = new HashMap<>();

    HerebosBossController(
            CoreContentCatalog catalog,
            EventBus eventBus,
            CombatResolver combatResolver,
            Pathfinder pathfinder,
            BiConsumer<EntityId, Integer> onPlayerDefeatedCallback) {
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        this.eventBus = Objects.requireNonNull(eventBus, "eventBus");
        this.combatResolver = Objects.requireNonNull(combatResolver, "combatResolver");
        this.pathfinder = Objects.requireNonNull(pathfinder, "pathfinder");
        this.onPlayerDefeatedCallback = Objects.requireNonNull(onPlayerDefeatedCallback, "onPlayerDefeatedCallback");
    }

    void reset(IsometricMap map, EntityWorld world, EntityId playerId) {
        this.map = Objects.requireNonNull(map, "map");
        this.world = Objects.requireNonNull(world, "world");
        this.playerId = Objects.requireNonNull(playerId, "playerId");
        this.bossId = findHerebosEntityId(world);

        this.phase = 1;
        this.diagonalParity = 1;
        this.diagonalRepathTimer = 0.0;
        this.castPauseRemaining = 0.0;
        this.cageStage = PendingStage.NONE;
        this.cageStageTimer = 0.0;
        this.cageCooldownRemaining = 1.20;
        this.pendingCageCenter = null;
        this.pendingCagePerimeter = List.of();
        this.pendingCageInterior = List.of();
        this.suffocationTelegraphActive = false;
        this.suffocationTelegraphTimer = 0.0;
        this.suffocationCooldownRemaining = 0.65;
        this.pendingSuffocationTiles = List.of();
        this.playerBuriedRemaining = 0.0;
        this.activeAbilityBannerEs = "";
        this.activeAbilityBannerTimer = 0.0;
        this.activeTileMutations.clear();

        if (bossId != null) {
            world.getComponent(bossId, HealthComponent.class).ifPresent(hp -> {
                if (hp.alive() && hp.hp() <= hp.maxHp() / 2) {
                    this.phase = 2;
                }
            });
        }
    }

    boolean controlsEntity(EntityId entityId) {
        return bossId != null && bossId.equals(entityId);
    }

    boolean isPlayerBuried() {
        return playerBuriedRemaining > 1e-6;
    }

    double playerBuriedSecondsRemaining() {
        return playerBuriedRemaining;
    }

    double effectiveMoveSpeedMultiplier(EntityId entityId) {
        if (entityId.equals(playerId) && isPlayerBuried()) {
            return 0.0;
        }
        if (bossId != null && bossId.equals(entityId) && phase >= 2) {
            return 1.18;
        }
        return 1.0;
    }

    String activeBossName() {
        if (bossId == null || !world.exists(bossId)) {
            return null;
        }
        HealthComponent hp = world.getComponent(bossId, HealthComponent.class).orElse(null);
        if (hp == null || !hp.alive()) {
            return null;
        }
        return world.getComponent(bossId, IdentityComponent.class)
                .map(IdentityComponent::displayName)
                .orElse("Herebos Fiel, Vasallo de Malakor");
    }

    int bossHp() {
        if (bossId == null || !world.exists(bossId)) {
            return 0;
        }
        return world.getComponent(bossId, HealthComponent.class).map(HealthComponent::hp).orElse(0);
    }

    int bossMaxHp() {
        if (bossId == null || !world.exists(bossId)) {
            return 0;
        }
        return world.getComponent(bossId, HealthComponent.class).map(HealthComponent::maxHp).orElse(0);
    }

    int bossPhase() {
        return bossId != null ? phase : 0;
    }

    String activeAbilityBannerEs() {
        return activeAbilityBannerEs;
    }

    boolean update(double dt, Function<EntityId, Set<GridCoord>> blockedTileProvider) {
        boolean tilesChanged = tickTileMutations(dt);

        if (activeAbilityBannerTimer > 0.0) {
            activeAbilityBannerTimer = Math.max(0.0, activeAbilityBannerTimer - dt);
            if (activeAbilityBannerTimer == 0.0) {
                activeAbilityBannerEs = "";
            }
        }

        if (playerBuriedRemaining > 0.0) {
            playerBuriedRemaining = Math.max(0.0, playerBuriedRemaining - dt);
            world.getComponent(playerId, NavigationComponent.class).ifPresent(NavigationComponent::stop);
            if (playerBuriedRemaining == 0.0) {
                eventBus.publish(new PlayerBuriedStatusEvent(false, 0.0, "Sofocación Dorada"));
            }
        }

        if (bossId == null || !world.exists(bossId)) {
            return tilesChanged;
        }
        HealthComponent bossHealth = world.getComponent(bossId, HealthComponent.class).orElse(null);
        HealthComponent playerHealth = world.getComponent(playerId, HealthComponent.class).orElse(null);
        if (bossHealth == null || !bossHealth.alive()) {
            if (!activeTileMutations.isEmpty()) {
                restoreAllMutatedTiles();
                tilesChanged = true;
            }
            if (isPlayerBuried()) {
                playerBuriedRemaining = 0.0;
                eventBus.publish(new PlayerBuriedStatusEvent(false, 0.0, "Sofocación Dorada"));
            }
            activeAbilityBannerEs = "";
            return tilesChanged;
        }

        AiBehaviorComponent bossAi = world.requireComponent(bossId, AiBehaviorComponent.class);
        TransformComponent bossTx = world.requireComponent(bossId, TransformComponent.class);
        NavigationComponent bossNav = world.requireComponent(bossId, NavigationComponent.class);
        CombatStatsComponent bossStats = world.requireComponent(bossId, CombatStatsComponent.class);
        CombatActionComponent bossAction = world.requireComponent(bossId, CombatActionComponent.class);

        bossAi.tickCooldown(dt);
        diagonalRepathTimer = Math.max(0.0, diagonalRepathTimer - dt);
        castPauseRemaining = Math.max(0.0, castPauseRemaining - dt);

        if (playerHealth == null || !playerHealth.alive()) {
            bossAi.setState(AiState.IDLE);
            bossAction.clearTargets();
            bossNav.stop();
            return tilesChanged;
        }

        // Phase 2 transition at <= 50% HP
        if (phase == 1 && bossHealth.hp() <= bossHealth.maxHp() / 2) {
            phase = 2;
            suffocationCooldownRemaining = 0.55;
            castPauseRemaining = 0.30;
            activeAbilityBannerEs = "✦ FASE II — ¡Herebos desata Sofocación Dorada!";
            activeAbilityBannerTimer = 2.6;
            eventBus.publish(new HerebosPhaseChangedEvent(
                    2,
                    bossHealth.hp(),
                    bossHealth.maxHp(),
                    "✦ FASE II — ¡Herebos Fiel desata la Sofocación Dorada!"));
            eventBus.publish(new WorldInteractionNoticeEvent(
                    bossId.value(),
                    "✦ ¡FASE II! Las casillas doradas se agrietan con Sofocación Dorada"));
        }

        // Advance active Jaula de Oro -> Gold Splash sequence
        tilesChanged |= updateCageAndGoldSplash(dt, bossHealth, playerHealth);

        // Advance active Phase 2 Sofocación Dorada sequence
        if (phase >= 2) {
            tilesChanged |= updateGoldenSuffocation(dt, bossTx, playerHealth);
        }

        // Diagonal boss pursuit & flanking movement
        TransformComponent playerTx = world.requireComponent(playerId, TransformComponent.class);
        double distToPlayer = bossTx.position().distanceTo2D(playerTx.position());
        bossAction.setDesiredAttackTarget(playerId);

        if (castPauseRemaining > 0.0) {
            bossNav.stop();
        } else if (distToPlayer <= bossStats.attackRange()) {
            bossAi.setState(AiState.ATTACK);
            bossNav.stop();
            bossTx.setFacing(CompassDirection.fromDelta(
                    playerTx.position().x() - bossTx.position().x(),
                    playerTx.position().y() - bossTx.position().y()));
        } else {
            bossAi.setState(AiState.CHASE);
            if (diagonalRepathTimer <= 1e-6 || !bossNav.hasActiveMovement()) {
                stepDiagonallyTowardPlayer(bossTx, playerTx, bossNav, blockedTileProvider.apply(bossId));
                diagonalRepathTimer = DIAGONAL_REPATH_SECONDS;
            }
        }

        return tilesChanged;
    }

    private boolean updateCageAndGoldSplash(double dt, HealthComponent bossHealth, HealthComponent playerHealth) {
        boolean tilesChanged = false;
        if (cageStage == PendingStage.NONE) {
            cageCooldownRemaining = Math.max(0.0, cageCooldownRemaining - dt);
            if (cageCooldownRemaining <= 1e-6 && !suffocationTelegraphActive) {
                tilesChanged |= startCageTelegraph();
                cageCooldownRemaining = (phase == 1) ? 5.40 : 6.80;
            }
            return tilesChanged;
        }

        cageStageTimer -= dt;
        if (cageStage == PendingStage.CAGE_TELEGRAPH && cageStageTimer <= 0.0) {
            tilesChanged |= lockGoldenCage();
            cageStage = PendingStage.GOLD_SPLASH_WINDUP;
            cageStageTimer = GOLD_SPLASH_WINDUP_SECONDS;
        } else if (cageStage == PendingStage.GOLD_SPLASH_WINDUP && cageStageTimer <= 0.0) {
            executeGoldSplashImpact(bossHealth, playerHealth);
            cageStage = PendingStage.NONE;
            pendingCagePerimeter = List.of();
            pendingCageInterior = List.of();
        }
        return tilesChanged;
    }

    private boolean startCageTelegraph() {
        TransformComponent playerTx = world.requireComponent(playerId, TransformComponent.class);
        TransformComponent bossTx = world.requireComponent(bossId, TransformComponent.class);
        GridCoord center = playerTx.position().toGridCoord();
        GridCoord bossGrid = bossTx.position().toGridCoord();

        List<GridCoord> perimeter = new ArrayList<>();
        List<GridCoord> interior = new ArrayList<>();
        for (int dc = -2; dc <= 2; dc++) {
            for (int dr = -2; dr <= 2; dr++) {
                GridCoord candidate = new GridCoord(center.col() + dc, center.row() + dr);
                if (!map.inBounds(candidate) || !map.isWalkable(candidate)) {
                    continue;
                }
                int cheb = Math.max(Math.abs(dc), Math.abs(dr));
                if (cheb == 2) {
                    if (!candidate.equals(bossGrid)) {
                        perimeter.add(candidate);
                    }
                } else {
                    interior.add(candidate);
                }
            }
        }
        if (perimeter.isEmpty()) {
            return false;
        }

        this.pendingCageCenter = center;
        this.pendingCagePerimeter = List.copyOf(perimeter);
        this.pendingCageInterior = List.copyOf(interior);
        this.cageStage = PendingStage.CAGE_TELEGRAPH;
        this.cageStageTimer = CAGE_TELEGRAPH_SECONDS;
        this.castPauseRemaining = 0.25;
        this.activeAbilityBannerEs = "⚠ Jaula de Oro — ¡Sal antes de que se cierre!";
        this.activeAbilityBannerTimer = CAGE_TELEGRAPH_SECONDS + GOLD_SPLASH_WINDUP_SECONDS + 0.4;

        boolean changed = mutateTiles(perimeter, "gilded_cracked_gold", CAGE_TELEGRAPH_SECONDS + 0.2);
        world.requireComponent(bossId, CombatActionComponent.class).setPosture(CombatPosture.ATTACKING, 0.35);
        eventBus.publish(new HerebosAbilityTriggeredEvent(
                "golden_cage_telegraph",
                "Jaula de Oro",
                phase,
                toAffected(perimeter)));
        eventBus.publish(new WorldInteractionNoticeEvent(
                bossId.value(),
                "⚠ Herebos conjura Jaula de Oro sobre tu posición"));
        return changed;
    }

    private boolean lockGoldenCage() {
        TransformComponent playerTx = world.requireComponent(playerId, TransformComponent.class);
        TransformComponent bossTx = world.requireComponent(bossId, TransformComponent.class);
        GridCoord playerGrid = playerTx.position().toGridCoord();
        GridCoord bossGrid = bossTx.position().toGridCoord();

        List<GridCoord> cageWalls = new ArrayList<>();
        for (GridCoord tile : pendingCagePerimeter) {
            if (!tile.equals(playerGrid) && !tile.equals(bossGrid) && map.inBounds(tile)) {
                cageWalls.add(tile);
            }
        }

        boolean changed = false;
        if (!cageWalls.isEmpty()) {
            changed |= mutateTiles(cageWalls, "golden_cage", CAGE_LOCK_DURATION_SECONDS);
        }
        List<GridCoord> splashWarningTiles = new ArrayList<>();
        for (GridCoord tile : pendingCageInterior) {
            if (map.isWalkable(tile)) {
                splashWarningTiles.add(tile);
            }
        }
        if (!splashWarningTiles.isEmpty()) {
            changed |= mutateTiles(splashWarningTiles, "gilded_cracked_gold", GOLD_SPLASH_WINDUP_SECONDS + 0.45);
        }

        this.activeAbilityBannerEs = "✦ ¡Gold Splash cargándose dentro de la Jaula de Oro (-15 HP)!";
        this.activeAbilityBannerTimer = GOLD_SPLASH_WINDUP_SECONDS + 0.8;
        eventBus.publish(new HerebosAbilityTriggeredEvent(
                "golden_cage_lock",
                "Jaula de Oro",
                phase,
                toAffected(cageWalls)));
        return changed;
    }

    private void executeGoldSplashImpact(HealthComponent bossHealth, HealthComponent playerHealth) {
        if (!bossHealth.alive() || !playerHealth.alive()) {
            return;
        }
        TransformComponent playerTx = world.requireComponent(playerId, TransformComponent.class);
        GridCoord playerGrid = playerTx.position().toGridCoord();

        List<GridCoord> flashTiles = new ArrayList<>(pendingCageInterior);
        flashTiles.addAll(pendingCagePerimeter);
        eventBus.publish(new HerebosAbilityTriggeredEvent(
                "gold_splash",
                "Gold Splash",
                phase,
                toAffected(flashTiles)));
        world.requireComponent(bossId, CombatActionComponent.class).setPosture(CombatPosture.ATTACKING, 0.35);

        boolean playerInsideSplash = pendingCageCenter != null
                && Math.max(
                        Math.abs(playerGrid.col() - pendingCageCenter.col()),
                        Math.abs(playerGrid.row() - pendingCageCenter.row())) <= 2;
        if (playerInsideSplash) {
            playerHealth.damage(GOLD_SPLASH_DAMAGE);
            boolean lethal = !playerHealth.alive();
            DamageResolution res = new DamageResolution(
                    GOLD_SPLASH_DAMAGE, false, lethal, DamageType.ARCANE_BLIGHT);
            eventBus.publish(new AttackExecutedEvent(bossId, playerId, res, playerHealth.hp()));
            eventBus.publish(new WorldInteractionNoticeEvent(
                    playerId.value(),
                    "✦ Gold Splash de Herebos Fiel: -" + GOLD_SPLASH_DAMAGE + " Salud"));
            if (lethal) {
                onPlayerDefeatedCallback.accept(bossId, 0);
            }
        }
    }

    private boolean updateGoldenSuffocation(double dt, TransformComponent bossTx, HealthComponent playerHealth) {
        boolean tilesChanged = false;
        if (!suffocationTelegraphActive) {
            suffocationCooldownRemaining = Math.max(0.0, suffocationCooldownRemaining - dt);
            if (suffocationCooldownRemaining <= 1e-6 && cageStage == PendingStage.NONE) {
                tilesChanged |= startGoldenSuffocationTelegraph(bossTx);
                suffocationCooldownRemaining = 4.40;
            }
            return tilesChanged;
        }

        suffocationTelegraphTimer -= dt;
        if (suffocationTelegraphTimer <= 0.0) {
            tilesChanged |= eruptGoldenSuffocation(playerHealth);
            suffocationTelegraphActive = false;
            pendingSuffocationTiles = List.of();
        }
        return tilesChanged;
    }

    private boolean startGoldenSuffocationTelegraph(TransformComponent bossTx) {
        TransformComponent playerTx = world.requireComponent(playerId, TransformComponent.class);
        GridCoord bossGrid = bossTx.position().toGridCoord();
        GridCoord playerGrid = playerTx.position().toGridCoord();

        double dx = playerTx.position().x() - bossTx.position().x();
        double dy = playerTx.position().y() - bossTx.position().y();
        double len = Math.hypot(dx, dy);
        double ux = len > 1e-5 ? dx / len : bossTx.facing().dCol();
        double uy = len > 1e-5 ? dy / len : bossTx.facing().dRow();
        double dirLen = Math.hypot(ux, uy);
        if (dirLen < 1e-5) {
            ux = 1.0;
            uy = 0.0;
        } else {
            ux /= dirLen;
            uy /= dirLen;
        }
        bossTx.setFacing(CompassDirection.fromDelta(ux, uy));

        Set<GridCoord> corridorSet = new HashSet<>();
        for (int c = 0; c < map.width(); c++) {
            for (int r = 0; r < map.height(); r++) {
                GridCoord candidate = new GridCoord(c, r);
                if (candidate.equals(bossGrid) || !map.isWalkable(candidate)) {
                    continue;
                }
                double relX = (c + 0.5) - bossTx.position().x();
                double relY = (r + 0.5) - bossTx.position().y();
                double along = relX * ux + relY * uy;
                double perp = Math.abs(relX * (-uy) + relY * ux);
                if (along >= 0.65 && along <= 6.75 && perp <= 1.05) {
                    corridorSet.add(candidate);
                }
            }
        }
        if (map.isWalkable(playerGrid) && !playerGrid.equals(bossGrid)) {
            corridorSet.add(playerGrid);
        }

        List<GridCoord> corridorTiles = new ArrayList<>(corridorSet);
        corridorTiles.sort(Comparator.comparingInt(GridCoord::row).thenComparingInt(GridCoord::col));
        if (corridorTiles.isEmpty()) {
            return false;
        }

        this.pendingSuffocationTiles = List.copyOf(corridorTiles);
        this.suffocationTelegraphActive = true;
        this.suffocationTelegraphTimer = SUFFOCATION_TELEGRAPH_SECONDS;
        this.castPauseRemaining = 0.35;
        this.activeAbilityBannerEs = "⚠ ¡SOFOCACIÓN DORADA! El suelo se agrieta en oro hacia ti";
        this.activeAbilityBannerTimer = SUFFOCATION_TELEGRAPH_SECONDS + 1.2;

        boolean changed = mutateTiles(corridorTiles, "golden_fissure", SUFFOCATION_TELEGRAPH_SECONDS + 0.25);
        world.requireComponent(bossId, CombatActionComponent.class).setPosture(CombatPosture.ATTACKING, 0.35);
        eventBus.publish(new HerebosAbilityTriggeredEvent(
                "golden_suffocation_telegraph",
                "Sofocación Dorada",
                phase,
                toAffected(corridorTiles)));
        eventBus.publish(new WorldInteractionNoticeEvent(
                bossId.value(),
                "⚠ Herebos apunta Sofocación Dorada — ¡Las casillas se agrietan y tornan doradas!"));
        return changed;
    }

    private boolean eruptGoldenSuffocation(HealthComponent playerHealth) {
        List<GridCoord> walkableCorridor = new ArrayList<>();
        for (GridCoord tile : pendingSuffocationTiles) {
            if (map.inBounds(tile) && map.isWalkable(tile)) {
                walkableCorridor.add(tile);
            }
        }
        boolean changed = mutateTiles(walkableCorridor, "golden_suffocation_pit", SUFFOCATION_PIT_DURATION_SECONDS);
        world.requireComponent(bossId, CombatActionComponent.class).setPosture(CombatPosture.ATTACKING, 0.35);
        eventBus.publish(new HerebosAbilityTriggeredEvent(
                "golden_suffocation_impact",
                "Sofocación Dorada",
                phase,
                toAffected(walkableCorridor)));

        if (!playerHealth.alive()) {
            return changed;
        }

        TransformComponent playerTx = world.requireComponent(playerId, TransformComponent.class);
        GridCoord playerGrid = playerTx.position().toGridCoord();
        boolean hitPlayer = walkableCorridor.contains(playerGrid);
        if (!hitPlayer) {
            for (GridCoord tile : walkableCorridor) {
                WorldPos center = tile.toCenterWorldPos(map.tileAt(tile).elevation());
                if (playerTx.position().distanceTo2D(center) <= 0.78) {
                    hitPlayer = true;
                    break;
                }
            }
        }

        if (hitPlayer) {
            ResistanceProfile playerRes = world.getComponent(playerId, CombatStatsComponent.class)
                    .map(CombatStatsComponent::resistances)
                    .orElse(ResistanceProfile.none());
            int armorBonus = world.getComponent(playerId, EquipmentComponent.class)
                    .map(EquipmentComponent::totalBonusArmor)
                    .orElse(0);
            DamagePacket packet = new DamagePacket(
                    bossId, DamageType.ARCANE_BLIGHT, 20, 2, 0.0, 1.0);
            DamageResolution res = combatResolver.resolveAndApply(
                    packet, playerRes.withBonusArmor(armorBonus), playerHealth);
            eventBus.publish(new AttackExecutedEvent(bossId, playerId, res, playerHealth.hp()));

            SurvivalStatsComponent surv = world.requireComponent(playerId, SurvivalStatsComponent.class);
            int prevCorr = surv.corruption();
            if (surv.addCorruption(10) > 0) {
                eventBus.publish(new CorruptionChangedEvent(playerId, prevCorr, surv.corruption()));
            }

            if (res.lethal()) {
                onPlayerDefeatedCallback.accept(bossId, 0);
            } else {
                playerBuriedRemaining = BURIED_DURATION_SECONDS;
                world.requireComponent(playerId, NavigationComponent.class).stop();
                activeAbilityBannerEs = "⛓ ¡ENTERRADO EN ORO por Sofocación Dorada!";
                activeAbilityBannerTimer = BURIED_DURATION_SECONDS;
                eventBus.publish(new PlayerBuriedStatusEvent(true, BURIED_DURATION_SECONDS, "Sofocación Dorada"));
                eventBus.publish(new WorldInteractionNoticeEvent(
                        playerId.value(),
                        "⛓ ¡Sofocación Dorada te entierra bajo el oro agrietado (" + BURIED_DURATION_SECONDS + " s)!"));
            }
        }

        return changed;
    }

    private void stepDiagonallyTowardPlayer(
            TransformComponent bossTx,
            TransformComponent playerTx,
            NavigationComponent bossNav,
            Set<GridCoord> blocked) {
        GridCoord bossGrid = bossTx.position().toGridCoord();
        GridCoord playerGrid = playerTx.position().toGridCoord();

        // Pick closest walkable diagonal flanking spot next to player, or player tile itself
        GridCoord desiredTarget = findBestDiagonalAnchor(bossGrid, playerGrid, blocked);

        int[][] diagDirs = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
        List<GridCoord> validDiagonals = new ArrayList<>(4);
        for (int[] d : diagDirs) {
            GridCoord candidate = new GridCoord(bossGrid.col() + d[0], bossGrid.row() + d[1]);
            if (map.canStep(bossGrid, candidate) && !blocked.contains(candidate)) {
                validDiagonals.add(candidate);
            }
        }

        if (!validDiagonals.isEmpty()) {
            GridCoord bestDiag = validDiagonals.stream()
                    .min(Comparator
                            .comparingDouble((GridCoord c) -> c.euclideanDistance(desiredTarget))
                            .thenComparingDouble(c -> diagonalTieBreaker(bossGrid, c, playerGrid)))
                    .orElse(null);

            if (bestDiag != null) {
                diagonalParity = -diagonalParity;
                List<GridCoord> diagChain = new ArrayList<>(2);
                diagChain.add(bestDiag);

                // Look ahead one more diagonal step for smooth gliding when clear
                GridCoord nextDiag = pickSecondDiagonalStep(bestDiag, desiredTarget, bossGrid, blocked);
                if (nextDiag != null && nextDiag.euclideanDistance(desiredTarget) < bestDiag.euclideanDistance(desiredTarget)) {
                    diagChain.add(nextDiag);
                }

                bossNav.setPath(diagChain);
                return;
            }
        }

        // Fallback to A* pathfinding around pillars/cages if all 4 direct diagonals are obstructed
        List<GridCoord> fallback = pathfinder.findPath(map, bossGrid, desiredTarget, blocked);
        if (fallback.isEmpty()) {
            for (GridCoord n : playerGrid.neighbors8()) {
                if (map.isWalkable(n) && !blocked.contains(n)) {
                    fallback = pathfinder.findPath(map, bossGrid, n, blocked);
                    if (!fallback.isEmpty()) {
                        break;
                    }
                }
            }
        }
        if (!fallback.isEmpty()) {
            bossNav.setPath(fallback);
        } else {
            bossNav.stop();
        }
    }

    private GridCoord findBestDiagonalAnchor(GridCoord bossGrid, GridCoord playerGrid, Set<GridCoord> blocked) {
        int[][] diagOffsets = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
        GridCoord best = null;
        double bestDist = Double.POSITIVE_INFINITY;
        for (int[] off : diagOffsets) {
            GridCoord anchor = new GridCoord(playerGrid.col() + off[0], playerGrid.row() + off[1]);
            if (anchor.equals(bossGrid)) {
                return anchor;
            }
            if (map.isWalkable(anchor) && !blocked.contains(anchor)) {
                double d = anchor.euclideanDistance(bossGrid);
                if (d < bestDist) {
                    bestDist = d;
                    best = anchor;
                }
            }
        }
        return best != null ? best : playerGrid;
    }

    private double diagonalTieBreaker(GridCoord from, GridCoord candidate, GridCoord player) {
        int dr = candidate.row() - from.row();
        int dc = candidate.col() - from.col();
        // Encourage weaving in alternating diagonal parity when aligned orthogonally with player
        int preferredSign = diagonalParity;
        return ((dr == preferredSign ? -0.05 : 0.05) + (dc == Integer.compare(player.col(), from.col()) ? -0.02 : 0.02));
    }

    private GridCoord pickSecondDiagonalStep(
            GridCoord step1, GridCoord target, GridCoord origin, Set<GridCoord> blocked) {
        int[][] diagDirs = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
        GridCoord best = null;
        double bestDist = Double.POSITIVE_INFINITY;
        for (int[] d : diagDirs) {
            GridCoord step2 = new GridCoord(step1.col() + d[0], step1.row() + d[1]);
            if (step2.equals(origin) || blocked.contains(step2) || !map.canStep(step1, step2)) {
                continue;
            }
            double dist = step2.euclideanDistance(target);
            if (dist < bestDist) {
                bestDist = dist;
                best = step2;
            }
        }
        return best;
    }

    private boolean mutateTiles(List<GridCoord> coords, String terrainId, double durationSeconds) {
        TerrainDefinition terrain = catalog.terrains().getOrThrow(terrainId);
        boolean changed = false;
        for (GridCoord coord : coords) {
            if (!map.inBounds(coord)) {
                continue;
            }
            TimedTileState existing = activeTileMutations.get(coord);
            LogicalTile baseOriginal = existing != null ? existing.originalTile() : map.tileAt(coord);
            if (!baseOriginal.terrain().id().equals("obsidian_gold_wall")) {
                map.setTile(coord.col(), coord.row(), baseOriginal.elevation(), terrain);
                activeTileMutations.put(coord, new TimedTileState(baseOriginal, terrainId, durationSeconds));
                changed = true;
            }
        }
        return changed;
    }

    private boolean tickTileMutations(double dt) {
        if (activeTileMutations.isEmpty() || dt <= 0.0) {
            return false;
        }
        boolean changed = false;
        Iterator<Map.Entry<GridCoord, TimedTileState>> it = activeTileMutations.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<GridCoord, TimedTileState> entry = it.next();
            TimedTileState next = entry.getValue().tick(dt);
            if (next.remainingSeconds() <= 0.0) {
                GridCoord c = entry.getKey();
                LogicalTile orig = next.originalTile();
                map.setTile(c.col(), c.row(), orig.elevation(), orig.terrain());
                it.remove();
                changed = true;
            } else {
                entry.setValue(next);
            }
        }
        return changed;
    }

    private void restoreAllMutatedTiles() {
        for (Map.Entry<GridCoord, TimedTileState> entry : activeTileMutations.entrySet()) {
            GridCoord c = entry.getKey();
            LogicalTile orig = entry.getValue().originalTile();
            map.setTile(c.col(), c.row(), orig.elevation(), orig.terrain());
        }
        activeTileMutations.clear();
    }

    private static EntityId findHerebosEntityId(EntityWorld world) {
        for (EntityId id : world.entitiesWith(IdentityComponent.class, HealthComponent.class)) {
            IdentityComponent identity = world.requireComponent(id, IdentityComponent.class);
            if (CampaignLevelFactory.HEREBOS_ARCHETYPE_ID.equals(identity.archetypeId())) {
                return id;
            }
        }
        return null;
    }

    private static List<AffectedTile> toAffected(List<GridCoord> coords) {
        List<AffectedTile> out = new ArrayList<>(coords.size());
        for (GridCoord c : coords) {
            out.add(new AffectedTile(c.col(), c.row()));
        }
        return List.copyOf(out);
    }
}
