# 01 — Arquitectura Modular y Diseño de la Capa Lógica (`WhatRemain`)

> **Propósito del documento**: Definir la arquitectura de módulos (Maven + JPMS), la matriz estricta de dependencias y el diseño detallado de interfaces, componentes, eventos y sistemas de dominio para **WhatRemain** — un ARPG/CRPG 2D isométrico post-apocalíptico de fantasía oscura inspirado en *Fallout* y *Diablo*, construido en **Java 21** con separación hexagonal absoluta respecto a **JavaFX**.

---

## 1. Principios Rectores de Arquitectura

El diseño de **WhatRemain** parte de una invariante arquitectónica innegociable:

> **Regla de Oro de Aislamiento**: Ningún módulo de simulación o dominio (`kernel`, `world`, `combat`, `inventory`, `dialogue`, `runtime`) puede importar, referenciar ni depender transitivamente de `javafx.*` ni `org.openjfx.*`. Toda la lógica del juego debe ejecutarse al 100 % en modo *headless* desde pruebas unitarias JUnit 5, simulaciones deterministas por lotes o servidores dedicados futuros.

Para garantizar esta propiedad en tiempo de compilación (y no solo por disciplina del equipo), la arquitectura combina tres mecanismos complementarios:

1. **Modularización física en Maven (`whatremain-parent`) + Java Platform Module System (`module-info.java`)**: El compilador `javac` rechaza cualquier intento de importar tipos de `javafx.*` en los módulos lógicos y bloquea el acceso desde `whatremain-javafx` hacia componentes mutables internos de `world`, `combat`, `inventory` o `dialogue`.
2. **Frontera Hexagonal estilo CQRS en Tiempo Real (`GameSession`)**:
   - **Entrada (Comandos)**: La capa visual traduce eventos de ratón/teclado a registros de valor puros (`GameCommand`) encolados mediante `GameSession.submit(GameCommand)`.
   - **Salida de Estado (Read-Model Inmutable)**: Tras cada paso de simulación `GameSession.tick(deltaSeconds)`, el motor proyecta un `WorldSnapshot` profundamente inmutable (`Java records` + `List.copyOf`) listo para ser ordenado y dibujado sin bloqueos ni riesgo de mutación accidental.
   - **Salida de Hechos Transitorios (Eventos de Dominio)**: Efectos efímeros (golpes críticos, muerte de criaturas, adquisición de botín, inicio/fin de diálogo, subida de nivel) se exponen mediante `GameSession.drainEvents()` para disparar efectos visuales (VFX), texto flotante de combate o sonido (SFX) en la capa JavaFX.
3. **Determinismo Inyectable**: Toda aleatoriedad de combate o botín recibe un `java.util.random.RandomGenerator` explícito y las colecciones del mundo (`EntityWorld`) preservan orden determinista de inserción (`LinkedHashSet` / `LinkedHashMap`), permitiendo tests unitarios exactos al milisegundo y reproducibilidad de partidas.

---

## 2. Entregable 1: Estructura de Módulos, Paquetes y Dependencias

### 2.1 Árbol de Módulos Maven y Paquetes Java

El repositorio multi-módulo se organiza bajo el agregador `com.whatremain:whatremain-parent:0.1.0-SNAPSHOT` con `<maven.compiler.release>21</maven.compiler.release>`:

```text
what-remain/
├── pom.xml                                   # Agregador padre de los 7 módulos Maven/JPMS
├── docs/
│   ├── 01-modulos-y-capa-logica.md           # Este documento (Módulos + Capa Lógica)
│   ├── 02-javafx-e-isometrico.md             # Integración JavaFX + Renderizado Isométrico 2D
│   └── 03-fases-tradeoffs-y-testing.md       # Plan por Fases, Trade-offs y Estrategia de Testing
│
├── whatremain-kernel/                        # Módulo base sin dependencias (java.base únicamente)
│   └── src/main/java/
│       ├── module-info.java                  # module com.whatremain.kernel
│       └── com/whatremain/kernel/
│           ├── ecs/                          # EntityId, Component, EntityWorld, SystemContext, GameSystem
│           ├── command/                      # GameCommand, CommandQueue
│           ├── event/                        # GameEvent, EventBus
│           └── asset/                        # AssetId, Definition<ID>, DefinitionRegistry<ID, T>
│
├── whatremain-world/                         # Espacio lógico isométrico, colisiones, LoS y A*
│   └── src/main/java/
│       ├── module-info.java                  # module com.whatremain.world
│       └── com/whatremain/world/
│           ├── coord/                        # GridCoord, WorldPos, CompassDirection (8 rumbos)
│           ├── map/                          # TerrainDefinition, LogicalTile, IsometricMap
│           ├── pathfinding/                  # Pathfinder, AStarPathfinder
│           ├── component/                    # IdentityComponent, LogicalRole, TransformComponent, NavigationComponent
│           └── event/                        # EntityMovedEvent
│
├── whatremain-combat/                        # Pipeline de daño, resistencias, cooldowns e IA táctica
│   └── src/main/java/
│       ├── module-info.java                  # module com.whatremain.combat
│       └── com/whatremain/combat/
│           ├── damage/                       # DamageType, DamagePacket, ResistanceProfile, DamageResolution, CombatResolver
│           ├── component/                    # HealthComponent, CombatStatsComponent, CombatActionComponent,
│           │                                 # CombatPosture, AiBehaviorComponent, AiState
│           └── event/                        # AttackExecutedEvent, EntityDiedEvent
│
├── whatremain-inventory/                     # Ítems, equipamiento, peso, supervivencia (corrupción) y XP
│   └── src/main/java/
│       ├── module-info.java                  # module com.whatremain.inventory
│       └── com/whatremain/inventory/
│           ├── item/                         # ItemCategory, EquipmentSlot, ItemEffect, ItemDefinition, ItemStack
│           ├── component/                    # InventoryComponent, EquipmentComponent, LootContainerComponent
│           ├── survival/                     # SurvivalStatsComponent
│           └── event/                        # ItemAcquiredEvent, ItemUsedEvent, CorruptionChangedEvent, LevelUpEvent
│
├── whatremain-dialogue/                      # Grafos de diálogo ramificados basados en condiciones y efectos
│   └── src/main/java/
│       ├── module-info.java                  # module com.whatremain.dialogue
│       └── com/whatremain/dialogue/
│           ├── model/                        # DialogueContext, DialogueCondition, DialogueEffect (sealed),
│           │                                 # DialogueOption, DialogueNode, DialogueTree
│           ├── component/                    # DialogueSpeakerComponent, ActiveDialogueComponent
│           └── event/                        # DialogueStartedEvent, DialogueOptionSelectedEvent, DialogueEndedEvent
│
├── whatremain-runtime/                       # Fachada hexagonal, orquestación de sistemas y snapshots
│   └── src/main/java/
│       ├── module-info.java                  # module com.whatremain.runtime
│       └── com/whatremain/runtime/
│           ├── GameSession.java              # Puerto primario: submit(), tick(), snapshot(), drainEvents()
│           ├── command/                      # MovePlayerToCommand, MovePlayerDirectionCommand, AttackTargetCommand,
│           │                                 # InteractWithEntityCommand, UseInventorySlotCommand, ChooseDialogueOptionCommand
│           ├── snapshot/                     # WorldSnapshot, TileView, EntityView, EntityKind, FacingDirection,
│           │                                 # ActionState, PlayerHudView, ItemSlotView, ActiveDialogueView, DialogueOptionView
│           └── content/                      # Paquete interno NO exportado: CoreContentCatalog, DemoScenarioFactory
│
└── whatremain-javafx/                        # Adaptador visual 2D isométrico y UI en JavaFX
    └── src/main/java/
        ├── module-info.java                  # module com.whatremain.javafx
        └── com/whatremain/javafx/...         # Proyección 2:1, Canvas Painter's Algorithm, Input, HUD, Assets visuales
```

### 2.2 Responsabilidades por Módulo

| Módulo Maven | Módulo JPMS | Responsabilidad Única |
| :--- | :--- | :--- |
| `whatremain-kernel` | `com.whatremain.kernel` | Primitivas fundacionales: contenedor ECS tipado (`EntityWorld`), cola de intenciones (`CommandQueue`), bus síncrono/buffer de salida (`EventBus`) y registros de definiciones lógicas (`AssetId`, `DefinitionRegistry`). Depende exclusivamente de `java.base`. |
| `whatremain-world` | `com.whatremain.world` | Geometría lógica continua (`WorldPos`) y discreta (`GridCoord`), topología de mapa con elevación discreta (`IsometricMap`), prevención de *corner-cutting* diagonal, línea de visión (Bresenham supercover con interpolación de altura) y navegación A* de 8 direcciones con obstáculos dinámicos (`AStarPathfinder`). |
| `whatremain-combat` | `com.whatremain.combat` | Cálculo determinista de daño (`CombatResolver`) combinando Umbral de Armadura estilo *Fallout* con resistencias elementales/arcanas estilo *Diablo* (`ResistanceProfile`), enfriamientos de ataque (`CombatStatsComponent`), estados de acción (`CombatPosture`) y máquina de estados finitos de IA hostil (`AiBehaviorComponent`). |
| `whatremain-inventory` | `com.whatremain.inventory` | Catálogo de objetos (`ItemDefinition`), inventario indexado con apilamiento y límite de carga física (`InventoryComponent`), ranuras de equipo con bonificadores (`EquipmentComponent`), contenedores de botín en el mundo (`LootContainerComponent`) y bucle de supervivencia/progresión (`SurvivalStatsComponent`: estamina, corrupción radiológica/arcana, nivel y XP). |
| `whatremain-dialogue` | `com.whatremain.dialogue` | Árboles de conversación dirigidos (`DialogueTree`, `DialogueNode`, `DialogueOption`) evaluados contra un puerto abstracto `DialogueContext` mediante predicados composicionales (`DialogueCondition`) y efectos declarativos sellados (`DialogueEffect`), evitando acoplar diálogos con inventario o combate. |
| `whatremain-runtime` | `com.whatremain.runtime` | Ensamblador de dominio y fachada hexagonal (`GameSession`). Registra manejadores de comandos, ejecuta el pipeline ordenado de `GameSystem`s en cada `tick(dt)`, coordina interacciones transversales (saqueo, bonos de equipo en combate, efectos de diálogo) y construye `WorldSnapshot`s inmutables. **Oculta** los módulos internos a la vista. |
| `whatremain-javafx` | `com.whatremain.javafx` | Adaptador primario/secundario de interfaz gráfica: `AnimationTimer`, conversión matemática pantalla $\leftrightarrow$ mundo isométrico 2:1 (`64x32`), ordenamiento topológico *Painter's Algorithm*, traducción de ratón/WASD a `GameCommand`, renderizado en `Canvas`, HUD superpuesto y catálogo de sprites/sonidos. |

