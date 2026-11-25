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
import com.whatremain.combat.damage.ResistanceProfile;
import com.whatremain.combat.event.AttackExecutedEvent;
import com.whatremain.combat.event.EntityDiedEvent;
import com.whatremain.dialogue.component.ActiveDialogueComponent;
import com.whatremain.dialogue.component.DialogueSpeakerComponent;
import com.whatremain.dialogue.event.DialogueEndedEvent;
import com.whatremain.dialogue.event.DialogueOptionSelectedEvent;
import com.whatremain.dialogue.event.DialogueStartedEvent;
import com.whatremain.dialogue.model.DialogueContext;
import com.whatremain.dialogue.model.DialogueEffect;
import com.whatremain.dialogue.model.DialogueEffect.ConsumeItemEffect;
import com.whatremain.dialogue.model.DialogueEffect.GrantItemEffect;
import com.whatremain.dialogue.model.DialogueEffect.GrantXpEffect;
import com.whatremain.dialogue.model.DialogueEffect.HealPlayerEffect;
import com.whatremain.dialogue.model.DialogueEffect.ModifyCorruptionEffect;
import com.whatremain.dialogue.model.DialogueEffect.SetFlagEffect;
import com.whatremain.dialogue.model.DialogueNode;
import com.whatremain.dialogue.model.DialogueOption;
import com.whatremain.dialogue.model.DialogueTree;
import com.whatremain.inventory.component.EquipmentComponent;
import com.whatremain.inventory.component.InventoryComponent;
import com.whatremain.inventory.component.LootContainerComponent;
import com.whatremain.inventory.event.CorruptionChangedEvent;
import com.whatremain.inventory.event.ItemAcquiredEvent;
import com.whatremain.inventory.event.ItemUsedEvent;
import com.whatremain.inventory.event.LevelUpEvent;
import com.whatremain.inventory.item.ItemCategory;
import com.whatremain.inventory.item.ItemDefinition;
import com.whatremain.inventory.item.ItemEffect;
import com.whatremain.inventory.item.ItemStack;
import com.whatremain.inventory.survival.SurvivalStatsComponent;
import com.whatremain.kernel.command.CommandQueue;
import com.whatremain.kernel.command.GameCommand;
import com.whatremain.kernel.ecs.EntityId;
import com.whatremain.kernel.ecs.EntityWorld;
import com.whatremain.kernel.ecs.GameSystem;
import com.whatremain.kernel.ecs.SystemContext;
import com.whatremain.kernel.event.EventBus;
import com.whatremain.kernel.event.GameEvent;
import com.whatremain.runtime.command.AttackTargetCommand;
import com.whatremain.runtime.command.ChooseDialogueOptionCommand;
import com.whatremain.runtime.command.InteractWithEntityCommand;
import com.whatremain.runtime.command.MovePlayerDirectionCommand;
import com.whatremain.runtime.command.MovePlayerToCommand;
import com.whatremain.runtime.command.UseInventorySlotCommand;
import com.whatremain.runtime.content.CoreContentCatalog;
import com.whatremain.runtime.content.DemoScenarioFactory;
import com.whatremain.runtime.content.DemoScenarioFactory.DemoWorldSetup;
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
import com.whatremain.world.component.IdentityComponent;
import com.whatremain.world.component.LogicalRole;
import com.whatremain.world.component.NavigationComponent;
import com.whatremain.world.component.TransformComponent;
import com.whatremain.world.coord.CompassDirection;
import com.whatremain.world.coord.GridCoord;
import com.whatremain.world.coord.WorldPos;
import com.whatremain.world.event.EntityMovedEvent;
import com.whatremain.world.map.IsometricMap;
import com.whatremain.world.map.LogicalTile;
import com.whatremain.world.pathfinding.AStarPathfinder;
import com.whatremain.world.pathfinding.Pathfinder;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.random.RandomGenerator;

/**
 * Primary hexagonal port driving a WhatRemain game session.
 * <p>
 * Completely independent of any GUI or rendering toolkit: external adapters submit
 * {@link GameCommand}s, advance simulation via {@link #tick(double)}, and read immutable
 * {@link WorldSnapshot}s plus {@link #drainEvents()}.
 */
public final class GameSession {

    private static final double INTERACTION_RANGE = 1.90;
    private static final double ATTACK_POSTURE_DURATION = 0.30;
    private static final double INTERACT_POSTURE_DURATION = 0.30;
    private static final double DIRECTIONAL_INPUT_GRACE_SECONDS = 0.15;
    private static final double MAX_DIALOGUE_DISTANCE = 3.50;

    private final CoreContentCatalog catalog;
    private final IsometricMap map;
    private final EntityWorld world;
    private final EntityId playerId;
    private final CommandQueue commandQueue;
    private final EventBus eventBus;
    private final Pathfinder pathfinder;
    private final CombatResolver combatResolver;
    private final List<TileView> immutableTileViews;
    private final List<GameSystem> systems;

    private long tickNumber;
    private double playerDirectionalGraceSeconds;
    private double staminaRegenAccumulator;
    private double criticalCorruptionDotAccumulator;
    private WorldSnapshot cachedSnapshot;

    public GameSession(
            CoreContentCatalog catalog,
            IsometricMap map,
            EntityWorld world,
            EntityId playerId,
            RandomGenerator rng
    ) {
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        this.map = Objects.requireNonNull(map, "map");
        this.world = Objects.requireNonNull(world, "world");
        this.playerId = Objects.requireNonNull(playerId, "playerId");
        this.commandQueue = new CommandQueue();
        this.eventBus = new EventBus();
        this.pathfinder = new AStarPathfinder();
        this.combatResolver = new CombatResolver(Objects.requireNonNull(rng, "rng"));
        this.immutableTileViews = buildTileViews(map);

        registerCommandHandlers();
        this.systems = List.of(
                this::updateAiSystem,
                this::updateMovementSystem,
                this::updateCombatAndInteractionSystem,
                this::updateSurvivalSystem
        );
        this.cachedSnapshot = buildSnapshot();
    }

