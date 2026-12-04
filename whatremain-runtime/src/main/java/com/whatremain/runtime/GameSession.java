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
import com.whatremain.inventory.event.ItemUseRejectedEvent;
import com.whatremain.inventory.event.ItemUsedEvent;
import com.whatremain.inventory.event.LevelUpEvent;
import com.whatremain.inventory.item.EquipmentSlot;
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
import com.whatremain.runtime.command.UseClassAbilityCommand;
import com.whatremain.runtime.command.UseInventorySlotCommand;
import com.whatremain.runtime.content.CampaignLevelFactory;
import com.whatremain.runtime.content.CampaignLevelFactory.CarriedPlayerState;
import com.whatremain.runtime.content.CampaignLevelFactory.LevelSetup;
import com.whatremain.runtime.content.CollectibleGlyphComponent;
import com.whatremain.runtime.content.CoreContentCatalog;
import com.whatremain.runtime.content.DemoScenarioFactory;
import com.whatremain.runtime.content.DemoScenarioFactory.DemoWorldSetup;
import com.whatremain.runtime.content.InteractiveShrineComponent;
import com.whatremain.runtime.content.LevelPortalComponent;
import com.whatremain.runtime.snapshot.ActionState;
import com.whatremain.runtime.snapshot.ActiveDialogueView;
import com.whatremain.runtime.snapshot.CharacterClassView;
import com.whatremain.runtime.snapshot.DialogueOptionView;
import com.whatremain.runtime.snapshot.EntityKind;
import com.whatremain.runtime.snapshot.EntityView;
import com.whatremain.runtime.snapshot.EquippedItemView;
import com.whatremain.runtime.snapshot.FacingDirection;
import com.whatremain.runtime.snapshot.ItemSlotView;
import com.whatremain.runtime.snapshot.PlayerHudView;
import com.whatremain.runtime.snapshot.StartingSkillView;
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

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Properties;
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
    private static final double AI_SLEEP_RADIUS = 18.0;

    private static final String SAVE_FORMAT_VERSION = "1";

    private final CoreContentCatalog catalog;
    private IsometricMap map;
    private EntityWorld world;
    private EntityId playerId;
    private final CharacterClassId playerClassId;
    private final boolean classicDemoMode;
    private final CommandQueue commandQueue;
    private final EventBus eventBus;
    private final Pathfinder pathfinder;
    private final CombatResolver combatResolver;
    private final HerebosBossController herebosBossController;
    private List<TileView> immutableTileViews;
    private final List<GameSystem> systems;

    private int currentCampaignLevel;
    private final int totalCampaignLevels;
    private String currentLevelTitle;
    private int requiredGlyphs;
    private int collectedGlyphs;
    private boolean campaignCompleted;
    private boolean herebosHallActive;
    private boolean herebosExitSpawned;
    private EntityId herebosExitEntityId;
    private double herebosExitTouchGraceSeconds;
    private int pendingTargetLevel;
    private boolean pendingHerebosEncounter;
    private boolean pendingLevelRestart;
    private LevelCheckpoint levelEntryCheckpoint;

    private long tickNumber;
    private double playerDirectionalGraceSeconds;
    private double classAbilityCooldownRemaining;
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
        this(catalog, map, world, playerId, CharacterClassId.PALADIN, true,
                1, 1, "Ruinas del Bastión Ceniza", 0, rng);
    }

    public GameSession(
            CoreContentCatalog catalog,
            IsometricMap map,
            EntityWorld world,
            EntityId playerId,
            CharacterClassId playerClassId,
            boolean classicDemoMode,
            RandomGenerator rng
    ) {
        this(catalog, map, world, playerId, playerClassId, classicDemoMode,
                1, classicDemoMode ? 1 : CampaignLevelFactory.TOTAL_CAMPAIGN_LEVELS,
                classicDemoMode ? "Ruinas del Bastión Ceniza" : "Nivel 1 — Umbral de Ceniza",
                0, rng);
    }

    private GameSession(
            CoreContentCatalog catalog,
            IsometricMap map,
            EntityWorld world,
            EntityId playerId,
            CharacterClassId playerClassId,
            boolean classicDemoMode,
            int currentCampaignLevel,
            int totalCampaignLevels,
            String currentLevelTitle,
            int requiredGlyphs,
            RandomGenerator rng
    ) {
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        this.map = Objects.requireNonNull(map, "map");
        this.world = Objects.requireNonNull(world, "world");
        this.playerId = Objects.requireNonNull(playerId, "playerId");
        this.playerClassId = Objects.requireNonNull(playerClassId, "playerClassId");
        this.classicDemoMode = classicDemoMode;
        this.currentCampaignLevel = Math.max(1, currentCampaignLevel);
        this.totalCampaignLevels = Math.max(1, totalCampaignLevels);
        this.currentLevelTitle = Objects.requireNonNull(currentLevelTitle, "currentLevelTitle");
        this.requiredGlyphs = Math.max(0, requiredGlyphs);
        this.commandQueue = new CommandQueue();
        this.eventBus = new EventBus();
        this.pathfinder = new AStarPathfinder();
        this.combatResolver = new CombatResolver(Objects.requireNonNull(rng, "rng"));
        this.herebosBossController = new HerebosBossController(
                this.catalog,
                this.eventBus,
                this.combatResolver,
                this.pathfinder,
                (killerId, xpReward) -> onEntityDefeated(this.playerId, killerId, xpReward));
        this.immutableTileViews = buildTileViews(map);

        registerCommandHandlers();
        this.systems = List.of(
                this::updateAiSystem,
                this::updateHerebosBossSystem,
                this::updateMovementSystem,
                this::updateCombatAndInteractionSystem,
                this::updateSurvivalSystem
        );
        this.herebosBossController.reset(this.map, this.world, this.playerId);
        this.levelEntryCheckpoint = captureLevelCheckpoint();
        this.cachedSnapshot = buildSnapshot();
    }

    /**
     * Returns all selectable ARPG classes in canonical display order {@code [MAGE, PALADIN, ROGUE]}.
     */
    public static List<CharacterClassView> availableClasses() {
        return CharacterClassCatalog.availableClasses();
    }

    /**
     * Creates a new 5-level campaign session starting at Level 1 for the chosen ARPG {@link CharacterClassId}.
     */
    public static GameSession createNewSession(CharacterClassId classId) {
        return createNewSession(classId, 1, new Random(42L));
    }

    public static GameSession createNewSession(CharacterClassId classId, RandomGenerator rng) {
        return createNewSession(classId, 1, rng);
    }

    public static GameSession createNewSession(CharacterClassId classId, int startLevel, RandomGenerator rng) {
        Objects.requireNonNull(classId, "classId");
        Objects.requireNonNull(rng, "rng");
        CoreContentCatalog catalog = new CoreContentCatalog();
        LevelSetup setup = CampaignLevelFactory.buildLevel(catalog, classId, startLevel, null);
        return new GameSession(
                catalog,
                setup.map(),
                setup.world(),
                setup.playerId(),
                classId,
                false,
                setup.levelNumber(),
                CampaignLevelFactory.TOTAL_CAMPAIGN_LEVELS,
                setup.levelTitle(),
                setup.requiredGlyphs(),
                rng
        );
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
        return new GameSession(catalog, setup.map(), setup.world(), setup.playerId(), CharacterClassId.PALADIN, true, rng);
    }

    public CharacterClassId playerClassId() {
        return playerClassId;
    }

    public int currentCampaignLevel() {
        return currentCampaignLevel;
    }

    public int totalCampaignLevels() {
        return totalCampaignLevels;
    }

    public int collectedGlyphs() {
        return collectedGlyphs;
    }

    public int requiredGlyphs() {
        return requiredGlyphs;
    }

    public boolean isCampaignCompleted() {
        return campaignCompleted;
    }

    public boolean isHerebosHallActive() {
        return herebosHallActive;
    }

    public double classAbilityCooldownRemaining() {
        return classAbilityCooldownRemaining;
    }

    /**
     * Advances the active campaign session to {@code targetLevel} (1..5), carrying over the player's
     * health, stats, survival progress, equipped gear, inventory, and narrative flags.
     */
    public void advanceToLevel(int targetLevel) {
        int clamped = Math.max(1, Math.min(totalCampaignLevels, targetLevel));
        int prevLevel = this.currentCampaignLevel;

        CarriedPlayerState carried = new CarriedPlayerState(
                world.requireComponent(playerId, HealthComponent.class),
                world.requireComponent(playerId, CombatStatsComponent.class),
                world.requireComponent(playerId, SurvivalStatsComponent.class),
                world.requireComponent(playerId, InventoryComponent.class),
                world.requireComponent(playerId, EquipmentComponent.class),
                world.requireComponent(playerId, ActiveDialogueComponent.class)
        );
        // Restore partial stamina and clear directional grace upon arriving at a new level
        carried.survival().restoreStamina(35);

        LevelSetup nextSetup = CampaignLevelFactory.buildLevel(catalog, playerClassId, clamped, carried);
        this.map = nextSetup.map();
        this.world = nextSetup.world();
        this.playerId = nextSetup.playerId();
        this.currentCampaignLevel = nextSetup.levelNumber();
        this.currentLevelTitle = nextSetup.levelTitle();
        this.requiredGlyphs = nextSetup.requiredGlyphs();
        this.collectedGlyphs = 0;
        this.herebosHallActive = false;
        this.herebosExitSpawned = false;
        this.herebosExitEntityId = null;
        this.herebosExitTouchGraceSeconds = 0.0;
        this.pendingHerebosEncounter = false;
        this.pendingLevelRestart = false;
        this.playerDirectionalGraceSeconds = 0.0;
        this.herebosBossController.reset(this.map, this.world, this.playerId);
        this.immutableTileViews = buildTileViews(this.map);
        this.levelEntryCheckpoint = captureLevelCheckpoint();

        eventBus.publish(new LevelTransitionedEvent(prevLevel, this.currentCampaignLevel, this.currentLevelTitle, false));
        this.cachedSnapshot = buildSnapshot();
    }

    /**
     * Transitions the session from Level 5 into the Golden Treasure Hall confrontation
     * against Herebos Fiel, emitting {@link HerebosEncounterTriggeredEvent} for the cutscene.
     */
    public void enterHerebosTreasureHall() {
        CarriedPlayerState carried = new CarriedPlayerState(
                world.requireComponent(playerId, HealthComponent.class),
                world.requireComponent(playerId, CombatStatsComponent.class),
                world.requireComponent(playerId, SurvivalStatsComponent.class),
                world.requireComponent(playerId, InventoryComponent.class),
                world.requireComponent(playerId, EquipmentComponent.class),
                world.requireComponent(playerId, ActiveDialogueComponent.class)
        );
        carried.survival().restoreStamina(45);

        LevelSetup hallSetup = CampaignLevelFactory.buildHerebosTreasureHall(catalog, playerClassId, carried);
        this.map = hallSetup.map();
        this.world = hallSetup.world();
        this.playerId = hallSetup.playerId();
        this.currentCampaignLevel = hallSetup.levelNumber();
        this.currentLevelTitle = hallSetup.levelTitle();
        this.requiredGlyphs = 0;
        this.collectedGlyphs = 0;
        this.herebosHallActive = true;
        this.herebosExitSpawned = false;
        this.herebosExitEntityId = null;
        this.herebosExitTouchGraceSeconds = 0.0;
        this.campaignCompleted = false;
        this.pendingTargetLevel = 0;
        this.pendingHerebosEncounter = false;
        this.pendingLevelRestart = false;
        this.playerDirectionalGraceSeconds = 0.0;
        this.herebosBossController.reset(this.map, this.world, this.playerId);
        this.immutableTileViews = buildTileViews(this.map);
        this.levelEntryCheckpoint = captureLevelCheckpoint();

        eventBus.publish(new HerebosEncounterTriggeredEvent(playerClassId));
        this.cachedSnapshot = buildSnapshot();
    }

    /**
     * Restarts the current level from its entry checkpoint when the player dies,
     * restoring full health and vigor, purging corruption, and resetting level entities.
     */
    public void restartCurrentLevel() {
        CarriedPlayerState restored = restoreFromCheckpoint(levelEntryCheckpoint);
        if (classicDemoMode) {
            DemoWorldSetup demoSetup = DemoScenarioFactory.buildDemo(catalog);
            this.map = demoSetup.map();
            this.world = demoSetup.world();
            this.playerId = demoSetup.playerId();
            applyRestoredStateToPlayer(this.world, this.playerId, restored);
        } else if (herebosHallActive) {
            LevelSetup hallSetup = CampaignLevelFactory.buildHerebosTreasureHall(
                    catalog, playerClassId, restored);
            this.map = hallSetup.map();
            this.world = hallSetup.world();
            this.playerId = hallSetup.playerId();
            this.currentCampaignLevel = hallSetup.levelNumber();
            this.currentLevelTitle = hallSetup.levelTitle();
            this.requiredGlyphs = 0;
        } else {
            LevelSetup levelSetup = CampaignLevelFactory.buildLevel(
                    catalog, playerClassId, currentCampaignLevel, restored);
            this.map = levelSetup.map();
            this.world = levelSetup.world();
            this.playerId = levelSetup.playerId();
            this.currentCampaignLevel = levelSetup.levelNumber();
            this.currentLevelTitle = levelSetup.levelTitle();
            this.requiredGlyphs = levelSetup.requiredGlyphs();
        }

        this.collectedGlyphs = 0;
        this.campaignCompleted = false;
        this.herebosExitSpawned = false;
        this.herebosExitEntityId = null;
        this.herebosExitTouchGraceSeconds = 0.0;
        this.pendingTargetLevel = 0;
        this.pendingHerebosEncounter = false;
        this.pendingLevelRestart = false;
        this.playerDirectionalGraceSeconds = 0.0;
        this.classAbilityCooldownRemaining = 0.0;
        this.staminaRegenAccumulator = 0.0;
        this.criticalCorruptionDotAccumulator = 0.0;
        this.herebosBossController.reset(this.map, this.world, this.playerId);
        this.immutableTileViews = buildTileViews(this.map);

        eventBus.publish(new LevelRestartedEvent(this.currentCampaignLevel, this.currentLevelTitle));
        eventBus.publish(new WorldInteractionNoticeEvent(
                this.playerId.value(),
                "☠ Has caído — Reiniciando " + this.currentLevelTitle));
        this.cachedSnapshot = buildSnapshot();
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

        if (classAbilityCooldownRemaining > 0.0 && clampedDt > 0.0) {
            classAbilityCooldownRemaining = Math.max(0.0, classAbilityCooldownRemaining - clampedDt);
        }

        commandQueue.processAll();

        SystemContext ctx = new SystemContext(world, commandQueue, eventBus, tickNumber);
        for (GameSystem system : systems) {
            system.update(ctx, clampedDt);
        }

        if (pendingLevelRestart) {
            pendingLevelRestart = false;
            pendingTargetLevel = 0;
            pendingHerebosEncounter = false;
            restartCurrentLevel();
        } else if (pendingHerebosEncounter) {
            pendingHerebosEncounter = false;
            enterHerebosTreasureHall();
        } else if (pendingTargetLevel > 0) {
            int dest = pendingTargetLevel;
            pendingTargetLevel = 0;
            advanceToLevel(dest);
        } else {
            cachedSnapshot = buildSnapshot();
        }
    }

    public WorldSnapshot snapshot() {
        return cachedSnapshot;
    }

    public List<GameEvent> drainEvents() {
        return eventBus.drainOutbound();
    }

    /**
     * Checks whether {@code saveFile} exists and contains an active, unfinished WhatRemain session.
     * Completed sessions cannot be continued; the player must start a new game.
     */
    public static boolean hasSavedSession(Path saveFile) {
        if (saveFile == null || !Files.isRegularFile(saveFile)) {
            return false;
        }
        Properties props = new Properties();
        try (Reader reader = Files.newBufferedReader(saveFile, StandardCharsets.UTF_8)) {
            props.load(reader);
            if (!SAVE_FORMAT_VERSION.equals(props.getProperty("whatremain.format"))) {
                return false;
            }
            if (Boolean.parseBoolean(props.getProperty("session.campaignCompleted", "false"))) {
                return false;
            }
            String classIdRaw = props.getProperty("player.classId");
            if (classIdRaw == null) {
                return false;
            }
            CharacterClassId.valueOf(classIdRaw.trim());
            return true;
        } catch (IOException | IllegalArgumentException ex) {
            return false;
        }
    }

    /**
     * Deletes {@code saveFile} when a run ends so the Main Menu disables {@code Continuar}
     * and only allows starting a new game.
     */
    public static void clearSavedSession(Path saveFile) {
        if (saveFile == null) {
            return;
        }
        try {
            Files.deleteIfExists(saveFile);
        } catch (IOException ignored) {
            // Ignore filesystem deletion failure; campaignCompleted check also blocks resuming
        }
    }

    /**
     * Saves player class, world coordinates, health, stamina, corruption, level, XP, equipment,
     * inventory slots, and narrative flags to a pure-Java UTF-8 {@code .properties} file.
     */
    public void saveToFile(Path saveFile) {
        Objects.requireNonNull(saveFile, "saveFile");
        TransformComponent tx = world.requireComponent(playerId, TransformComponent.class);
        HealthComponent health = world.requireComponent(playerId, HealthComponent.class);
        CombatStatsComponent combatStats = world.requireComponent(playerId, CombatStatsComponent.class);
        SurvivalStatsComponent survival = world.requireComponent(playerId, SurvivalStatsComponent.class);
        InventoryComponent inv = world.requireComponent(playerId, InventoryComponent.class);
        EquipmentComponent eq = world.requireComponent(playerId, EquipmentComponent.class);
        ActiveDialogueComponent dlg = world.requireComponent(playerId, ActiveDialogueComponent.class);

        Properties props = new Properties();
        props.setProperty("whatremain.format", SAVE_FORMAT_VERSION);
        props.setProperty("session.classicDemo", Boolean.toString(classicDemoMode));
        props.setProperty("session.campaignLevel", Integer.toString(currentCampaignLevel));
        props.setProperty("session.herebosHall", Boolean.toString(herebosHallActive));
        props.setProperty("session.collectedGlyphs", Integer.toString(collectedGlyphs));
        props.setProperty("session.campaignCompleted", Boolean.toString(campaignCompleted));
        props.setProperty("session.tickNumber", Long.toString(tickNumber));
        props.setProperty("player.classId", playerClassId.name());
        props.setProperty("player.worldX", Double.toString(tx.position().x()));
        props.setProperty("player.worldY", Double.toString(tx.position().y()));
        props.setProperty("player.worldZ", Double.toString(tx.position().z()));
        props.setProperty("player.facing", tx.facing().name());
        props.setProperty("player.hp", Integer.toString(health.hp()));
        props.setProperty("player.maxHp", Integer.toString(health.maxHp()));
        props.setProperty("player.baseAttack", Integer.toString(combatStats.baseAttackDamage()));
        props.setProperty("player.stamina", Integer.toString(survival.stamina()));
        props.setProperty("player.corruption", Integer.toString(survival.corruption()));
        props.setProperty("player.level", Integer.toString(survival.level()));
        props.setProperty("player.xp", Integer.toString(survival.xp()));

        List<String> slotTokens = new ArrayList<>();
        List<Optional<ItemStack>> slots = inv.allSlots();
        for (int i = 0; i < slots.size(); i++) {
            Optional<ItemStack> s = slots.get(i);
            if (s.isPresent()) {
                slotTokens.add(i + ":" + s.get().item().id() + ":" + s.get().quantity());
            }
        }
        props.setProperty("player.inventory", String.join(";", slotTokens));

        List<String> equippedTokens = new ArrayList<>();
        for (Map.Entry<EquipmentSlot, ItemDefinition> entry : eq.allEquipped().entrySet()) {
            equippedTokens.add(entry.getKey().name() + ":" + entry.getValue().id());
        }
        props.setProperty("player.equipped", String.join(";", equippedTokens));
        props.setProperty("player.flags", String.join(",", dlg.flags()));

        try {
            Path parent = saveFile.toAbsolutePath().getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            try (Writer writer = Files.newBufferedWriter(saveFile, StandardCharsets.UTF_8)) {
                props.store(writer, "WhatRemain Saved Game Session");
            }
        } catch (IOException ex) {
            throw new UncheckedIOException("Failed to write save file: " + saveFile, ex);
        }
    }

    /**
     * Loads a saved session from {@code saveFile}, returning {@link Optional#empty()} if missing or invalid.
     */
    public static Optional<GameSession> loadFromFile(Path saveFile) {
        if (!hasSavedSession(saveFile)) {
            return Optional.empty();
        }
        Properties props = new Properties();
        try (Reader reader = Files.newBufferedReader(saveFile, StandardCharsets.UTF_8)) {
            props.load(reader);

            CharacterClassId classId = CharacterClassId.valueOf(props.getProperty("player.classId").trim());
            boolean demoMode = Boolean.parseBoolean(props.getProperty("session.classicDemo", "false"));
            int savedCampaignLevel = Integer.parseInt(props.getProperty("session.campaignLevel", "1"));
            boolean savedHerebosHall = Boolean.parseBoolean(props.getProperty("session.herebosHall", "false"));
            GameSession session = demoMode
                    ? createDemoSession(new Random(42L))
                    : createNewSession(classId, savedCampaignLevel, new Random(42L));
            if (!demoMode && savedHerebosHall) {
                session.enterHerebosTreasureHall();
                session.drainEvents();
            }

            session.tickNumber = Long.parseLong(props.getProperty("session.tickNumber", "0"));
            session.collectedGlyphs = Integer.parseInt(props.getProperty("session.collectedGlyphs", "0"));
            session.campaignCompleted = Boolean.parseBoolean(props.getProperty("session.campaignCompleted", "false"));

            double wx = Double.parseDouble(props.getProperty("player.worldX"));
            double wy = Double.parseDouble(props.getProperty("player.worldY"));
            double wz = Double.parseDouble(props.getProperty("player.worldZ"));
            CompassDirection facing = CompassDirection.valueOf(props.getProperty("player.facing", "SE"));
            TransformComponent tx = session.world.requireComponent(session.playerId, TransformComponent.class);
            tx.setPosition(new WorldPos(wx, wy, wz));
            tx.setFacing(facing);

            int hp = Integer.parseInt(props.getProperty("player.hp"));
            int maxHp = Integer.parseInt(props.getProperty("player.maxHp"));
            session.world.addComponent(session.playerId, new HealthComponent(hp, maxHp, 0));

            String baseAttackStr = props.getProperty("player.baseAttack");
            if (baseAttackStr != null) {
                session.world.requireComponent(session.playerId, CombatStatsComponent.class)
                        .setBaseAttackDamage(Integer.parseInt(baseAttackStr));
            }

            int stamina = Integer.parseInt(props.getProperty("player.stamina"));
            int corruption = Integer.parseInt(props.getProperty("player.corruption"));
            int level = Integer.parseInt(props.getProperty("player.level"));
            int xp = Integer.parseInt(props.getProperty("player.xp"));
            SurvivalStatsComponent survival = session.world.requireComponent(session.playerId, SurvivalStatsComponent.class);
            survival.restoreSavedState(stamina, corruption, level, xp);

            InventoryComponent oldInv = session.world.requireComponent(session.playerId, InventoryComponent.class);
            InventoryComponent restoredInv = new InventoryComponent(oldInv.capacitySlots(), oldInv.maxCarryWeight());
            String invRaw = props.getProperty("player.inventory", "");
            if (!invRaw.isBlank()) {
                for (String token : invRaw.split(";")) {
                    String[] parts = token.split(":");
                    if (parts.length == 3) {
                        String itemId = parts[1];
                        int qty = Integer.parseInt(parts[2]);
                        session.catalog.items().find(itemId)
                                .ifPresent(itemDef -> restoredInv.addItem(itemDef, qty));
                    }
                }
            }
            session.world.addComponent(session.playerId, restoredInv);

            EquipmentComponent restoredEq = new EquipmentComponent();
            String eqRaw = props.getProperty("player.equipped", "");
            if (!eqRaw.isBlank()) {
                for (String token : eqRaw.split(";")) {
                    String[] parts = token.split(":");
                    if (parts.length == 2) {
                        session.catalog.items().find(parts[1]).ifPresent(itemDef -> {
                            if (itemDef.equipSlot().isPresent()) {
                                restoredEq.equip(itemDef);
                            }
                        });
                    }
                }
            }
            session.world.addComponent(session.playerId, restoredEq);

            ActiveDialogueComponent dlg = session.world.requireComponent(session.playerId, ActiveDialogueComponent.class);
            String flagsRaw = props.getProperty("player.flags", "");
            if (!flagsRaw.isBlank()) {
                for (String flag : flagsRaw.split(",")) {
                    if (!flag.isBlank()) {
                        dlg.addFlag(flag.trim());
                    }
                }
            }

            session.herebosBossController.reset(session.map, session.world, session.playerId);
            session.levelEntryCheckpoint = session.captureLevelCheckpoint();
            session.cachedSnapshot = session.buildSnapshot();
            return Optional.of(session);
        } catch (IOException | RuntimeException ex) {
            return Optional.empty();
        }
    }

    private void registerCommandHandlers() {
        commandQueue.registerHandler(MovePlayerToCommand.class, this::handleMovePlayerTo);
        commandQueue.registerHandler(MovePlayerDirectionCommand.class, this::handleMovePlayerDirection);
        commandQueue.registerHandler(AttackTargetCommand.class, this::handleAttackTarget);
        commandQueue.registerHandler(InteractWithEntityCommand.class, this::handleInteractWithEntity);
        commandQueue.registerHandler(UseInventorySlotCommand.class, this::handleUseInventorySlot);
        commandQueue.registerHandler(UseClassAbilityCommand.class, this::handleUseClassAbility);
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
        NavigationComponent nav = world.requireComponent(playerId, NavigationComponent.class);
        if (herebosBossController.isPlayerBuried()) {
            nav.stop();
            return;
        }
        TransformComponent transform = world.requireComponent(playerId, TransformComponent.class);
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
        if (herebosBossController.isPlayerBuried()) {
            nav.stop();
            playerDirectionalGraceSeconds = 0.0;
            return;
        }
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
        boolean isShrine = world.hasComponent(targetId, InteractiveShrineComponent.class);
        boolean isGlyph = world.hasComponent(targetId, CollectibleGlyphComponent.class);
        boolean isPortal = world.hasComponent(targetId, LevelPortalComponent.class);
        if (!isLoot && !isSpeaker && !isShrine && !isGlyph && !isPortal) {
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
        if (!canPlayerUseOrEquip(item)) {
            eventBus.publish(new ItemUseRejectedEvent(
                    playerId,
                    item.id(),
                    "Solo objetos compatibles con " + playerClassLabel() + " (" + item.displayName() + ")"));
            return;
        }

        HealthComponent health = world.requireComponent(playerId, HealthComponent.class);
        SurvivalStatsComponent survival = world.requireComponent(playerId, SurvivalStatsComponent.class);
        EquipmentComponent equipment = world.requireComponent(playerId, EquipmentComponent.class);
        ItemEffect fx = item.effect();

        if (item.category() == ItemCategory.CONSUMABLE) {
            if (fx.staminaCost() > 0 && survival.stamina() < fx.staminaCost()) {
                eventBus.publish(new ItemUseRejectedEvent(
                        playerId,
                        item.id(),
                        "Vigor insuficiente (" + fx.staminaCost() + " requerido para " + item.displayName() + ")"));
                return;
            }
            inv.removeOneFromSlot(cmd.slotIndex());
            if (fx.staminaCost() > 0) {
                survival.consumeStamina(fx.staminaCost());
            }
            health.heal(fx.healHp());
            survival.restoreStamina(fx.restoreStamina());
            if (fx.purgeCorruption() > 0) {
                int prev = survival.corruption();
                int purged = survival.purgeCorruption(fx.purgeCorruption());
                if (purged > 0) {
                    eventBus.publish(new CorruptionChangedEvent(playerId, prev, survival.corruption()));
                }
            }
            if (fx.areaArcaneDamage() > 0 && fx.areaRadius() > 0.0) {
                TransformComponent playerTx = world.requireComponent(playerId, TransformComponent.class);
                DamageType dmgType = item.isMagical() ? DamageType.ARCANE_BLIGHT : DamageType.PHYSICAL;
                int bonusAtk = equipment.totalBonusAttack() / 2;
                for (EntityId enemyId : findLivingEnemiesWithin(playerTx.position(), fx.areaRadius())) {
                    applyAbilityStrikeToEnemy(
                            enemyId,
                            new DamagePacket(playerId, dmgType, fx.areaArcaneDamage() + bonusAtk, 1, 0.25, 1.55)
                    );
                }
            }
            eventBus.publish(new ItemUsedEvent(playerId, item.id(), fx));
        } else if (item.equipSlot().isPresent()) {
            inv.removeOneFromSlot(cmd.slotIndex());
            Optional<ItemDefinition> previous = equipment.equip(item);
            previous.ifPresent(prevItem -> inv.addItem(prevItem, 1));
            eventBus.publish(new ItemUsedEvent(playerId, item.id(), fx));
        }
    }

    private boolean canPlayerUseOrEquip(ItemDefinition item) {
        if (!item.isUsable()) {
            return false;
        }
        if (classicDemoMode) {
            return item.allowedClassTags().isEmpty()
                    || item.allowedClassTags().contains(playerClassId.name());
        }
        boolean requiresMagicalOnly = (playerClassId == CharacterClassId.MAGE);
        return item.isUsableByClass(playerClassId.name(), requiresMagicalOnly);
    }

    private String playerClassLabel() {
        return classicDemoMode
                ? "Errante del Yermo"
                : CharacterClassCatalog.specificationFor(playerClassId).view().displayName();
    }

    private void handleUseClassAbility(UseClassAbilityCommand cmd) {
        if (!isPlayerAlive() || classAbilityCooldownRemaining > 1e-6) {
            return;
        }
        StartingSkillView skill = CharacterClassCatalog.specificationFor(playerClassId).view().startingSkill();
        SurvivalStatsComponent survival = world.requireComponent(playerId, SurvivalStatsComponent.class);
        if (survival.stamina() < skill.staminaCost()) {
            return;
        }

        survival.consumeStamina(skill.staminaCost());
        classAbilityCooldownRemaining = skill.cooldownSeconds();

        TransformComponent playerTx = world.requireComponent(playerId, TransformComponent.class);
        CombatActionComponent playerAction = world.requireComponent(playerId, CombatActionComponent.class);
        NavigationComponent playerNav = world.requireComponent(playerId, NavigationComponent.class);
        HealthComponent playerHealth = world.requireComponent(playerId, HealthComponent.class);
        int equipBonusAtk = world.getComponent(playerId, EquipmentComponent.class)
                .map(EquipmentComponent::totalBonusAttack)
                .orElse(0);

        playerNav.stop();
        playerAction.setPosture(CombatPosture.ATTACKING, 0.35);
        eventBus.publish(new ClassAbilityUsedEvent(playerId.value(), playerClassId, skill.skillId(), skill.name()));

        switch (playerClassId) {
            case MAGE -> {
                // Nova de Ceniza Arcana: AoE arcane explosion hitting all living enemies within 4.5 tiles
                for (EntityId enemyId : findLivingEnemiesWithin(playerTx.position(), 4.50)) {
                    applyAbilityStrikeToEnemy(
                            enemyId,
                            new DamagePacket(playerId, DamageType.ARCANE_BLIGHT, 34 + equipBonusAtk, 0, 0.30, 1.65)
                    );
                }
            }
            case PALADIN -> {
                // Égida Consagrada: self-heal + corruption purge + close-quarters sanctified shockwave
                playerHealth.heal(28);
                int prevCorr = survival.corruption();
                if (survival.purgeCorruption(25) > 0) {
                    eventBus.publish(new CorruptionChangedEvent(playerId, prevCorr, survival.corruption()));
                }
                for (EntityId enemyId : findLivingEnemiesWithin(playerTx.position(), 2.60)) {
                    applyAbilityStrikeToEnemy(
                            enemyId,
                            new DamagePacket(playerId, DamageType.PHYSICAL, 26 + equipBonusAtk, 3, 0.25, 1.50)
                    );
                }
            }
            case ROGUE -> {
                // Paso Sombrío: shadow-step adjacent to nearest living enemy within 5.5 tiles + guaranteed crit strike
                List<EntityId> nearby = findLivingEnemiesWithin(playerTx.position(), 5.50);
                if (!nearby.isEmpty()) {
                    EntityId targetId = nearby.getFirst();
                    TransformComponent targetTx = world.requireComponent(targetId, TransformComponent.class);
                    GridCoord targetGrid = targetTx.position().toGridCoord();
                    Set<GridCoord> blocked = collectBlockedTilesExcluding(playerId, null);

                    Optional<GridCoord> landing = targetGrid.neighbors8().stream()
                            .filter(c -> c.equals(playerTx.position().toGridCoord())
                                    || (map.isWalkable(c) && !blocked.contains(c)))
                            .min(Comparator.comparingDouble(c -> c.euclideanDistance(playerTx.position().toGridCoord())));

                    landing.ifPresent(destTile -> {
                        if (!herebosBossController.isPlayerBuried()) {
                            WorldPos oldPos = playerTx.position();
                            WorldPos newPos = destTile.toCenterWorldPos(map.tileAt(destTile).elevation());
                            if (oldPos.distanceTo3D(newPos) > 1e-5) {
                                playerTx.setPosition(newPos);
                                eventBus.publish(new EntityMovedEvent(playerId, oldPos, newPos));
                            }
                        }
                    });

                    playerTx.setFacing(CompassDirection.fromDelta(
                            targetTx.position().x() - playerTx.position().x(),
                            targetTx.position().y() - playerTx.position().y()
                    ));
                    applyAbilityStrikeToEnemy(
                            targetId,
                            new DamagePacket(playerId, DamageType.PHYSICAL, 28 + equipBonusAtk, 5, 1.0, 2.0)
                    );
                } else {
                    // Tactical forward shadow dash when cast out of combat
                    CompassDirection dir = playerTx.facing();
                    GridCoord candidate = new GridCoord(
                            playerTx.position().toGridCoord().col() + dir.dCol() * 2,
                            playerTx.position().toGridCoord().row() + dir.dRow() * 2
                    );
                    Set<GridCoord> blocked = collectBlockedTilesExcluding(playerId, null);
                    if (!herebosBossController.isPlayerBuried() && map.isWalkable(candidate) && !blocked.contains(candidate)) {
                        WorldPos oldPos = playerTx.position();
                        WorldPos newPos = candidate.toCenterWorldPos(map.tileAt(candidate).elevation());
                        playerTx.setPosition(newPos);
                        eventBus.publish(new EntityMovedEvent(playerId, oldPos, newPos));
                    }
                }
            }
        }
    }

    private List<EntityId> findLivingEnemiesWithin(WorldPos origin, double radius) {
        List<EntityId> matches = new ArrayList<>();
        for (EntityId id : world.entitiesWith(IdentityComponent.class, TransformComponent.class, HealthComponent.class)) {
            IdentityComponent identity = world.requireComponent(id, IdentityComponent.class);
            if (identity.role() != LogicalRole.ENEMY) {
                continue;
            }
            HealthComponent health = world.requireComponent(id, HealthComponent.class);
            if (!health.alive()) {
                continue;
            }
            TransformComponent tx = world.requireComponent(id, TransformComponent.class);
            if (origin.distanceTo2D(tx.position()) <= radius) {
                matches.add(id);
            }
        }
        matches.sort(Comparator.comparingDouble(
                id -> origin.distanceTo2D(world.requireComponent(id, TransformComponent.class).position())));
        return matches;
    }

    private void applyAbilityStrikeToEnemy(EntityId defenderId, DamagePacket packet) {
        HealthComponent defenderHealth = world.requireComponent(defenderId, HealthComponent.class);
        if (!defenderHealth.alive()) {
            return;
        }
        ResistanceProfile defenderRes = world.getComponent(defenderId, CombatStatsComponent.class)
                .map(CombatStatsComponent::resistances)
                .orElse(ResistanceProfile.none());
        DamageResolution res = combatResolver.resolveAndApply(packet, defenderRes, defenderHealth);
        eventBus.publish(new AttackExecutedEvent(playerId, defenderId, res, defenderHealth.hp()));

        if (res.lethal()) {
            onEntityDefeated(defenderId, playerId, defenderHealth.xpReward());
        }
    }

    private void onEntityDefeated(EntityId defenderId, EntityId killerId, int xpReward) {
        world.getComponent(defenderId, NavigationComponent.class).ifPresent(NavigationComponent::stop);
        world.getComponent(defenderId, CombatActionComponent.class).ifPresent(act -> {
            act.clearTargets();
            act.setPosture(CombatPosture.DEAD, 0.0);
        });
        eventBus.publish(new EntityDiedEvent(defenderId, killerId, xpReward));

        if (defenderId.equals(playerId)) {
            pendingLevelRestart = true;
            pendingTargetLevel = 0;
            pendingHerebosEncounter = false;
            return;
        }
        if (killerId.equals(playerId) && xpReward > 0) {
            grantPlayerXp(xpReward);
        }

        world.getComponent(defenderId, IdentityComponent.class).ifPresent(identity -> {
            if (CampaignLevelFactory.HEREBOS_ARCHETYPE_ID.equals(identity.archetypeId()) && !herebosExitSpawned) {
                herebosExitSpawned = true;
                herebosExitEntityId = CampaignLevelFactory.spawnHerebosCenterExit(world, map);
                TransformComponent pTx = world.requireComponent(playerId, TransformComponent.class);
                TransformComponent exTx = world.requireComponent(herebosExitEntityId, TransformComponent.class);
                herebosExitTouchGraceSeconds = pTx.position().distanceTo2D(exTx.position()) <= 1.05 ? 0.85 : 0.0;
                HerebosFinalWordsEvent finalWords = HerebosFinalWordsEvent.forClass(playerClassId);
                eventBus.publish(finalWords);
                eventBus.publish(new WorldInteractionNoticeEvent(
                        playerId.value(),
                        "✦ ¡Herebos Fiel ha caído! Toca el Portal de Salida en el centro del salón"));
            }
        });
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
            if (herebosBossController.controlsEntity(enemyId)) {
                continue;
            }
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
            // Spatial AI sleep optimization on large maps: distant idle enemies skip LoS & A*
            if (ai.state() == AiState.IDLE && distToPlayer > AI_SLEEP_RADIUS) {
                continue;
            }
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

    private void updateHerebosBossSystem(SystemContext ctx, double dt) {
        if (herebosBossController.update(dt, id -> collectBlockedTilesExcluding(id, null))) {
            this.immutableTileViews = buildTileViews(this.map);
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
        double mult = herebosBossController.effectiveMoveSpeedMultiplier(entityId);
        if (mult <= 0.0) {
            return 0.0;
        }
        double adjusted = baseSpeed * mult;
        if (!entityId.equals(playerId)) {
            return adjusted;
        }
        InventoryComponent inv = world.requireComponent(playerId, InventoryComponent.class);
        return inv.isEncumbered() ? adjusted * 0.55 : adjusted;
    }

    private void updateCombatAndInteractionSystem(SystemContext ctx, double dt) {
        for (EntityId entityId : world.entitiesWith(CombatStatsComponent.class)) {
            world.requireComponent(entityId, CombatStatsComponent.class).tickCooldown(dt);
        }
        for (EntityId entityId : world.entitiesWith(CombatActionComponent.class)) {
            world.requireComponent(entityId, CombatActionComponent.class).tickTimer(dt);
        }

        if (herebosExitTouchGraceSeconds > 0.0) {
            herebosExitTouchGraceSeconds = Math.max(0.0, herebosExitTouchGraceSeconds - dt);
        }
        if (herebosHallActive
                && herebosExitSpawned
                && !campaignCompleted
                && isPlayerAlive()
                && herebosExitTouchGraceSeconds <= 1e-6
                && herebosExitEntityId != null
                && world.exists(herebosExitEntityId)) {
            TransformComponent playerTx = world.requireComponent(playerId, TransformComponent.class);
            TransformComponent exitTx = world.requireComponent(herebosExitEntityId, TransformComponent.class);
            if (playerTx.position().distanceTo2D(exitTx.position()) <= 1.05) {
                completeRunViaHerebosExit();
            }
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
                } else if (!herebosBossController.isPlayerBuried()) {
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
            } else if (attackerId.equals(playerId) && !herebosBossController.isPlayerBuried()) {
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

        world.getComponent(targetId, InteractiveShrineComponent.class).ifPresent(shrine -> {
            if (shrine.consumed()) {
                return;
            }
            shrine.markConsumed();
            HealthComponent health = world.requireComponent(playerId, HealthComponent.class);
            CombatStatsComponent stats = world.requireComponent(playerId, CombatStatsComponent.class);
            SurvivalStatsComponent survival = world.requireComponent(playerId, SurvivalStatsComponent.class);

            switch (shrine.blessingKind()) {
                case VITALITY -> {
                    health.increaseMaxHp(shrine.magnitude());
                    health.heal(health.maxHp());
                    eventBus.publish(new WorldInteractionNoticeEvent(
                            playerId.value(),
                            "✦ Bendición de Vitalidad: +" + shrine.magnitude() + " Salud Máxima y curación total"));
                }
                case MIGHT -> {
                    stats.setBaseAttackDamage(stats.baseAttackDamage() + shrine.magnitude());
                    survival.restoreStamina(45);
                    eventBus.publish(new WorldInteractionNoticeEvent(
                            playerId.value(),
                            "✦ Bendición de Poder: +" + shrine.magnitude() + " Daño Base y +45 Vigor"));
                }
                case PURITY -> {
                    int prev = survival.corruption();
                    int purged = survival.purgeCorruption(shrine.magnitude());
                    if (purged > 0) {
                        eventBus.publish(new CorruptionChangedEvent(playerId, prev, survival.corruption()));
                    }
                    health.heal(35);
                    survival.restoreStamina(40);
                    eventBus.publish(new WorldInteractionNoticeEvent(
                            playerId.value(),
                            "✦ Altar Purificador: -" + purged + " Corrupción, +35 Salud y +40 Vigor"));
                }
            }
        });

        world.getComponent(targetId, CollectibleGlyphComponent.class).ifPresent(glyph -> {
            if (glyph.collected()) {
                return;
            }
            glyph.markCollected();
            collectedGlyphs++;
            SurvivalStatsComponent survival = world.requireComponent(playerId, SurvivalStatsComponent.class);
            survival.restoreStamina(glyph.staminaBonus());
            if (glyph.xpReward() > 0) {
                grantPlayerXp(glyph.xpReward());
            }
            eventBus.publish(new WorldInteractionNoticeEvent(
                    playerId.value(),
                    "❖ Glifo Rúnico recogido (" + collectedGlyphs + "/" + requiredGlyphs + ")  +" + glyph.xpReward() + " XP"));
        });

        world.getComponent(targetId, LevelPortalComponent.class).ifPresent(portal -> {
            if (collectedGlyphs < portal.requiredGlyphs()) {
                eventBus.publish(new WorldInteractionNoticeEvent(
                        playerId.value(),
                        "⚠ Sello cerrado: reúne " + portal.requiredGlyphs() + " Glifos Rúnicos ("
                                + collectedGlyphs + "/" + portal.requiredGlyphs() + ")"));
                return;
            }
            if (portal.requiresBossDefeat() && isCampaignBossAlive()) {
                eventBus.publish(new WorldInteractionNoticeEvent(
                        playerId.value(),
                        "⚠ Sello real activo: derrota antes al Arconte Malakor"));
                return;
            }
            if (portal.finalVictoryAltar()) {
                if (herebosHallActive) {
                    completeRunViaHerebosExit();
                } else if (!pendingHerebosEncounter) {
                    pendingHerebosEncounter = true;
                }
            } else {
                pendingTargetLevel = portal.targetLevel();
            }
        });
    }

    private void completeRunViaHerebosExit() {
        if (campaignCompleted) {
            return;
        }
        campaignCompleted = true;
        world.getComponent(playerId, NavigationComponent.class).ifPresent(NavigationComponent::stop);
        eventBus.publish(new LevelTransitionedEvent(
                currentCampaignLevel,
                currentCampaignLevel,
                "Partida finalizada",
                true));
    }

    private boolean isCampaignBossAlive() {
        for (EntityId id : world.entitiesWith(IdentityComponent.class, HealthComponent.class)) {
            IdentityComponent identity = world.requireComponent(id, IdentityComponent.class);
            if (CampaignLevelFactory.BOSS_ARCHETYPE_ID.equals(identity.archetypeId())) {
                if (world.requireComponent(id, HealthComponent.class).alive()) {
                    return true;
                }
            }
        }
        return false;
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

        // Stamina / vigor cost for player attacks (magical & heavy gear consume extra vigor)
        if (attackerId.equals(playerId)) {
            int equipStaminaCost = world.getComponent(playerId, EquipmentComponent.class)
                    .map(EquipmentComponent::totalAttackStaminaCost)
                    .orElse(0);
            int swingVigorCost = classicDemoMode ? 6 : Math.max(4, equipStaminaCost);
            SurvivalStatsComponent surv = world.requireComponent(playerId, SurvivalStatsComponent.class);
            if (!classicDemoMode && playerClassId == CharacterClassId.MAGE && surv.stamina() < swingVigorCost) {
                attackerStats.triggerCooldown();
                eventBus.publish(new ItemUseRejectedEvent(
                        playerId,
                        "mage_ash_staff",
                        "Sin vigor suficiente para canalizar ataque mágico (" + swingVigorCost + " requerido)"));
                return;
            }
            surv.consumeStamina(swingVigorCost);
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
            onEntityDefeated(defenderId, attackerId, defenderHealth.xpReward());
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
                    pendingLevelRestart = true;
                    pendingTargetLevel = 0;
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
        int livingEnemies = 0;
        for (EntityId id : world.entitiesWith(IdentityComponent.class, TransformComponent.class)) {
            IdentityComponent identity = world.requireComponent(id, IdentityComponent.class);
            TransformComponent tx = world.requireComponent(id, TransformComponent.class);

            // Hide loot containers, shrines, and glyphs once consumed so visual world updates cleanly
            Optional<LootContainerComponent> lootOpt = world.getComponent(id, LootContainerComponent.class);
            if (lootOpt.isPresent() && lootOpt.get().opened() && lootOpt.get().isEmpty()) {
                continue;
            }
            Optional<InteractiveShrineComponent> shrineOpt = world.getComponent(id, InteractiveShrineComponent.class);
            if (shrineOpt.isPresent() && shrineOpt.get().consumed()) {
                continue;
            }
            Optional<CollectibleGlyphComponent> glyphOpt = world.getComponent(id, CollectibleGlyphComponent.class);
            if (glyphOpt.isPresent() && glyphOpt.get().collected()) {
                continue;
            }

            Optional<HealthComponent> healthOpt = world.getComponent(id, HealthComponent.class);
            int hp = healthOpt.map(HealthComponent::hp).orElse(1);
            int maxHp = healthOpt.map(HealthComponent::maxHp).orElse(1);
            boolean alive = healthOpt.map(HealthComponent::alive).orElse(true);
            if (identity.role() == LogicalRole.ENEMY && alive) {
                livingEnemies++;
            }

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
                        canPlayerUseOrEquip(stack.item())
                ));
            }
        }

        EquipmentComponent playerEq = world.requireComponent(playerId, EquipmentComponent.class);
        List<EquippedItemView> equippedViews = new ArrayList<>();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            playerEq.equippedIn(slot).ifPresent(item -> equippedViews.add(new EquippedItemView(
                    slotLabelEs(slot),
                    item.id(),
                    item.displayName(),
                    item.effect().bonusAttack(),
                    item.effect().bonusArmor(),
                    item.effect().staminaCost()
            )));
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
                activeDialogueView,
                playerClassLabel(),
                equippedViews,
                currentCampaignLevel,
                totalCampaignLevels,
                currentLevelTitle,
                collectedGlyphs,
                requiredGlyphs,
                livingEnemies,
                campaignCompleted,
                herebosBossController.isPlayerBuried(),
                herebosBossController.playerBuriedSecondsRemaining(),
                herebosBossController.activeBossName(),
                herebosBossController.bossHp(),
                herebosBossController.bossMaxHp(),
                herebosBossController.bossPhase(),
                herebosBossController.activeAbilityBannerEs()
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

    private static String slotLabelEs(EquipmentSlot slot) {
        return switch (slot) {
            case MAIN_HAND -> "Arma";
            case OFF_HAND -> "Mano izq.";
            case BODY_ARMOR -> "Armadura";
            case RELIC_TALISMAN -> "Reliquia";
        };
    }

    private LevelCheckpoint captureLevelCheckpoint() {
        HealthComponent health = world.requireComponent(playerId, HealthComponent.class);
        CombatStatsComponent stats = world.requireComponent(playerId, CombatStatsComponent.class);
        SurvivalStatsComponent survival = world.requireComponent(playerId, SurvivalStatsComponent.class);
        InventoryComponent inv = world.requireComponent(playerId, InventoryComponent.class);
        EquipmentComponent eq = world.requireComponent(playerId, EquipmentComponent.class);
        ActiveDialogueComponent dlg = world.requireComponent(playerId, ActiveDialogueComponent.class);

        List<String> equippedIds = new ArrayList<>();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            eq.equippedIn(slot).ifPresent(item -> equippedIds.add(item.id()));
        }

        List<SavedStack> invStacks = new ArrayList<>();
        for (Optional<ItemStack> stackOpt : inv.allSlots()) {
            stackOpt.ifPresent(s -> invStacks.add(new SavedStack(s.item().id(), s.quantity())));
        }

        return new LevelCheckpoint(
                health.maxHp(),
                stats.baseAttackDamage(),
                stats.damageType(),
                stats.attackRange(),
                stats.attackCooldownSeconds(),
                stats.critChance(),
                stats.critMultiplier(),
                stats.armorPenetration(),
                stats.resistances(),
                inv.capacitySlots(),
                inv.maxCarryWeight(),
                survival.maxStamina(),
                survival.maxCorruption(),
                survival.level(),
                survival.xp(),
                List.copyOf(equippedIds),
                List.copyOf(invStacks),
                Set.copyOf(dlg.flags())
        );
    }

    private CarriedPlayerState restoreFromCheckpoint(LevelCheckpoint cp) {
        HealthComponent health = new HealthComponent(cp.maxHp(), cp.maxHp(), 0);
        CombatStatsComponent combatStats = new CombatStatsComponent(
                cp.baseAttackDamage(),
                cp.damageType(),
                cp.attackRange(),
                cp.attackCooldownSeconds(),
                cp.critChance(),
                cp.critMultiplier(),
                cp.armorPenetration(),
                cp.resistances()
        );
        SurvivalStatsComponent survival = new SurvivalStatsComponent(cp.maxStamina(), cp.maxCorruption(), cp.level());
        survival.restoreSavedState(cp.maxStamina(), 0, cp.level(), cp.xp());

        InventoryComponent inv = new InventoryComponent(cp.capacitySlots(), cp.maxCarryWeight());
        for (SavedStack s : cp.inventoryStacks()) {
            catalog.items().find(s.itemId()).ifPresent(item -> inv.addItem(item, s.quantity()));
        }

        EquipmentComponent eq = new EquipmentComponent();
        for (String itemId : cp.equippedItemIds()) {
            catalog.items().find(itemId).ifPresent(item -> {
                if (item.equipSlot().isPresent()) {
                    eq.equip(item);
                }
            });
        }

        ActiveDialogueComponent dlg = new ActiveDialogueComponent();
        for (String flag : cp.dialogueFlags()) {
            dlg.addFlag(flag);
        }

        return new CarriedPlayerState(health, combatStats, survival, inv, eq, dlg);
    }

    private static void applyRestoredStateToPlayer(
            EntityWorld targetWorld, EntityId targetPlayerId, CarriedPlayerState restored) {
        targetWorld.addComponent(targetPlayerId, restored.health());
        targetWorld.addComponent(targetPlayerId, restored.combatStats());
        targetWorld.addComponent(targetPlayerId, restored.survival());
        targetWorld.addComponent(targetPlayerId, restored.inventory());
        targetWorld.addComponent(targetPlayerId, restored.equipment());
        targetWorld.addComponent(targetPlayerId, restored.dialogue());
    }

    private record SavedStack(String itemId, int quantity) {
    }

    private record LevelCheckpoint(
            int maxHp,
            int baseAttackDamage,
            DamageType damageType,
            double attackRange,
            double attackCooldownSeconds,
            double critChance,
            double critMultiplier,
            int armorPenetration,
            ResistanceProfile resistances,
            int capacitySlots,
            double maxCarryWeight,
            int maxStamina,
            int maxCorruption,
            int level,
            int xp,
            List<String> equippedItemIds,
            List<SavedStack> inventoryStacks,
            Set<String> dialogueFlags
    ) {
    }
}