### 2.3 Separación de la Gestión de Recursos: Definiciones Lógicas vs. Activos Visuales

Un error clásico en juegos 2D hechos en JavaFX consiste en colocar instancias de `javafx.scene.image.Image` o rutas de hojas de sprites dentro de `Terrain`, `Item` o `Monster`. En **WhatRemain**, la **gestión de recursos** se divide estrictamente en dos planos unidos únicamente por identificadores simbólicos inmutables (`AssetId` / `String id`):

1. **Plano Lógico (`whatremain-kernel` + módulos de dominio + `CoreContentCatalog`)**:
   - Define `AssetId(String namespace, String key)` (ej. `terrain:blighted_mire`, `item:relic_blade`) y el catálogo genérico `DefinitionRegistry<ID, T extends Definition<ID>>`.
   - `TerrainDefinition` declara propiedades **exclusivamente mecánicas**: `walkable`, `blocksSight`, `corruptionHazardPerSecond` y su `AssetId` simbólico.
   - `ItemDefinition` declara peso (`unitWeight`), tamaño máximo de pila (`maxStack`), ranura (`Optional<EquipmentSlot>`) y modificadores numéricos (`ItemEffect`).
   - Se carga en milisegundos en memoria sin tocar tarjeta gráfica, sistema de audio ni hilo de UI.
2. **Plano de Presentación (`whatremain-javafx`)**:
   - `VisualAssetCatalog` / `VisualAssetManager` recibe los identificadores presentes en `WorldSnapshot` (`TileView.terrainId()`, `EntityView.archetypeId()`, `EntityView.facing()`, `EntityView.actionState()`, `ItemSlotView.itemId()`) y en `List<GameEvent>`.
   - Resuelve perezosamente (*lazy loading* + caché en RAM/VRAM) regiones de *sprite atlases*, generadores procedurales *fallback* para prototipado sin archivos externos, fuentes tipográficas y clips de audio.
   - Permite cambiar *skins*, resoluciones HD o incluso reemplazar JavaFX por LibGDX/LWJGL o un cliente terminal ASCII sin modificar **ni una sola línea** de los 6 módulos lógicos.

### 2.4 Matriz Explícita de Dependencias Permitidas y Grafo JPMS

La tabla siguiente define las dependencias permitidas ($\checkmark$), transitivas ($\checkmark_T$) y estrictamente prohibidas ($\times$):

| Módulo Origen $\downarrow$ \ Destino $\rightarrow$ | `kernel` | `world` | `combat` | `inventory` | `dialogue` | `runtime` | `javafx.*` / `whatremain-javafx` |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| **`whatremain-kernel`** | — | $\times$ | $\times$ | $\times$ | $\times$ | $\times$ | **$\times$ PROHIBIDO** |
| **`whatremain-world`** | $\checkmark_T$ | — | $\times$ | $\times$ | $\times$ | $\times$ | **$\times$ PROHIBIDO** |
| **`whatremain-combat`** | $\checkmark_T$ | $\checkmark$ | — | $\times$ | $\times$ | $\times$ | **$\times$ PROHIBIDO** |
| **`whatremain-inventory`** | $\checkmark_T$ | $\times$ | $\times$ | — | $\times$ | $\times$ | **$\times$ PROHIBIDO** |
| **`whatremain-dialogue`** | $\checkmark_T$ | $\times$ | $\times$ | $\times$ | — | $\times$ | **$\times$ PROHIBIDO** |
| **`whatremain-runtime`** | $\checkmark_T$ | $\checkmark$ | $\checkmark$ | $\checkmark$ | $\checkmark$ | — | **$\times$ PROHIBIDO** |
| **`whatremain-javafx`** | $\checkmark$ *(vía runtime)* | $\times$ *(encapsulado)* | $\times$ *(encapsulado)* | $\times$ *(encapsulado)* | $\times$ *(encapsulado)* | $\checkmark$ | $\checkmark$ (`javafx.controls`, `javafx.graphics`) |

> [!IMPORTANT]
> Observa cómo `whatremain-inventory` y `whatremain-dialogue` ni siquiera dependen de `whatremain-world` ni de `whatremain-combat`, manteniendo un grafo acíclico ancho y de bajo acoplamiento. Además, `whatremain-runtime` utiliza `requires` **no transitivo** hacia `world`, `combat`, `inventory` y `dialogue`: por tanto, `whatremain-javafx` **no tiene visibilidad JPMS** sobre `EntityWorld`, `HealthComponent` ni `IsometricMap`, haciendo imposible romper la arquitectura por accidente desde la capa visual.