    /**
     * Creates a ready-to-play demo session featuring elevated wasteland ruins, a player survivor,
     * hostile ghouls/raiders with tactical AI, lootable supply caches, and an NPC with branching dialogue.
     */
    public static GameSession createDemoSession() {
        return createDemoSession(new Random(42L));
    }

    public static GameSession createDemoSession(RandomGenerator rng) {
        CoreContentCatalog catalog = new CoreContentCatalog();
        DemoWorldSetup setup = DemoScenarioFactory.buildDemo(catalog);
        return new GameSession(catalog, setup.map(), setup.world(), setup.playerId(), rng);
    }

    public void submit(GameCommand command) {
        Objects.requireNonNull(command, "command");
        commandQueue.enqueue(command);
    }

    public void tick(double deltaSeconds) {
        if (!Double.isFinite(deltaSeconds) || deltaSeconds < 0.0) {
            throw new IllegalArgumentException("deltaSeconds must be finite and >= 0, got: " + deltaSeconds);
        }
        double clampedDt = Math.min(deltaSeconds, 0.25);
        tickNumber++;

        commandQueue.processAll();

        SystemContext ctx = new SystemContext(world, commandQueue, eventBus, tickNumber);
        for (GameSystem system : systems) {
            system.update(ctx, clampedDt);
        }

        cachedSnapshot = buildSnapshot();
    }

    public WorldSnapshot snapshot() {
        return cachedSnapshot;
    }

    public List<GameEvent> drainEvents() {
        return eventBus.drainOutbound();
    }

    private void registerCommandHandlers() {
        commandQueue.registerHandler(MovePlayerToCommand.class, this::handleMovePlayerTo);
        commandQueue.registerHandler(MovePlayerDirectionCommand.class, this::handleMovePlayerDirection);
        commandQueue.registerHandler(AttackTargetCommand.class, this::handleAttackTarget);
        commandQueue.registerHandler(InteractWithEntityCommand.class, this::handleInteractWithEntity);
        commandQueue.registerHandler(UseInventorySlotCommand.class, this::handleUseInventorySlot);
        commandQueue.registerHandler(ChooseDialogueOptionCommand.class, this::handleChooseDialogueOption);
    }

    private boolean isPlayerAlive() {
        return world.getComponent(playerId, HealthComponent.class)
                .map(HealthComponent::alive)
                .orElse(false);
    }

    private void handleMovePlayerTo(MovePlayerToCommand cmd) {
        if (!isPlayerAlive()) {
            return;
        }
        TransformComponent transform = world.requireComponent(playerId, TransformComponent.class);
        NavigationComponent nav = world.requireComponent(playerId, NavigationComponent.class);
        CombatActionComponent action = world.requireComponent(playerId, CombatActionComponent.class);
        action.clearTargets();
        playerDirectionalGraceSeconds = 0.0;

        int clampedCol = Math.max(0, Math.min(map.width() - 1, (int) Math.floor(cmd.targetWorldX())));
        int clampedRow = Math.max(0, Math.min(map.height() - 1, (int) Math.floor(cmd.targetWorldY())));
        GridCoord rawGoal = new GridCoord(clampedCol, clampedRow);
        GridCoord start = transform.position().toGridCoord();

        Set<GridCoord> dynamicBlocked = collectBlockedTilesExcluding(playerId, null);
        Optional<GridCoord> resolvedGoal = resolveWalkableGoal(start, rawGoal, dynamicBlocked);
        if (resolvedGoal.isEmpty()) {
            nav.stop();
            return;
        }
        List<GridCoord> path = pathfinder.findPath(map, start, resolvedGoal.get(), dynamicBlocked);
        nav.setPath(path);
    }

    private void handleMovePlayerDirection(MovePlayerDirectionCommand cmd) {
        if (!isPlayerAlive()) {
            return;
        }
        NavigationComponent nav = world.requireComponent(playerId, NavigationComponent.class);
        CombatActionComponent action = world.requireComponent(playerId, CombatActionComponent.class);
        action.clearTargets();
        nav.setDirectionalInput(cmd.dx(), cmd.dy());
        if (Math.abs(cmd.dx()) > 1e-6 || Math.abs(cmd.dy()) > 1e-6) {
            playerDirectionalGraceSeconds = DIRECTIONAL_INPUT_GRACE_SECONDS;
        } else {
            playerDirectionalGraceSeconds = 0.0;
        }
    }

    private void handleAttackTarget(AttackTargetCommand cmd) {
        if (!isPlayerAlive()) {
            return;
        }
        if (cmd.targetEntityId() <= 0 || cmd.targetEntityId() == playerId.value()) {
            return;
        }
        EntityId targetId = new EntityId(cmd.targetEntityId());
        if (!world.exists(targetId)) {
            return;
        }
        Optional<HealthComponent> targetHealth = world.getComponent(targetId, HealthComponent.class);
        if (targetHealth.isEmpty() || !targetHealth.get().alive()) {
            return;
        }
        CombatActionComponent action = world.requireComponent(playerId, CombatActionComponent.class);
        NavigationComponent nav = world.requireComponent(playerId, NavigationComponent.class);
        CombatStatsComponent stats = world.requireComponent(playerId, CombatStatsComponent.class);
        TransformComponent playerTx = world.requireComponent(playerId, TransformComponent.class);
        TransformComponent targetTx = world.requireComponent(targetId, TransformComponent.class);

        playerDirectionalGraceSeconds = 0.0;
        action.setDesiredAttackTarget(targetId);

        if (playerTx.position().distanceTo2D(targetTx.position()) <= stats.attackRange()) {
            nav.stop();
        } else {
            pathNextToEntity(playerId, targetId);
        }
    }

    private void handleInteractWithEntity(InteractWithEntityCommand cmd) {
        if (!isPlayerAlive() || cmd.targetEntityId() <= 0 || cmd.targetEntityId() == playerId.value()) {
            return;
        }
        EntityId targetId = new EntityId(cmd.targetEntityId());
        if (!world.exists(targetId)) {
            return;
        }
        boolean isLoot = world.hasComponent(targetId, LootContainerComponent.class);
        boolean isSpeaker = world.hasComponent(targetId, DialogueSpeakerComponent.class);
        if (!isLoot && !isSpeaker) {
            return;
        }

        CombatActionComponent action = world.requireComponent(playerId, CombatActionComponent.class);
        NavigationComponent nav = world.requireComponent(playerId, NavigationComponent.class);
        TransformComponent playerTx = world.requireComponent(playerId, TransformComponent.class);
        TransformComponent targetTx = world.requireComponent(targetId, TransformComponent.class);

        playerDirectionalGraceSeconds = 0.0;
        action.setDesiredInteractTarget(targetId);

        if (playerTx.position().distanceTo2D(targetTx.position()) <= INTERACTION_RANGE) {
            nav.stop();
        } else {
            pathNextToEntity(playerId, targetId);
        }
    }

    private void handleUseInventorySlot(UseInventorySlotCommand cmd) {
        if (!isPlayerAlive()) {
            return;
        }
        InventoryComponent inv = world.requireComponent(playerId, InventoryComponent.class);
        if (cmd.slotIndex() < 0 || cmd.slotIndex() >= inv.capacitySlots()) {
            return;
        }
        Optional<ItemStack> slotStack = inv.slot(cmd.slotIndex());
        if (slotStack.isEmpty()) {
            return;
        }
        ItemDefinition item = slotStack.get().item();
        if (!item.isUsable()) {
            return;
        }

        HealthComponent health = world.requireComponent(playerId, HealthComponent.class);
        SurvivalStatsComponent survival = world.requireComponent(playerId, SurvivalStatsComponent.class);
        EquipmentComponent equipment = world.requireComponent(playerId, EquipmentComponent.class);

        if (item.category() == ItemCategory.CONSUMABLE) {
            inv.removeOneFromSlot(cmd.slotIndex());
            ItemEffect fx = item.effect();
            health.heal(fx.healHp());
            survival.restoreStamina(fx.restoreStamina());
            if (fx.purgeCorruption() > 0) {
                int prev = survival.corruption();
                int purged = survival.purgeCorruption(fx.purgeCorruption());
                if (purged > 0) {
                    eventBus.publish(new CorruptionChangedEvent(playerId, prev, survival.corruption()));
                }
            }
            eventBus.publish(new ItemUsedEvent(playerId, item.id(), fx));
        } else if (item.equipSlot().isPresent()) {
            inv.removeOneFromSlot(cmd.slotIndex());
            Optional<ItemDefinition> previous = equipment.equip(item);
            previous.ifPresent(prevItem -> inv.addItem(prevItem, 1));
            eventBus.publish(new ItemUsedEvent(playerId, item.id(), item.effect()));
        }
    }

    private void handleChooseDialogueOption(ChooseDialogueOptionCommand cmd) {
        if (!isPlayerAlive() || cmd.optionId() == null) {
            return;
        }
        ActiveDialogueComponent dialogue = world.requireComponent(playerId, ActiveDialogueComponent.class);
        if (!dialogue.isInConversation()) {
            return;
        }
        DialogueNode currentNode = dialogue.currentNode();
        if (currentNode == null) {
            return;
        }
        Optional<DialogueOption> chosenOpt = currentNode.findOption(cmd.optionId());
        if (chosenOpt.isEmpty()) {
            return;
        }
        DialogueOption option = chosenOpt.get();
        DialogueContext ctx = createPlayerDialogueContext();
        if (!option.visibilityCondition().isMet(ctx) || !option.availabilityCondition().isMet(ctx)) {
            return;
        }

        EntityId speakerId = dialogue.speakerId();
        for (DialogueEffect effect : option.effects()) {
            applyDialogueEffect(effect, dialogue);
        }

        String nextNodeId = option.nextNodeId();
        eventBus.publish(new DialogueOptionSelectedEvent(playerId, speakerId, option.id(), nextNodeId));
        dialogue.advanceToNode(nextNodeId);
        if (!dialogue.isInConversation()) {
            eventBus.publish(new DialogueEndedEvent(playerId, speakerId));
        }
    }

    private void applyDialogueEffect(DialogueEffect effect, ActiveDialogueComponent dialogue) {
        InventoryComponent inv = world.requireComponent(playerId, InventoryComponent.class);
        SurvivalStatsComponent survival = world.requireComponent(playerId, SurvivalStatsComponent.class);
        HealthComponent health = world.requireComponent(playerId, HealthComponent.class);

        switch (effect) {
            case SetFlagEffect(String flag) -> dialogue.addFlag(flag);
            case GrantItemEffect(String itemId, int qty) -> {
                ItemDefinition def = catalog.items().getOrThrow(itemId);
                int leftover = inv.addItem(def, qty);
                int added = qty - leftover;
                if (added > 0) {
                    eventBus.publish(new ItemAcquiredEvent(playerId, itemId, added));
                }
            }
            case ConsumeItemEffect(String itemId, int qty) -> inv.removeById(itemId, qty);
            case GrantXpEffect(int amount) -> grantPlayerXp(amount);
            case ModifyCorruptionEffect(int delta) -> {
                int prev = survival.corruption();
                if (delta > 0) {
                    survival.addCorruption(delta);
                } else if (delta < 0) {
                    survival.purgeCorruption(-delta);
                }
                if (survival.corruption() != prev) {
                    eventBus.publish(new CorruptionChangedEvent(playerId, prev, survival.corruption()));
                }
            }
            case HealPlayerEffect(int amount) -> health.heal(amount);
        }
    }