```mermaid
flowchart TD
    subgraph UI["Capa de Presentación y Adaptadores (Solo aquí existe JavaFX)"]
        JFX["whatremain-javafx<br/>(Canvas Isométrico 2:1, Input, HUD, Assets Visuales)"]
        OPENJFX["org.openjfx:javafx-controls / javafx-graphics"]
        JFX --> OPENJFX
    end

    subgraph CORE["Capa Lógica Pura (Java 21 Estándar — CERO dependencias javafx.*)"]
        RT["whatremain-runtime<br/>(GameSession, Commands, WorldSnapshot, Orquestación)"]
        WLD["whatremain-world<br/>(WorldPos, GridCoord, IsometricMap, LoS, A*)"]
        CMB["whatremain-combat<br/>(DamagePacket, ResistanceProfile, CombatResolver, IA)"]
        INV["whatremain-inventory<br/>(Items, Equipment, Loot, Survival/Corrupción, XP)"]
        DLG["whatremain-dialogue<br/>(DialogueTree, Condition, Sealed Effects)"]
        KRN["whatremain-kernel<br/>(ECS Tipado, CommandQueue, EventBus, AssetId, Registries)"]

        RT -->|requires| WLD
        RT -->|requires| CMB
        RT -->|requires| INV
        RT -->|requires| DLG
        RT -->|requires transitive| KRN

        CMB -->|requires| WLD
        CMB -->|requires transitive| KRN
        WLD -->|requires transitive| KRN
        INV -->|requires transitive| KRN
        DLG -->|requires transitive| KRN
    end

    JFX ==>|"Único puerto: GameCommand / WorldSnapshot / GameEvent"| RT
```

#### Descriptores `module-info.java` Exactos de Frontera

```java
// whatremain-kernel/src/main/java/module-info.java
module com.whatremain.kernel {
    exports com.whatremain.kernel.ecs;
    exports com.whatremain.kernel.command;
    exports com.whatremain.kernel.event;
    exports com.whatremain.kernel.asset;
}

// whatremain-runtime/src/main/java/module-info.java
module com.whatremain.runtime {
    requires transitive com.whatremain.kernel;
    requires com.whatremain.world;
    requires com.whatremain.combat;
    requires com.whatremain.inventory;
    requires com.whatremain.dialogue;

    exports com.whatremain.runtime;
    exports com.whatremain.runtime.command;
    exports com.whatremain.runtime.snapshot;
    // Nota: com.whatremain.runtime.content NO se exporta (encapsulación fuerte)
}
```

---

## 3. Entregable 2: Interfaces y Clases Principales de la Capa Lógica

### 3.1 Modelo de Entidades: ECS Híbrido Tipado vs. Herencia OOP Clásica