    private void updateAiSystem(SystemContext ctx, double dt) {
        boolean playerAlive = isPlayerAlive();
        TransformComponent playerTx = world.requireComponent(playerId, TransformComponent.class);

        for (EntityId enemyId : world.entitiesWith(
                AiBehaviorComponent.class,
                TransformComponent.class,
                NavigationComponent.class,
                HealthComponent.class,
                CombatStatsComponent.class,
                CombatActionComponent.class
        )) {
            HealthComponent health = world.requireComponent(enemyId, HealthComponent.class);
            if (!health.alive()) {
                continue;
            }
            AiBehaviorComponent ai = world.requireComponent(enemyId, AiBehaviorComponent.class);
            TransformComponent tx = world.requireComponent(enemyId, TransformComponent.class);
            NavigationComponent nav = world.requireComponent(enemyId, NavigationComponent.class);
            CombatStatsComponent stats = world.requireComponent(enemyId, CombatStatsComponent.class);
            CombatActionComponent action = world.requireComponent(enemyId, CombatActionComponent.class);

            ai.tickCooldown(dt);

            if (!playerAlive) {
                ai.setState(AiState.IDLE);
                action.clearTargets();
                nav.stop();
                continue;
            }

            double distToPlayer = tx.position().distanceTo2D(playerTx.position());
            double distFromHome = tx.position().toGridCoord().euclideanDistance(ai.homeTile());

            if (distFromHome > ai.leashRange()) {
                ai.setState(AiState.RETURN_HOME);
                action.clearTargets();
                if (ai.canRepath()) {
                    Set<GridCoord> blocked = collectBlockedTilesExcluding(enemyId, null);
                    nav.setPath(pathfinder.findPath(map, tx.position().toGridCoord(), ai.homeTile(), blocked));
                    ai.triggerRepathCooldown(0.6);
                }
                continue;
            }

            if (distToPlayer <= stats.attackRange()) {
                ai.setState(AiState.ATTACK);
                nav.stop();
                action.setDesiredAttackTarget(playerId);
            } else if (distToPlayer <= ai.aggroRange()
                    && (ai.state() == AiState.CHASE
                    || ai.state() == AiState.ATTACK
                    || map.hasLineOfSight(tx.position().toGridCoord(), playerTx.position().toGridCoord()))) {
                ai.setState(AiState.CHASE);
                action.setDesiredAttackTarget(playerId);
                if (ai.canRepath()) {
                    pathNextToEntity(enemyId, playerId);
                    ai.triggerRepathCooldown(0.45);
                }
            } else if (ai.state() == AiState.RETURN_HOME && tx.position().toGridCoord().equals(ai.homeTile())) {
                ai.setState(AiState.IDLE);
                nav.stop();
            } else if (ai.state() != AiState.RETURN_HOME) {
                ai.setState(AiState.IDLE);
                action.clearTargets();
                nav.stop();
            }
        }
    }

    private void updateMovementSystem(SystemContext ctx, double dt) {
        if (playerDirectionalGraceSeconds > 0.0) {
            playerDirectionalGraceSeconds = Math.max(0.0, playerDirectionalGraceSeconds - dt);
            if (playerDirectionalGraceSeconds == 0.0) {
                NavigationComponent playerNav = world.requireComponent(playerId, NavigationComponent.class);
                if (playerNav.peekWaypoint() == null) {
                    playerNav.stop();
                }
            }
        }

        for (EntityId entityId : world.entitiesWith(TransformComponent.class, NavigationComponent.class)) {
            Optional<HealthComponent> health = world.getComponent(entityId, HealthComponent.class);
            if (health.isPresent() && !health.get().alive()) {
                continue;
            }
            TransformComponent tx = world.requireComponent(entityId, TransformComponent.class);
            NavigationComponent nav = world.requireComponent(entityId, NavigationComponent.class);
            Optional<CombatActionComponent> actionOpt = world.getComponent(entityId, CombatActionComponent.class);

            double speed = effectiveMoveSpeed(entityId, nav.moveSpeedTilesPerSecond());
            if (speed <= 0.0 || dt <= 0.0 || !nav.hasActiveMovement()) {
                actionOpt.ifPresent(act -> {
                    if (act.posture() == CombatPosture.MOVING) {
                        act.setPosture(CombatPosture.IDLE, 0.0);
                    }
                });
                continue;
            }

            WorldPos startPos = tx.position();
            WorldPos newPos = startPos;

            if (nav.peekWaypoint() != null) {
                double remainingBudget = speed * dt;
                while (remainingBudget > 1e-6 && nav.peekWaypoint() != null) {
                    GridCoord nextTile = nav.peekWaypoint();
                    Set<GridCoord> blocked = collectBlockedTilesExcluding(entityId, null);
                    if (blocked.contains(nextTile) || !map.isWalkable(nextTile)) {
                        nav.stop();
                        break;
                    }
                    WorldPos targetCenter = nextTile.toCenterWorldPos(map.tileAt(nextTile).elevation());
                    double dx = targetCenter.x() - newPos.x();
                    double dy = targetCenter.y() - newPos.y();
                    double dist = Math.hypot(dx, dy);
                    if (dist <= 1e-5) {
                        nav.pollWaypoint();
                        newPos = targetCenter;
                        continue;
                    }
                    tx.setFacing(CompassDirection.fromDelta(dx, dy));
                    if (dist <= remainingBudget) {
                        newPos = targetCenter;
                        remainingBudget -= dist;
                        nav.pollWaypoint();
                    } else {
                        double ratio = remainingBudget / dist;
                        double nx = newPos.x() + dx * ratio;
                        double ny = newPos.y() + dy * ratio;
                        GridCoord steppedGrid = new GridCoord((int) Math.floor(nx), (int) Math.floor(ny));
                        double nz = map.inBounds(steppedGrid) ? map.tileAt(steppedGrid).elevation() : newPos.z();
                        newPos = new WorldPos(nx, ny, nz);
                        remainingBudget = 0.0;
                    }
                }
            } else {
                double dx = nav.directionDx();
                double dy = nav.directionDy();
                tx.setFacing(CompassDirection.fromDelta(dx, dy));
                double candidateX = startPos.x() + dx * speed * dt;
                double candidateY = startPos.y() + dy * speed * dt;
                newPos = resolveContinuousSlide(entityId, startPos, candidateX, candidateY);
            }

            if (startPos.distanceTo3D(newPos) > 1e-5) {
                tx.setPosition(newPos);
                actionOpt.ifPresent(act -> act.setPosture(CombatPosture.MOVING, 0.0));
                eventBus.publish(new EntityMovedEvent(entityId, startPos, newPos));
            } else {
                actionOpt.ifPresent(act -> {
                    if (act.posture() == CombatPosture.MOVING) {
                        act.setPosture(CombatPosture.IDLE, 0.0);
                    }
                });
            }
        }

        // Auto-close dialogue if player walked far away from speaker
        ActiveDialogueComponent dialogue = world.requireComponent(playerId, ActiveDialogueComponent.class);
        if (dialogue.isInConversation()) {
            EntityId speakerId = dialogue.speakerId();
            if (!world.exists(speakerId)) {
                dialogue.endConversation();
            } else {
                WorldPos pPos = world.requireComponent(playerId, TransformComponent.class).position();
                WorldPos sPos = world.requireComponent(speakerId, TransformComponent.class).position();
                if (pPos.distanceTo2D(sPos) > MAX_DIALOGUE_DISTANCE) {
                    dialogue.endConversation();
                    eventBus.publish(new DialogueEndedEvent(playerId, speakerId));
                }
            }
        }
    }