En un RPG estilo *Fallout*/*Diablo* proliferan combinaciones transversales de capacidades: un superviviente humano, un necrófago hostil, un comerciante mutante que puede volverse hostil, un brasero destructible que bloquea paso o un relicario saqueable.

| Criterio | Jerarquía OOP Clásica (`Entity -> Actor -> Monster`) | ECS Ligero Tipado (`WhatRemain`) | ECS Puro Orientado a Datos (ByteBuffers/Archetypes) |
| :--- | :--- | :--- | :--- |
| **Flexibilidad composicional** | Baja: sufre el problema del diamante (¿un cofre trampa destructible hereda de `Prop`, `Loot` o `Actor`?). | **Alta**: basta adjuntar `TransformComponent` + `LootContainerComponent` + `HealthComponent` a cualquier `EntityId`. | Muy alta, pero exige generación de código o tablas de arquetipos complejas. |
| **Claridad e idiomaticidad en Java 21** | Alta al inicio; se degrada con clases base gigantes (`God Object`). | **Óptima**: usa `records`, genéricos seguros (`Class<C>`) y colecciones deterministas sin *boilerplate*. | Baja: sacrifica legibilidad y depuración por micro-optimizaciones innecesarias para $< 5\,000$ entidades. |
| **Aislamiento entre módulos** | Malo: la clase `Actor` acaba conociendo inventario, diálogo y combate a la vez. | **Excelente**: cada módulo define sus propios `Component`s sin tocar una clase central `Entity`. | Bueno, pero complejo de serializar entre módulos JPMS. |

#### Contratos Principales en `com.whatremain.kernel.ecs`

- [EntityId.java](file:///C:/Opens/what-remain/whatremain-kernel/src/main/java/com/whatremain/kernel/ecs/EntityId.java): `public record EntityId(long value) implements Comparable<EntityId>` — identificador opaco positivo (`value > 0`).
- [Component.java](file:///C:/Opens/what-remain/whatremain-kernel/src/main/java/com/whatremain/kernel/ecs/Component.java): Interfaz marcadora para estado lógico puro.
- [EntityWorld.java](file:///C:/Opens/what-remain/whatremain-kernel/src/main/java/com/whatremain/kernel/ecs/EntityWorld.java): Almacén tipado `Map<Class<? extends Component>, Map<EntityId, Component>>` con orden determinista (`LinkedHashSet` / `LinkedHashMap`). Operaciones clave:
  - `EntityId createEntity()` / `boolean destroyEntity(EntityId)` / `boolean exists(EntityId)`
  - `<C extends Component> void addComponent(EntityId, C)`
  - `<C extends Component> Optional<C> getComponent(EntityId, Class<C>)` y `C requireComponent(EntityId, Class<C>)`
  - `List<EntityId> entitiesWith(Class<? extends Component>... componentTypes)` — selecciona el almacén más pequeño como pivote para intersección rápida $O(\min |S_i|)$.
- [SystemContext.java](file:///C:/Opens/what-remain/whatremain-kernel/src/main/java/com/whatremain/kernel/ecs/SystemContext.java) y [GameSystem.java](file:///C:/Opens/what-remain/whatremain-kernel/src/main/java/com/whatremain/kernel/ecs/GameSystem.java):
  ```java
  @FunctionalInterface
  public interface GameSystem {
      void update(SystemContext context, double deltaSeconds);
  }
  ```

---

### 3.2 Comunicación Desacoplada: `CommandQueue` + `EventBus` + `WorldSnapshot`

#### Por qué NO usar Estado Mutable Compartido ni `javafx.beans.value.ObservableValue`

Vincular directamente propiedades `SimpleIntegerProperty` / `ObservableList` del modelo con controles JavaFX produce cuatro problemas graves en videojuegos:

1. **Contaminación de dependencias**: Introduce `javafx.base` en el dominio, rompiendo JPMS puro y obligando a cargar dependencias de UI en servidores o tests.
2. **Tormentas de *listeners* a mitad de tick**: Si durante el cálculo de una explosión el HP cambia tres veces (daño base, escudo, rebote), los *listeners* de UI se disparan con estados intermedios inconsistentes o provocan re-entrada (`ConcurrentModificationException`).
3. **Acoplamiento temporal e imposibilidad de multihilo**: Los `ObservableValue` de JavaFX deben notificarse en el *JavaFX Application Thread*; mover la simulación a un hilo dedicado en fases avanzadas requeriría reescribir todo el dominio.
4. **Dificultad para *Replay*, Red y Guardado**: Un flujo explícito de `GameCommand`s entrantes y `WorldSnapshot`s salientes es trivial de grabar, testear y transportar.

#### Flujo Completo de un Tick de Simulación

```mermaid
sequenceDiagram
    participant JFX as whatremain-javafx<br/>(Input + Canvas + HUD)
    participant GS as GameSession<br/>(whatremain-runtime)
    participant CQ as CommandQueue<br/>(whatremain-kernel)
    participant SYS as Pipeline GameSystem<br/>(AI -> Move -> Combat -> Survival)
    participant EB as EventBus<br/>(whatremain-kernel)

    JFX->>GS: submit(new AttackTargetCommand(enemyId))
    GS->>CQ: enqueue(command)
    Note over JFX,GS: Bucle fijo (ej. FIXED_DT = 1/60 s)
    JFX->>GS: tick(deltaSeconds)
    GS->>CQ: processAll() (actualiza intenciones/rutas A*)
    GS->>SYS: update(SystemContext, clampedDt)
    SYS->>EB: publish(AttackExecutedEvent / EntityDiedEvent / ...)
    GS->>GS: buildSnapshot() -> WorldSnapshot inmutable
    JFX->>GS: snapshot()
    GS-->>JFX: WorldSnapshot (tiles, entities, playerHud)
    JFX->>GS: drainEvents()
    GS-->>JFX: List<GameEvent> (VFX, daño flotante, SFX)
```

#### Contratos de Entrada (`com.whatremain.kernel.command` y `com.whatremain.runtime.command`)

- [GameCommand.java](file:///C:/Opens/what-remain/whatremain-kernel/src/main/java/com/whatremain/kernel/command/GameCommand.java) y [CommandQueue.java](file:///C:/Opens/what-remain/whatremain-kernel/src/main/java/com/whatremain/kernel/command/CommandQueue.java): Cola FIFO con despacho tipado `registerHandler(Class<C>, Consumer<C>)`.
- Registros de comando expuestos por `whatremain-runtime`:
  - `MovePlayerToCommand(double targetWorldX, double targetWorldY)` — calcula ruta A* hacia la celda caminable objetivo (o vecina más cercana si se clica un muro/obstáculo).
  - `MovePlayerDirectionCommand(double dx, double dy)` — vector continuo para movimiento directo WASD con deslizamiento lateral contra muros (*wall sliding*).
  - `AttackTargetCommand(long targetEntityId)` — aproxima automáticamente por A* si está fuera de alcance y ejecuta golpes respetando enfriamiento.
  - `InteractWithEntityCommand(long targetEntityId)` — aproxima por A* y abre un `LootContainerComponent` o inicia conversación con un `DialogueSpeakerComponent`.
  - `UseInventorySlotCommand(int slotIndex)` — consume un ítem curativo/purificador o equipa un arma/armadura devolviendo la pieza previa al inventario.
  - `ChooseDialogueOptionCommand(String optionId)` — valida condiciones en el diálogo activo, ejecuta sus `DialogueEffect`s y transiciona al nodo siguiente (o cierra conversación).

#### Contratos de Salida (`com.whatremain.runtime.snapshot` y `com.whatremain.kernel.event`)

- [WorldSnapshot.java](file:///C:/Opens/what-remain/whatremain-runtime/src/main/java/com/whatremain/runtime/snapshot/WorldSnapshot.java):
  ```java
  public record WorldSnapshot(
          long tickNumber,
          int mapWidth,
          int mapHeight,
          List<TileView> tiles,
          List<EntityView> entities,
          PlayerHudView playerHud
  )
  ```
- Vistas inmutables que componen el snapshot:
  - [TileView.java](file:///C:/Opens/what-remain/whatremain-runtime/src/main/java/com/whatremain/runtime/snapshot/TileView.java): `(int col, int row, int elevation, String terrainId, boolean walkable, boolean blocksSight)` — cacheada de forma inmutable mientras no cambie la topología del terreno, evitando asignaciones innecesarias por fotograma.
  - [EntityView.java](file:///C:/Opens/what-remain/whatremain-runtime/src/main/java/com/whatremain/runtime/snapshot/EntityView.java): `(long id, String archetypeId, String displayName, EntityKind kind, double worldX, double worldY, double worldZ, FacingDirection facing, ActionState actionState, int hp, int maxHp, boolean alive)`.
  - Enumeraciones de contrato visual: `EntityKind { PLAYER, ENEMY, NPC, LOOT, PROP }`, `FacingDirection { N, NE, E, SE, S, SW, W, NW }`, `ActionState { IDLE, MOVING, ATTACKING, INTERACTING, DEAD }`.
  - [PlayerHudView.java](file:///C:/Opens/what-remain/whatremain-runtime/src/main/java/com/whatremain/runtime/snapshot/PlayerHudView.java), [ItemSlotView.java](file:///C:/Opens/what-remain/whatremain-runtime/src/main/java/com/whatremain/runtime/snapshot/ItemSlotView.java), [ActiveDialogueView.java](file:///C:/Opens/what-remain/whatremain-runtime/src/main/java/com/whatremain/runtime/snapshot/ActiveDialogueView.java) y [DialogueOptionView.java](file:///C:/Opens/what-remain/whatremain-runtime/src/main/java/com/whatremain/runtime/snapshot/DialogueOptionView.java).

---

### 3.3 Diseño Interno de los Módulos de Dominio

```mermaid
classDiagram
    class GameSession {
        +createDemoSession() GameSession
        +submit(GameCommand) void
        +tick(double deltaSeconds) void
        +snapshot() WorldSnapshot
        +drainEvents() List~GameEvent~
    }

    class EntityWorld {
        +createEntity() EntityId
        +addComponent(EntityId, Component) void
        +getComponent(EntityId, Class) Optional
        +entitiesWith(Class...) List~EntityId~
    }

    class IsometricMap {
        +width() int
        +height() int
        +tileAt(int, int) LogicalTile
        +canStep(GridCoord, GridCoord) boolean
        +hasLineOfSight(GridCoord, GridCoord) boolean
    }

    class AStarPathfinder {
        +findPath(IsometricMap, GridCoord, GridCoord, Set~GridCoord~) List~GridCoord~
    }

    class CombatResolver {
        +resolveAndApply(DamagePacket, ResistanceProfile, HealthComponent) DamageResolution
    }

    class InventoryComponent {
        +addItem(ItemDefinition, int) int
        +removeOneFromSlot(int) Optional~ItemDefinition~
        +totalWeight() double
        +isEncumbered() boolean
    }

    class DialogueTree {
        +id() String
        +rootNodeId() String
        +nodeOrThrow(String) DialogueNode
    }

    GameSession --> EntityWorld
    GameSession --> IsometricMap
    GameSession --> AStarPathfinder
    GameSession --> CombatResolver
    GameSession --> DialogueTree
    EntityWorld o-- InventoryComponent
```

#### A. Mundo Isométrico Lógico (`whatremain-world`)

1. **Coordenadas desacopladas de píxeles**:
   - [GridCoord.java](file:///C:/Opens/what-remain/whatremain-world/src/main/java/com/whatremain/world/coord/GridCoord.java): Celda entera `(col, row)` con distancias Manhattan, Chebyshev y Euclídea.
   - [WorldPos.java](file:///C:/Opens/what-remain/whatremain-world/src/main/java/com/whatremain/world/coord/WorldPos.java): Posición continua 3D `(x, y, z)` donde cada celda `(col, row)` abarca $[col, col+1) \times [row, row+1)$ con centro en $(col + 0.5, row + 0.5)$ y `z` igual a la elevación lógica. Ни `WorldPos` ni `IsometricMap` conocen constantes como `64x32 px`.
   - [CompassDirection.java](file:///C:/Opens/what-remain/whatremain-world/src/main/java/com/whatremain/world/coord/CompassDirection.java): Cuantización trigonométrica (`atan2`) en 8 octantes (`N, NE, E, SE, S, SW, W, NW`).
2. **Topología, Elevación y Línea de Visión ([IsometricMap.java](file:///C:/Opens/what-remain/whatremain-world/src/main/java/com/whatremain/world/map/IsometricMap.java))**:
   - `canStep(from, to)` exige que el destino sea caminable, que el desnivel $|\Delta z| \le 1$ (`MAX_CLIMBABLE_ELEVATION_DELTA`) — obligando a subir terrazas elevadas mediante rampas — y prohíbe el *corner-cutting* diagonal si cualquiera de las dos celdas ortogonales adyacentes está bloqueada o presenta un acantilado $|\Delta z| > 1$.
   - `hasLineOfSight(from, to)` traza un rayo Bresenham *supercover* interpolando la cota visual entre `startEye = z0 + 1.0` y `endEye = z1 + 1.0`, bloqueando la visión ante muros (`blocksSight = true`) o desniveles intermedios que superen la línea óptica.
3. **Pathfinding A* ([AStarPathfinder.java](file:///C:/Opens/what-remain/whatremain-world/src/main/java/com/whatremain/world/pathfinding/AStarPathfinder.java))**:
   - Heurística octil admisible: $h(\Delta x, \Delta y) = (\Delta x + \Delta y) + (\sqrt{2} - 2)\min(\Delta x, \Delta y)$.
   - Coste cardinal $1.0$, diagonal $\sqrt{2}$ más penalización por escalón de altura ($+0.35 \cdot |\Delta z|$) para preferir caminos llanos cuando son equivalentes, respetando un conjunto `Set<GridCoord> dynamicBlocked` de entidades vivas que ocupan casilla.

#### B. Combate Táctico e Inteligencia Artificial (`whatremain-combat`)

1. **Pipeline Híbrido de Daño ([CombatResolver.java](file:///C:/Opens/what-remain/whatremain-combat/src/main/java/com/whatremain/combat/damage/CombatResolver.java))**:
   - Canales en [DamageType.java](file:///C:/Opens/what-remain/whatremain-combat/src/main/java/com/whatremain/combat/damage/DamageType.java): `PHYSICAL`, `FIRE`, `RADIATION`, `ARCANE_BLIGHT`.
   - Orden exacto de resolución sobre un [DamagePacket.java](file:///C:/Opens/what-remain/whatremain-combat/src/main/java/com/whatremain/combat/damage/DamagePacket.java):
     1. Tirada crítica determinista (`rng.nextDouble() < critChance`) multiplicando por `critMultiplier`.
     2. Si el canal es `PHYSICAL`, resta el Umbral de Armadura neto $\max(0, \text{armor} - \text{armorPenetration})$ (inspiración *Fallout*), garantizando al menos $1.0$ punto pre-resistencia.
     3. Aplica el multiplicador porcentual $(1 - R_{\text{tipo}})$ de [ResistanceProfile.java](file:///C:/Opens/what-remain/whatremain-combat/src/main/java/com/whatremain/combat/damage/ResistanceProfile.java) acotado a $[-0.50, +0.85]$ (vulnerabilidades hasta $+50\%$ de daño extra, tope de mitigación del $85\%$ estilo *Diablo*).
     4. Descuenta HP en [HealthComponent.java](file:///C:/Opens/what-remain/whatremain-combat/src/main/java/com/whatremain/combat/component/HealthComponent.java) y emite `AttackExecutedEvent` (más `EntityDiedEvent` si resulta letal).
2. **IA Hostil con Línea de Visión y Correa (*Leash*) ([AiBehaviorComponent.java](file:///C:/Opens/what-remain/whatremain-combat/src/main/java/com/whatremain/combat/component/AiBehaviorComponent.java))**:
   - Máquina de estados `IDLE -> CHASE -> ATTACK -> RETURN_HOME`: un enemigo solo entra en `CHASE` si el jugador está dentro de `aggroRange` **y** existe línea de visión (`map.hasLineOfSight`), recalculando A* con enfriamiento de *repath* (`0.45 s`) para no saturar CPU, y regresando a `homeTile` si se aleja más allá de `leashRange`.

#### C. Inventario, Supervivencia y Progresión (`whatremain-inventory`)

- [InventoryComponent.java](file:///C:/Opens/what-remain/whatremain-inventory/src/main/java/com/whatremain/inventory/component/InventoryComponent.java): Fusiona primero en pilas parciales existentes (`quantity < maxStack`) y después ocupa ranuras libres. Calcula `totalWeight()` y activa sobrecarga (`isEncumbered()`) cuando supera `maxCarryWeight`, reduciendo la velocidad efectiva de desplazamiento en el mundo al $55\%$.
- [EquipmentComponent.java](file:///C:/Opens/what-remain/whatremain-inventory/src/main/java/com/whatremain/inventory/component/EquipmentComponent.java): Gestiona `EnumMap<EquipmentSlot, ItemDefinition>` (`MAIN_HAND`, `OFF_HAND`, `BODY_ARMOR`, `RELIC_TALISMAN`) sumando `totalBonusAttack()` y `totalBonusArmor()` dinámicamente al resolver combates.
- [SurvivalStatsComponent.java](file:///C:/Opens/what-remain/whatremain-inventory/src/main/java/com/whatremain/inventory/survival/SurvivalStatsComponent.java): Modela estamina (consumida al atacar y regenerada pasivamente), acumulación fraccional continua de **corrupción arcana/radiológica** al pisar terrenos contaminados (`blighted_mire`) o recibir impactos `ARCANE_BLIGHT` — aplicando daño vital continuo al alcanzar el umbral crítico `100/100` — y progresión de niveles (`gainXp`, incrementando HP máximo y ataque base junto con `LevelUpEvent`).

#### D. Diálogos Ramificados sin Acoplamiento (`whatremain-dialogue`)

- [DialogueContext.java](file:///C:/Opens/what-remain/whatremain-dialogue/src/main/java/com/whatremain/dialogue/model/DialogueContext.java) actúa como puerto invertido: `hasFlag(String)`, `hasItem(String, int)` y `stat(String)`. `GameSession` inyecta una implementación ligera en tiempo de evaluación sin que `whatremain-dialogue` conozca `InventoryComponent` ni `SurvivalStatsComponent`.
- Cada [DialogueOption.java](file:///C:/Opens/what-remain/whatremain-dialogue/src/main/java/com/whatremain/dialogue/model/DialogueOption.java) separa `visibilityCondition` (¿se muestra la línea en el cuadro de diálogo?) de `availabilityCondition` (¿está habilitada para elegirse o aparece bloqueada por requisito incumplido, al estilo *Fallout*?).
- [DialogueEffect.java](file:///C:/Opens/what-remain/whatremain-dialogue/src/main/java/com/whatremain/dialogue/model/DialogueEffect.java) es una `sealed interface` de Java 21 cuyas variantes (`SetFlagEffect`, `GrantItemEffect`, `ConsumeItemEffect`, `GrantXpEffect`, `ModifyCorruptionEffect`, `HealPlayerEffect`) se procesan exhaustivamente mediante *pattern matching* en `switch` dentro de `GameSession`.

#### E. Orquestación Determinista por Tick (`whatremain-runtime`)

En [GameSession.java](file:///C:/Opens/what-remain/whatremain-runtime/src/main/java/com/whatremain/runtime/GameSession.java), cada invocación a `tick(double deltaSeconds)` acota `deltaSeconds` a `0.25 s` (protección contra *spiral of death*) y ejecuta estrictamente cinco etapas secuenciales:

1. **`commandQueue.processAll()`**: Aplica todas las órdenes recibidas desde el último tick.
2. **`updateAiSystem`**: Actualiza percepción LoS, estados `AiState` y rutas de persecución/retorno de enemigos.
3. **`updateMovementSystem`**: Avanza *waypoints* A* o movimiento continuo con *wall sliding*, sincroniza `worldZ` con la elevación de la celda pisada, emite `EntityMovedEvent` y cierra diálogos si el jugador se aleja del interlocutor.
4. **`updateCombatAndInteractionSystem`**: Descuenta enfriamientos, ejecuta saqueos/aperturas de diálogo al llegar al rango de interacción y resuelve ataques cuerpo a cuerpo/arcanos otorgando XP.
5. **`updateSurvivalSystem` + `buildSnapshot()`**: Aplica peligros ambientales de terreno, regeneración de estamina, daño por corrupción crítica y ensambla el nuevo `WorldSnapshot` inmutable.

#### F. Clases Jugables ARPG, Habilidades Iniciales y Persistencia (`whatremain-runtime`)

- **Catálogo Centralizado de Clases ([CharacterClassCatalog.java](file:///C:/Opens/what-remain/whatremain-runtime/src/main/java/com/whatremain/runtime/CharacterClassCatalog.java) y [CharacterClassId.java](file:///C:/Opens/what-remain/whatremain-runtime/src/main/java/com/whatremain/runtime/CharacterClassId.java))**:
  - `GameSession.availableClasses()` expone en orden `[MAGE, PALADIN, ROGUE]` registros inmutables [CharacterClassView.java](file:///C:/Opens/what-remain/whatremain-runtime/src/main/java/com/whatremain/runtime/snapshot/CharacterClassView.java) con barras normalizadas `0..100` ([CharacterStatsBarView.java](file:///C:/Opens/what-remain/whatremain-runtime/src/main/java/com/whatremain/runtime/snapshot/CharacterStatsBarView.java)) y habilidad inicial ([StartingSkillView.java](file:///C:/Opens/what-remain/whatremain-runtime/src/main/java/com/whatremain/runtime/snapshot/StartingSkillView.java)).
  - `GameSession.createNewSession(CharacterClassId)` instancia al superviviente con `archetypeId` específico (`player_mage`, `player_paladin`, `player_rogue`), estadísticas reales diferenciadas y alcance/velocidad propios, manteniendo `GameSession.createDemoSession()` intacto.
- **Ejecución de Habilidad de Clase ([UseClassAbilityCommand.java](file:///C:/Opens/what-remain/whatremain-runtime/src/main/java/com/whatremain/runtime/command/UseClassAbilityCommand.java))**:
  - Valida vigor disponible y enfriamiento (`classAbilityCooldownRemaining()`), emite [ClassAbilityUsedEvent.java](file:///C:/Opens/what-remain/whatremain-runtime/src/main/java/com/whatremain/runtime/ClassAbilityUsedEvent.java) y ejecuta:
    - **Mago (*Nova de Ceniza Arcana*)**: Explosión `ARCANE_BLIGHT` en área (`4.5` celdas) contra todos los enemigos vivos cercanos.
    - **Paladín (*Égida Consagrada*)**: Curación inmediata, purga de corrupción (`CorruptionChangedEvent`) y onda de choque física cercana.
    - **Ladrón (*Paso Sombrío*)**: Desplazamiento instantáneo junto al enemigo hostil más próximo (`EntityMovedEvent`) seguido de cuchillada con golpe crítico garantizado.
- **Persistencia Ligera en Java Puro (`saveToFile` / `loadFromFile` / `hasSavedSession`)**:
  - Serializa y restaura en formato UTF-8 `.properties` (`java.util.Properties`, cero dependencias externas ni de UI) la clase elegida, coordenadas `(worldX, worldY, worldZ)`, orientación, HP/HP máx., vigor, corrupción, nivel, XP, equipamiento, inventario y banderas narrativas para alimentar el flujo **Continuar** del Menú Principal.