    private WorldPos resolveContinuousSlide(EntityId entityId, WorldPos from, double targetX, double targetY) {
        Set<GridCoord> blocked = collectBlockedTilesExcluding(entityId, null);
        Optional<WorldPos> full = tryStepContinuous(from, targetX, targetY, blocked);
        if (full.isPresent()) {
            return full.get();
        }
        Optional<WorldPos> slideX = tryStepContinuous(from, targetX, from.y(), blocked);
        if (slideX.isPresent()) {
            return slideX.get();
        }
        Optional<WorldPos> slideY = tryStepContinuous(from, from.x(), targetY, blocked);
        return slideY.orElse(from);
    }

    private Optional<WorldPos> tryStepContinuous(WorldPos from, double nx, double ny, Set<GridCoord> blocked) {
        if (nx < 0.15 || ny < 0.15 || nx > map.width() - 0.15 || ny > map.height() - 0.15) {
            return Optional.empty();
        }
        GridCoord fromGrid = from.toGridCoord();
        GridCoord toGrid = new GridCoord((int) Math.floor(nx), (int) Math.floor(ny));
        if (!toGrid.equals(fromGrid)) {
            if (blocked.contains(toGrid) || !map.canStep(fromGrid, toGrid)) {
                return Optional.empty();
            }
        }
        return Optional.of(new WorldPos(nx, ny, map.tileAt(toGrid).elevation()));
    }

    private double effectiveMoveSpeed(EntityId entityId, double baseSpeed) {
        if (!entityId.equals(playerId)) {
            return baseSpeed;
        }
        InventoryComponent inv = world.requireComponent(playerId, InventoryComponent.class);
        return inv.isEncumbered() ? baseSpeed * 0.55 : baseSpeed;
    }

    private void updateCombatAndInteractionSystem(SystemContext ctx, double dt) {
        for (EntityId entityId : world.entitiesWith(CombatStatsComponent.class)) {
            world.requireComponent(entityId, CombatStatsComponent.class).tickCooldown(dt);
        }
        for (EntityId entityId : world.entitiesWith(CombatActionComponent.class)) {
            world.requireComponent(entityId, CombatActionComponent.class).tickTimer(dt);
        }

        // Resolve queued interactions (player -> loot/NPC)
        CombatActionComponent playerAction = world.requireComponent(playerId, CombatActionComponent.class);
        if (isPlayerAlive() && playerAction.desiredInteractTarget() != null) {
            EntityId targetId = playerAction.desiredInteractTarget();
            if (!world.exists(targetId)) {
                playerAction.clearTargets();
            } else {
                TransformComponent playerTx = world.requireComponent(playerId, TransformComponent.class);
                TransformComponent targetTx = world.requireComponent(targetId, TransformComponent.class);
                if (playerTx.position().distanceTo2D(targetTx.position()) <= INTERACTION_RANGE) {
                    executePlayerInteraction(targetId, playerTx, targetTx, playerAction);
                } else {
                    NavigationComponent nav = world.requireComponent(playerId, NavigationComponent.class);
                    if (!nav.hasActiveMovement()) {
                        pathNextToEntity(playerId, targetId);
                    }
                }
            }
        }

        // Resolve queued attacks (player and AI)
        for (EntityId attackerId : world.entitiesWith(
                TransformComponent.class,
                HealthComponent.class,
                CombatStatsComponent.class,
                CombatActionComponent.class
        )) {
            HealthComponent attackerHealth = world.requireComponent(attackerId, HealthComponent.class);
            if (!attackerHealth.alive()) {
                continue;
            }
            CombatActionComponent action = world.requireComponent(attackerId, CombatActionComponent.class);
            EntityId targetId = action.desiredAttackTarget();
            if (targetId == null) {
                continue;
            }
            if (!world.exists(targetId)) {
                action.clearTargets();
                continue;
            }
            Optional<HealthComponent> defenderHealthOpt = world.getComponent(targetId, HealthComponent.class);
            if (defenderHealthOpt.isEmpty() || !defenderHealthOpt.get().alive()) {
                action.clearTargets();
                continue;
            }

            TransformComponent attackerTx = world.requireComponent(attackerId, TransformComponent.class);
            TransformComponent defenderTx = world.requireComponent(targetId, TransformComponent.class);
            CombatStatsComponent attackerStats = world.requireComponent(attackerId, CombatStatsComponent.class);

            double dist = attackerTx.position().distanceTo2D(defenderTx.position());
            if (dist <= attackerStats.attackRange()) {
                world.getComponent(attackerId, NavigationComponent.class).ifPresent(NavigationComponent::stop);
                double dx = defenderTx.position().x() - attackerTx.position().x();
                double dy = defenderTx.position().y() - attackerTx.position().y();
                attackerTx.setFacing(CompassDirection.fromDelta(dx, dy));

                if (attackerStats.isReadyToAttack()) {
                    performAttack(attackerId, targetId, attackerStats, action, defenderHealthOpt.get());
                }
            } else if (attackerId.equals(playerId)) {
                NavigationComponent nav = world.requireComponent(playerId, NavigationComponent.class);
                if (!nav.hasActiveMovement()) {
                    pathNextToEntity(playerId, targetId);
                }
            }
        }
    }

    private void executePlayerInteraction(
            EntityId targetId,
            TransformComponent playerTx,
            TransformComponent targetTx,
            CombatActionComponent playerAction
    ) {
        world.requireComponent(playerId, NavigationComponent.class).stop();
        playerTx.setFacing(CompassDirection.fromDelta(
                targetTx.position().x() - playerTx.position().x(),
                targetTx.position().y() - playerTx.position().y()
        ));
        playerAction.setPosture(CombatPosture.INTERACTING, INTERACT_POSTURE_DURATION);
        playerAction.clearTargets();

        world.getComponent(targetId, LootContainerComponent.class).ifPresent(loot -> {
            if (!loot.isEmpty()) {
                InventoryComponent inv = world.requireComponent(playerId, InventoryComponent.class);
                List<ItemStack> stacks = loot.takeAll();
                List<ItemStack> leftovers = new ArrayList<>();
                for (ItemStack stack : stacks) {
                    int rem = inv.addItem(stack.item(), stack.quantity());
                    int taken = stack.quantity() - rem;
                    if (taken > 0) {
                        eventBus.publish(new ItemAcquiredEvent(playerId, stack.item().id(), taken));
                    }
                    if (rem > 0) {
                        leftovers.add(new ItemStack(stack.item(), rem));
                    }
                }
                if (!leftovers.isEmpty()) {
                    loot.putRemaining(leftovers);
                }
            }
        });

        world.getComponent(targetId, DialogueSpeakerComponent.class).ifPresent(speaker -> {
            DialogueTree tree = catalog.dialogues().getOrThrow(speaker.dialogueTreeId());
            ActiveDialogueComponent active = world.requireComponent(playerId, ActiveDialogueComponent.class);
            active.startConversation(targetId, speaker.speakerName(), tree);
            eventBus.publish(new DialogueStartedEvent(playerId, targetId, tree.id(), tree.rootNodeId()));
        });
    }

    private void performAttack(
            EntityId attackerId,
            EntityId defenderId,
            CombatStatsComponent attackerStats,
            CombatActionComponent attackerAction,
            HealthComponent defenderHealth
    ) {
        int bonusAttack = world.getComponent(attackerId, EquipmentComponent.class)
                .map(EquipmentComponent::totalBonusAttack)
                .orElse(0);
        int bonusDefenderArmor = world.getComponent(defenderId, EquipmentComponent.class)
                .map(EquipmentComponent::totalBonusArmor)
                .orElse(0);

        ResistanceProfile baseDefenderRes = world.getComponent(defenderId, CombatStatsComponent.class)
                .map(CombatStatsComponent::resistances)
                .orElse(ResistanceProfile.none());
        ResistanceProfile effectiveDefenderRes = baseDefenderRes.withBonusArmor(bonusDefenderArmor);

        // Stamina cost for player swings
        if (attackerId.equals(playerId)) {
            world.getComponent(playerId, SurvivalStatsComponent.class)
                    .ifPresent(s -> s.consumeStamina(6));
        }

        DamagePacket packet = new DamagePacket(
                attackerId,
                attackerStats.damageType(),
                attackerStats.baseAttackDamage() + bonusAttack,
                attackerStats.armorPenetration(),
                attackerStats.critChance(),
                attackerStats.critMultiplier()
        );
        DamageResolution resolution = combatResolver.resolveAndApply(packet, effectiveDefenderRes, defenderHealth);
        attackerStats.triggerCooldown();
        attackerAction.setPosture(CombatPosture.ATTACKING, ATTACK_POSTURE_DURATION);

        eventBus.publish(new AttackExecutedEvent(attackerId, defenderId, resolution, defenderHealth.hp()));

        // Arcane blight hits also inflict slight corruption on the player
        if (defenderId.equals(playerId) && resolution.finalDamage() > 0
                && resolution.type() == com.whatremain.combat.damage.DamageType.ARCANE_BLIGHT) {
            SurvivalStatsComponent surv = world.requireComponent(playerId, SurvivalStatsComponent.class);
            int prev = surv.corruption();
            if (surv.addCorruption(8) > 0) {
                eventBus.publish(new CorruptionChangedEvent(playerId, prev, surv.corruption()));
            }
        }

        if (resolution.lethal()) {
            attackerAction.clearTargets();
            world.getComponent(defenderId, NavigationComponent.class).ifPresent(NavigationComponent::stop);
            world.getComponent(defenderId, CombatActionComponent.class)
                    .ifPresent(act -> {
                        act.clearTargets();
                        act.setPosture(CombatPosture.DEAD, 0.0);
                    });
            eventBus.publish(new EntityDiedEvent(defenderId, attackerId, defenderHealth.xpReward()));
            if (attackerId.equals(playerId) && defenderHealth.xpReward() > 0) {
                grantPlayerXp(defenderHealth.xpReward());
            }
        }
    }

    private void grantPlayerXp(int xpAmount) {
        SurvivalStatsComponent survival = world.requireComponent(playerId, SurvivalStatsComponent.class);
        int gainedLevels = survival.gainXp(xpAmount);
        if (gainedLevels > 0) {
            HealthComponent health = world.requireComponent(playerId, HealthComponent.class);
            CombatStatsComponent stats = world.requireComponent(playerId, CombatStatsComponent.class);
            health.increaseMaxHp(15 * gainedLevels);
            health.heal(health.maxHp());
            stats.setBaseAttackDamage(stats.baseAttackDamage() + 3 * gainedLevels);
            eventBus.publish(new LevelUpEvent(playerId, survival.level()));
        }
    }

    private void updateSurvivalSystem(SystemContext ctx, double dt) {
        if (!isPlayerAlive() || dt <= 0.0) {
            return;
        }
        SurvivalStatsComponent survival = world.requireComponent(playerId, SurvivalStatsComponent.class);
        TransformComponent tx = world.requireComponent(playerId, TransformComponent.class);
        HealthComponent health = world.requireComponent(playerId, HealthComponent.class);

        GridCoord tileCoord = tx.position().toGridCoord();
        if (map.inBounds(tileCoord)) {
            int hazard = map.tileAt(tileCoord).terrain().corruptionHazardPerSecond();
            if (hazard > 0) {
                int before = survival.corruption();
                int added = survival.accumulateAmbientCorruption(hazard, dt);
                if (added > 0) {
                    eventBus.publish(new CorruptionChangedEvent(playerId, before, survival.corruption()));
                }
            }
        }

        // Passive stamina recovery
        staminaRegenAccumulator += 8.0 * dt;
        int regenPoints = (int) Math.floor(staminaRegenAccumulator);
        if (regenPoints > 0) {
            staminaRegenAccumulator -= regenPoints;
            survival.restoreStamina(regenPoints);
        }

        // Critical corruption burns vitality over time
        if (survival.isCriticallyCorrupted()) {
            criticalCorruptionDotAccumulator += 5.0 * dt;
            int dot = (int) Math.floor(criticalCorruptionDotAccumulator);
            if (dot > 0) {
                criticalCorruptionDotAccumulator -= dot;
                health.damage(dot);
                if (!health.alive()) {
                    world.requireComponent(playerId, CombatActionComponent.class)
                            .setPosture(CombatPosture.DEAD, 0.0);
                    eventBus.publish(new EntityDiedEvent(playerId, playerId, 0));
                }
            }
        }
    }

    private void pathNextToEntity(EntityId moverId, EntityId targetId) {
        TransformComponent moverTx = world.requireComponent(moverId, TransformComponent.class);
        TransformComponent targetTx = world.requireComponent(targetId, TransformComponent.class);
        NavigationComponent nav = world.requireComponent(moverId, NavigationComponent.class);

        GridCoord start = moverTx.position().toGridCoord();
        GridCoord targetGrid = targetTx.position().toGridCoord();
        Set<GridCoord> blocked = collectBlockedTilesExcluding(moverId, null);

        List<GridCoord> candidates = new ArrayList<>();
        if (!targetTx.blocksTile() && map.isWalkable(targetGrid) && !blocked.contains(targetGrid)) {
            candidates.add(targetGrid);
        }
        targetGrid.neighbors8().stream()
                .filter(c -> c.equals(start) || (map.isWalkable(c) && !blocked.contains(c)))
                .sorted(Comparator.comparingDouble(c -> c.euclideanDistance(start)))
                .forEach(candidates::add);

        for (GridCoord candidate : candidates) {
            if (candidate.equals(start)) {
                nav.stop();
                return;
            }
            List<GridCoord> path = pathfinder.findPath(map, start, candidate, blocked);
            if (!path.isEmpty()) {
                nav.setPath(path);
                return;
            }
        }
        nav.stop();
    }

    private Optional<GridCoord> resolveWalkableGoal(GridCoord start, GridCoord desired, Set<GridCoord> blocked) {
        if (map.isWalkable(desired) && !blocked.contains(desired)) {
            return Optional.of(desired);
        }
        return desired.neighbors8().stream()
                .filter(c -> c.equals(start) || (map.isWalkable(c) && !blocked.contains(c)))
                .min(Comparator.comparingDouble(c -> c.euclideanDistance(start)));
    }

    private Set<GridCoord> collectBlockedTilesExcluding(EntityId selfId, EntityId alsoExclude) {
        Set<GridCoord> blocked = new HashSet<>();
        for (EntityId id : world.entitiesWith(TransformComponent.class)) {
            if (id.equals(selfId) || id.equals(alsoExclude)) {
                continue;
            }
            TransformComponent tx = world.requireComponent(id, TransformComponent.class);
            if (!tx.blocksTile()) {
                continue;
            }
            Optional<HealthComponent> health = world.getComponent(id, HealthComponent.class);
            if (health.isPresent() && !health.get().alive()) {
                continue;
            }
            blocked.add(tx.position().toGridCoord());
        }
        return blocked;
    }

    private DialogueContext createPlayerDialogueContext() {
        ActiveDialogueComponent dialogue = world.requireComponent(playerId, ActiveDialogueComponent.class);
        InventoryComponent inv = world.requireComponent(playerId, InventoryComponent.class);
        SurvivalStatsComponent survival = world.requireComponent(playerId, SurvivalStatsComponent.class);
        HealthComponent health = world.requireComponent(playerId, HealthComponent.class);

        return new DialogueContext() {
            @Override
            public boolean hasFlag(String flag) {
                return dialogue.hasFlag(flag);
            }

            @Override
            public boolean hasItem(String itemId, int minQuantity) {
                return inv.hasItem(itemId, minQuantity);
            }

            @Override
            public int stat(String statName) {
                return switch (statName) {
                    case "level" -> survival.level();
                    case "corruption" -> survival.corruption();
                    case "hp" -> health.hp();
                    default -> 0;
                };
            }
        };
    }

    private static List<TileView> buildTileViews(IsometricMap map) {
        List<LogicalTile> logicalTiles = map.allTilesRowMajor();
        List<TileView> views = new ArrayList<>(logicalTiles.size());
        for (LogicalTile tile : logicalTiles) {
            views.add(new TileView(
                    tile.col(),
                    tile.row(),
                    tile.elevation(),
                    tile.terrain().id(),
                    tile.walkable(),
                    tile.blocksSight()
            ));
        }
        return List.copyOf(views);
    }

    private WorldSnapshot buildSnapshot() {
        List<EntityView> entityViews = new ArrayList<>();
        for (EntityId id : world.entitiesWith(IdentityComponent.class, TransformComponent.class)) {
            IdentityComponent identity = world.requireComponent(id, IdentityComponent.class);
            TransformComponent tx = world.requireComponent(id, TransformComponent.class);

            // Hide loot containers once emptied so visual world reflects looted state cleanly
            Optional<LootContainerComponent> lootOpt = world.getComponent(id, LootContainerComponent.class);
            if (lootOpt.isPresent() && lootOpt.get().opened() && lootOpt.get().isEmpty()) {
                continue;
            }

            Optional<HealthComponent> healthOpt = world.getComponent(id, HealthComponent.class);
            int hp = healthOpt.map(HealthComponent::hp).orElse(1);
            int maxHp = healthOpt.map(HealthComponent::maxHp).orElse(1);
            boolean alive = healthOpt.map(HealthComponent::alive).orElse(true);

            ActionState actionState = world.getComponent(id, CombatActionComponent.class)
                    .map(act -> mapPosture(act.posture(), alive))
                    .orElse(alive ? ActionState.IDLE : ActionState.DEAD);

            entityViews.add(new EntityView(
                    id.value(),
                    identity.archetypeId(),
                    identity.displayName(),
                    mapKind(identity.role()),
                    tx.position().x(),
                    tx.position().y(),
                    tx.position().z(),
                    mapFacing(tx.facing()),
                    actionState,
                    hp,
                    maxHp,
                    alive
            ));
        }

        HealthComponent playerHealth = world.requireComponent(playerId, HealthComponent.class);
        SurvivalStatsComponent playerSurvival = world.requireComponent(playerId, SurvivalStatsComponent.class);
        InventoryComponent playerInv = world.requireComponent(playerId, InventoryComponent.class);
        ActiveDialogueComponent playerDialogue = world.requireComponent(playerId, ActiveDialogueComponent.class);

        List<ItemSlotView> invViews = new ArrayList<>();
        List<Optional<ItemStack>> slots = playerInv.allSlots();
        for (int i = 0; i < slots.size(); i++) {
            Optional<ItemStack> stackOpt = slots.get(i);
            if (stackOpt.isPresent()) {
                ItemStack stack = stackOpt.get();
                invViews.add(new ItemSlotView(
                        i,
                        stack.item().id(),
                        stack.item().displayName(),
                        stack.quantity(),
                        stack.item().isUsable()
                ));
            }
        }

        ActiveDialogueView activeDialogueView = null;
        if (playerDialogue.isInConversation()) {
            DialogueNode node = playerDialogue.currentNode();
            DialogueContext ctx = createPlayerDialogueContext();
            List<DialogueOptionView> optionViews = new ArrayList<>();
            for (DialogueOption opt : node.options()) {
                if (opt.visibilityCondition().isMet(ctx)) {
                    optionViews.add(new DialogueOptionView(
                            opt.id(),
                            opt.label(),
                            opt.availabilityCondition().isMet(ctx)
                    ));
                }
            }
            activeDialogueView = new ActiveDialogueView(
                    playerDialogue.speakerId().value(),
                    playerDialogue.speakerName(),
                    node.text(),
                    optionViews
            );
        }

        PlayerHudView hud = new PlayerHudView(
                playerId.value(),
                playerHealth.hp(),
                playerHealth.maxHp(),
                playerSurvival.stamina(),
                playerSurvival.maxStamina(),
                playerSurvival.corruption(),
                playerSurvival.maxCorruption(),
                playerSurvival.level(),
                playerSurvival.xp(),
                invViews,
                activeDialogueView
        );

        return new WorldSnapshot(
                tickNumber,
                map.width(),
                map.height(),
                immutableTileViews,
                entityViews,
                hud
        );
    }

    private static EntityKind mapKind(LogicalRole role) {
        return switch (role) {
            case PLAYER -> EntityKind.PLAYER;
            case ENEMY -> EntityKind.ENEMY;
            case NPC -> EntityKind.NPC;
            case LOOT -> EntityKind.LOOT;
            case PROP -> EntityKind.PROP;
        };
    }

    private static FacingDirection mapFacing(CompassDirection dir) {
        return switch (dir) {
            case N -> FacingDirection.N;
            case NE -> FacingDirection.NE;
            case E -> FacingDirection.E;
            case SE -> FacingDirection.SE;
            case S -> FacingDirection.S;
            case SW -> FacingDirection.SW;
            case W -> FacingDirection.W;
            case NW -> FacingDirection.NW;
        };
    }

    private static ActionState mapPosture(CombatPosture posture, boolean alive) {
        if (!alive) {
            return ActionState.DEAD;
        }
        return switch (posture) {
            case IDLE -> ActionState.IDLE;
            case MOVING -> ActionState.MOVING;
            case ATTACKING -> ActionState.ATTACKING;
            case INTERACTING -> ActionState.INTERACTING;
            case DEAD -> ActionState.DEAD;
        };
    }
}
