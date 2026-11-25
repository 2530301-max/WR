# 03 — Plan de Implementación por Fases, Trade-offs Arquitectónicos y Estrategia de Testing

> **Proyecto:** `WhatRemain` — ARPG / RPG Táctico Isométrico 2D Post-Apocalíptico de Fantasía Oscura (inspirado en *Fallout* y *Diablo*)  
> **Stack:** Java (JPMS + Records + Sealed Types) + Maven Multi-Módulo + JavaFX (`whatremain-javafx` desacoplado de la lógica pura)  
> **Alcance del documento:** Entregable 5 (hoja de ruta incremental ordenada por dependencias desde el prototipo jugable mínimo), análisis comparativo de decisiones arquitectónicas clave y catálogo verificable de pruebas unitarias y de arquitectura.

---

## Índice

1. [Plan de Implementación por Fases Ordenado por Dependencias](#1-plan-de-implementación-por-fases-ordenado-por-dependencias)
   - [1.1 Filosofía de Entrega Incremental y Reglas de Dependencia](#11-filosofía-de-entrega-incremental-y-reglas-de-dependencia)
   - [1.2 Grafo de Dependencias entre Módulos y Fases](#12-grafo-de-dependencias-entre-módulos-y-fases)
   - [1.3 Matriz de Evolución de Módulos por Fase](#13-matriz-de-evolución-de-módulos-por-fase)
   - [1.4 Fase 1 — Prototipo Jugable Mínimo ("Vertical Architectural Slice")](#14-fase-1--prototipo-jugable-mínimo-vertical-architectural-slice)
   - [1.5 Fase 2 — Mundo Isométrico Avanzado, Pathfinding y Niebla de Guerra](#15-fase-2--mundo-isométrico-avanzado-pathfinding-y-niebla-de-guerra)
   - [1.6 Fase 3 — Sistema de Combate, IA y Supervivencia](#16-fase-3--sistema-de-combate-ia-y-supervivencia)
   - [1.7 Fase 4 — Inventario, Equipamiento y Progresión RPG](#17-fase-4--inventario-equipamiento-y-progresión-rpg)
   - [1.8 Fase 5 — Diálogos Ramificados, Misiones y Persistencia](#18-fase-5--diálogos-ramificados-misiones-y-persistencia)
   - [1.9 Fase 6 — Pipeline de Recursos Visuales, Audio, Iluminación 2D y Pulido](#19-fase-6--pipeline-de-recursos-visuales-audio-iluminación-2d-y-pulido)
2. [Decisiones de Diseño Clave y Trade-offs Arquitectónicos](#2-decisiones-de-diseño-clave-y-trade-offs-arquitectónicos)
   - [2.1 ECS Ligero Tipado vs. Jerarquía OOP Clásica vs. ECS Puro Orientado a Datos (Archetype)](#21-ecs-ligero-tipado-vs-jerarquía-oop-clásica-vs-ecs-puro-orientado-a-datos-archetype)
   - [2.2 Command Queue + Snapshot Inmutable + Domain Events vs. Observer / JavaFX Observable Binding](#22-command-queue--snapshot-inmutable--domain-events-vs-observer--javafx-observable-binding)
   - [2.3 Tiempo Real con Sensación Táctica vs. Híbrido por Turnos](#23-tiempo-real-con-sensación-táctica-vs-híbrido-por-turnos)
   - [2.4 JavaFX Canvas Inmediato + Overlay UI Híbrido vs. SceneGraph Puro](#24-javafx-canvas-inmediato--overlay-ui-híbrido-vs-scenegraph-puro)
   - [2.5 Simulación Fixed-Step en el Hilo de AnimationTimer vs. Hilo de Simulación Dedicado](#25-simulación-fixed-step-en-el-hilo-de-animationtimer-vs-hilo-de-simulación-dedicado)
3. [Estrategia de Pruebas Unitarias y de Arquitectura](#3-estrategia-de-pruebas-unitarias-y-de-arquitectura)
   - [3.1 Principios de Testabilidad Derivados de la Separación Hexagonal](#31-principios-de-testabilidad-derivados-de-la-separación-hexagonal)
   - [3.2 Pirámide de Pruebas de WhatRemain](#32-pirámide-de-pruebas-de-whatremain)
   - [3.3 Catálogo Concreto de Pruebas Unitarias y de Integración Headless](#33-catálogo-concreto-de-pruebas-unitarias-y-de-integración-headless)
   - [3.4 Reglas Automatizadas de Arquitectura (JPMS + ArchUnit)](#34-reglas-automatizadas-de-arquitectura-jpms--archunit)

---

## 1. Plan de Implementación por Fases Ordenado por Dependencias

### 1.1 Filosofía de Entrega Incremental y Reglas de Dependencia

El mayor riesgo en el desarrollo de un RPG isométrico rico en sistemas (navegación, combate, botín, diálogos ramificados, supervivencia y renderizado con oclusión) es construir subsistemas aislados durante meses sin validar su integración de extremo a extremo, o, en el extremo opuesto, acoplar rápidamente la lógica de dominio a callbacks y nodos visuales de JavaFX para "ver algo en pantalla".

Para evitar ambos antipatrones, la hoja de ruta de **WhatRemain** aplica dos principios rectores:

1. **Fase 1 como *Vertical Architectural Slice* (Corte Vertical Arquitectónico):** Antes de expandir el contenido o la profundidad mecánica, la Fase 1 atraviesa **los 7 módulos Maven/JPMS** (`whatremain-kernel`, `whatremain-world`, `whatremain-combat`, `whatremain-inventory`, `whatremain-dialogue`, `whatremain-runtime` y `whatremain-javafx`) con el conjunto mínimo de mecánicas jugables que valida el bucle completo `Input -> GameCommand -> tick(FIXED_DT) -> WorldSnapshot + GameEvent -> Render Canvas + HUD`.
2. **Expansión por Dependencias Estrictas en Fases 2 a 6:** Ninguna fase posterior rompe el contrato público de `GameSession` establecido en la Fase 1. Cada fase amplía primero los módulos de dominio puros (con cobertura en JUnit 5 *headless*) y expone únicamente nuevos campos en `WorldSnapshot`, nuevos `GameCommand` o nuevos `GameEvent` para que `whatremain-javafx` los represente sin contener reglas de negocio.

> [!IMPORTANT]
> **Invariante innegociable en todas las fases:** Los módulos `whatremain-kernel`, `whatremain-world`, `whatremain-combat`, `whatremain-inventory`, `whatremain-dialogue` y `whatremain-runtime` tienen **cero dependencias** hacia `javafx.*` u `org.openjfx:*`. Cada entrega de fase debe compilar y ejecutar el 100% de sus pruebas de dominio en un entorno CI sin servidor gráfico (sin inicializar el toolkit de JavaFX).

---

### 1.2 Grafo de Dependencias entre Módulos y Fases

El siguiente diagrama muestra tanto el orden topológico de los módulos como las dependencias causales entre las seis fases de implementación:

```mermaid
flowchart TD
    subgraph MODS["Grafo de Modulos JPMS (Compilacion)"]
        K["whatremain-kernel (ECS, CommandQueue, EventBus, Registries)"]
        W["whatremain-world (IsometricMap, GridCoord, Elevacion, A*, LoS)"]
        C["whatremain-combat (Stats, DamagePipeline, IA, Supervivencia)"]
        I["whatremain-inventory (Items, Slots, Peso, Loot, XP/Perks)"]
        D["whatremain-dialogue (DialogueTree, ConditionContext, Quests)"]
        R["whatremain-runtime (GameSession, WorldSnapshot, Commands)"]
        FX["whatremain-javafx (AnimationTimer, Canvas, Camera2D, HUD)"]

        W --> K
        C --> K
        C --> W
        I --> K
        D --> K
        R --> K
        R --> W
        R --> C
        R --> I
        R --> D
        FX --> R
        FX --> K
    end

    subgraph PHASES["Hoja de Ruta Ordenada por Dependencias"]
        F1["Fase 1: Prototipo Jugable Minimo (Vertical Architectural Slice)"]
        F2["Fase 2: Mundo Isometrico Avanzado, Pathfinding Dinamico y Niebla de Guerra"]
        F3["Fase 3: Combate Profundo, Habilidades, IA Tactica y Supervivencia"]
        F4["Fase 4: Inventario Completo, Equipamiento, Loot y Progresion RPG"]
        F5["Fase 5: Dialogos con Checks, Maquina de Misiones y Persistencia Save/Load"]
        F6["Fase 6: Pipeline de Assets, Animacion 8-Dir, Cutaway, Luz 2D y Audio"]

        F1 --> F2
        F2 --> F3
        F2 --> F4
        F3 --> F4
        F3 --> F5
        F4 --> F5
        F2 --> F6
        F5 --> F6
    end
```

**Justificación del orden de dependencias entre fases:**
- **Fase 2 depende de Fase 1** porque el particionado en *chunks*, la niebla de guerra y los peligros ambientales se construyen sobre el sistema de coordenadas lógicas (`WorldPos`, `GridCoord`), `IsometricProjection` y el pipeline de `WorldSnapshot` ya probados en el corte vertical.
- **Fase 3 depende de Fase 2** porque la IA táctica (cobertura, línea de tiro para ataques a distancia, huida) y las zonas de peligro (radiación/corrupción arcana) requieren la consulta de Línea de Visión (LoS), elevación y navegación con bloqueadores dinámicos de `whatremain-world`.
- **Fase 4 depende de Fases 2 y 3** porque los modificadores de equipamiento, armas a distancia/cuerpo a cuerpo, consumibles antirradiación y *perks* operan directamente sobre las estadísticas, tipos de daño, resistencias y penalizadores de movimiento introducidos en las fases previas.
- **Fase 5 depende de Fases 3 y 4** porque los árboles de diálogo estilo *Fallout* (`ConditionContext`) evalúan atributos, *skills*, ítems clave en inventario y estado de facciones/enemigos, mientras que el sistema determinista de *Save/Load* necesita estabilizar los esquemas de componentes del mundo, combate e inventario.
- **Fase 6 depende de Fases 2 y 5** (y consolida 3–4) porque el pulido audiovisual (atlas definitivos en 8 direcciones, recorte de tejados sobre estructuras multi-nivel, iluminación 2D y *skinning* final de paneles de inventario/diálogo/misiones) se apoya sobre los estados de entidad (`ActionState`, `FacingDirection`), geometría de muros y eventos de dominio ya cerrados.

---

### 1.3 Matriz de Evolución de Módulos por Fase

| Módulo | Fase 1 (Slice Mínimo) | Fase 2 (Mundo y FoW) | Fase 3 (Combate e IA) | Fase 4 (RPG y Botín) | Fase 5 (Diálogo y Save) | Fase 6 (Arte y Pulido) |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **`whatremain-kernel`** | `EntityId`, `EntityWorld`, `GameSystem`, `CommandQueue`, `EventBus`, `DefinitionRegistry` | Índices espaciales base, semillas RNG deterministas por zona | Planificador de efectos temporales por tick y prioridades de sistemas | Sistema de modificadores de atributos (`StatModifier`) | Puerto de serialización de estado y snapshots de dominio | Eventos ricos de telemetría audiovisual (`AudioCue`, `VfxCue`) |
| **`whatremain-world`** | `IsometricMap` compacto, `elevation`, colisión estática, A* básico | `ChunkManager`, A* con bloqueadores dinámicos, LoS 3D, Fog of War, zonas de peligro, carga JSON | Consultas espaciales de área (conos, radios AoE, cobertura) | Objetos interactuables con requisitos de *skill* (cerraduras, reliquias) | Persistencia de deltas de mapa (puertas abiertas, cofres vacíos) | Metadatos lógicos de estructuras con tejado/muro ocultable |
| **`whatremain-combat`** | HP, estamina, corrupción base, ataque melee simple, IA persecución básica | Daño ambiental por zonas de radiación/corrupción | Tipos de daño, resistencias, proyectiles, habilidades, *status effects*, IA táctica y bucle hambre/corrupción | Integración de stats derivados de equipo, críticos y *perks* de combate | Facciones, estados de hostilidad dinámica y no-letalidad | Ventanas de *wind-up* / impacto precisas para sincronía de animación |
| **`whatremain-inventory`** | Slots básicos, recoger botín del suelo, usar consumible curativo/purificador | Contenedores del mundo cargados desde definiciones JSON | Munición, cargas de reliquias y consumibles de supervivencia | Ranuras de equipamiento, peso/sobrecarga, *loot tables* estilo *Diablo*, atributos/XP/niveles/*perks* | Ítems de misión protegidos y recompensas de misiones | Identificadores de iconos/variantes visuales por rareza y equipo |
| **`whatremain-dialogue`** | `DialogueTree` básico en memoria, opciones y cierre | Notas/terminales de lore ambiental en ruinas | Reacciones dinámicas de NPCs a estados de corrupción o combate | Checks de atributos, *skills* e ítems mediante `ConditionContext` | Grafo completo con checks de facción, `QuestStateMachine` multi-rama | Etiquetas de retrato, tono emocional y locución opcional por nodo |
| **`whatremain-runtime`** | `GameSession`, `WorldSnapshot`, comandos y vistas HUD de Fase 1 | Vistas de visibilidad por tile (`VisibilityState`) y carga de mapas | Comandos de habilidades/apuntado, eventos detallados de combate | Comandos de equipar/soltar/asignar *perk*, vista extendida de ficha RPG | `SaveGameService` determinista (JSON/binario versionado), diario de misiones | Perfiles de configuración, métricas de tiempo de tick/frame |
| **`whatremain-javafx`** | `AnimationTimer` fixed-step, `IsometricProjection`, `RenderQueueSorter`, `Canvas` + assets procedurales, `HudAndDialogueOverlay` | Caché `WritableImage` por *chunk*, renderizado de Niebla de Guerra | Telegrafía de AoE, proyectiles visuales, barras/iconos de estados alterados | Pantalla de equipamiento drag/click, árbol de *perks*, *tooltips* comparativos | Interfaz de diario de misiones, guardado/carga y checks visibles en diálogo | Sprite atlases 8-dir, *roof cutaway*, iluminación 2D, SFX espaciales y CSS final |

---

### 1.4 Fase 1 — Prototipo Jugable Mínimo ("Vertical Architectural Slice")

#### Objetivo Estratégico
Construir un prototipo **inmediatamente ejecutable y jugable de principio a fin** que demuestre en código real que la separación hexagonal entre la simulación pura en Java y la presentación isométrica en JavaFX funciona sin fricciones, sin fugas de abstracción y con determinismo verificable.

#### Alcance Funcional Exacto
1. **Núcleo de Simulación (`whatremain-kernel` + `whatremain-runtime`):**
   - Registro y consulta de entidades mediante ECS ligero tipado (`EntityId`, interfaces `Component`, `EntityWorld`, ejecución ordenada de `GameSystem`s).
   - Cola de entrada desacoplada (`CommandQueue` procesando implementaciones de `GameCommand`: `MovePlayerToCommand`, `MovePlayerDirectionCommand`, `AttackTargetCommand`, `InteractWithEntityCommand`, `UseInventorySlotCommand`, `ChooseDialogueOptionCommand`).
   - Bus de eventos de dominio (`EventBus` emitiendo implementaciones de `GameEvent`, drenables desde el exterior mediante `GameSession.drainEvents()`).
   - Fachada `GameSession` con fábrica `GameSession.createDemoSession()`, avance determinista `tick(double deltaSeconds)` y generación de modelo de lectura inmutable `WorldSnapshot` (`TileView`, `EntityView`, `PlayerHudView`, `ItemSlotView`, `ActiveDialogueView`, `DialogueOptionView`).
2. **Escenario Isométrico Compacto (`whatremain-world`):**
   - Mapa de ruinas del páramo (p. ej. `16x16` a `24x24` celdas) con terrenos diferenciados (`terrainId`), alturas discretas (`elevation >= 0`), celdas caminables vs. muros/escombros bloqueantes (`walkable`, `blocksSight`).
   - Navegación A* sobre la rejilla lógica para resolver clics de movimiento evitando obstáculos, más movimiento continuo direccional con deslizamiento contra colisiones.
3. **Superviviente Jugable, Criatura Hostil, Botín y NPC (`whatremain-combat`, `whatremain-inventory`, `whatremain-dialogue`):**
   - **1 Jugador Superviviente (`EntityKind.PLAYER`):** se desplaza mediante clic en suelo isométrico (`MovePlayerToCommand`) o teclas `WASD` (`MovePlayerDirectionCommand`), actualiza su orientación en 8 direcciones (`FacingDirection`) y su `ActionState` (`IDLE`, `MOVING`, `ATTACKING`, `INTERACTING`, `DEAD`), y gestiona HP, estamina, corrupción y XP.
   - **1+ Criatura Hostil Básica (`EntityKind.ENEMY`, p. ej. Necrófago del Páramo / Saqueador):** IA básica con radio de detección, persecución hacia el jugador y ataque cuerpo a cuerpo con enfriamiento (*cooldown*); muere al llegar a `hp == 0` otorgando XP.
   - **1+ Objeto/Alijo Saqueable (`EntityKind.LOOT`):** interactuable por proximidad (`InteractWithEntityCommand`) para transferir suministros al inventario del jugador y consumirlos desde la barra rápida (`UseInventorySlotCommand`) restaurando HP o reduciendo corrupción.
   - **1 Interacción Mínima con NPC (`EntityKind.NPC`):** abre un diálogo ramificado básico (`ActiveDialogueView`) donde el jugador elige opciones (`ChooseDialogueOptionCommand`) que alteran el flujo conversacional o entregan una ayuda inicial.
4. **Adaptador Visual e Integración JavaFX (`whatremain-javafx`):**
   - `WhatRemainFxApplication` con `AnimationTimer` y acumulador de paso fijo (`FIXED_DT = 1.0 / 60.0` con tope anti *spiral-of-death*).
   - `IsometricProjection` (`TILE_WIDTH = 64`, `TILE_HEIGHT = 32`, `ELEVATION_STEP = 16`) para transformación bidireccional mundo <-> pantalla y *picking* con compensación de elevación, acompañada de `Camera2D` centrada suavemente en el jugador con soporte de zoom/paneo.
   - `RenderQueueSorter` aplicando el Algoritmo del Pintor por clave topológica `(col + row)`, elevación y profundidad sub-celda `(worldX + worldY)`.
   - `IsometricCanvasRenderer` + `VisualAssetCatalog` con **renderizado procedural nítido** (losetas romboidales con caras de elevación, muros, siluetas/sprites estilizados, sombras, anillos de selección y barras de vida) para que la Fase 1 arranque sin depender de archivos PNG externos.
   - `HudAndDialogueOverlay` sobre el `Canvas` en un `StackPane`, mostrando barras de vida/estamina/corrupción, nivel/XP, ranuras de inventario clicables/por tecla numérica y ventana de diálogo estilo *Fallout*.

#### Objetivos Explícitos de Validación Arquitectónica
1. **Ejecución 100% Headless en JUnit 5:** Demostrar mediante tests automatizados que una partida completa de Fase 1 (moverse, esquivar muros con A*, recoger un consumible, combatir hasta matar a la criatura hostil, usar el consumible y conversar con el NPC) se ejecuta en pocos milisegundos invocando exclusivamente `GameSession` en memoria, sin inicializar `javafx.application.Platform` ni cargar clases de `org.openjfx`.
2. **Reemplazabilidad Total de JavaFX:** Verificar que toda la información necesaria para representar el juego cabe en `WorldSnapshot` y `List<GameEvent>`, y toda intención del usuario entra por `GameCommand`. Si mañana se escribiera un cliente en terminal ASCII o en LWJGL/Vulkan, **no se modificaría ni una sola línea** de los 6 módulos lógicos.
3. **Ausencia de Concurrencia Frágil y Estado Compartido Mutable:** Confirmar que la UI nunca obtiene referencias a componentes internos del ECS (`HealthComponent`, `InventoryComponent`), eliminando de raíz mutaciones accidentales desde callbacks de ratón/teclado.

#### Definition of Done (DoD) Medible — Fase 1
- [ ] **Compilación Modular Limpia:** `mvn clean test` en la raíz construye los 7 módulos con `module-info.java` activo sin warnings de ciclos ni *split packages*.
- [ ] **Cero Fugas de UI en Lógica:** Búsqueda estática (`grep` / ArchUnit / JPMS) confirma **0 apariciones** de `javafx` u `org.openjfx` en `pom.xml` y `.java` de `kernel`, `world`, `combat`, `inventory`, `dialogue` y `runtime`.
- [ ] **Suite Unitaria Verde:** 100% de tests JUnit 5 aprobados cubriendo ECS, A* y colisiones, resolución de combate, uso de inventario, ramificación de diálogo, sesión *headless* multi-tick y matemática `IsometricProjection` + `RenderQueueSorter`.
- [ ] **Verificación Funcional End-to-End:** La aplicación `whatremain-javafx` abre ventana interactiva, mantiene simulación estable a 60 ticks/s sobre el mapa demo, renderiza elevaciones sin errores de solapamiento (el jugador se oculta tras muros altos al pasar detrás y los tapa al pasar delante) y permite completar combate, saqueo y diálogo.

---

### 1.5 Fase 2 — Mundo Isométrico Avanzado, Pathfinding y Niebla de Guerra

#### Alcance Técnico
1. **Particionado Espacial por Chunks (`whatremain-world`):**
   - División del `IsometricMap` en bloques `Chunk` de `16x16` celdas con coordenadas `ChunkCoord(cx, cy)`, permitiendo mapas extensos (ruinas urbanas, criptas contaminadas, asentamientos) y consultas espaciales acotadas `O(1)` por celda/vecindario.
   - En `whatremain-javafx`, cada `Chunk` estático se pre-renderiza en un `WritableImage` de terreno que solo se invalida si cambia el estado visual del *chunk* (p. ej. derrumbe o puerta abierta), reduciendo drásticamente las llamadas `fillPolygon`/`drawImage` por fotograma.
2. **Navegación A* con Bloqueadores Dinámicos y Costes de Terreno (`whatremain-world`):**
   - Extensión del grafo de navegación para considerar puertas cerradas, barricadas destructibles, ocupación temporal de otras entidades (`DynamicBlockerRegistry`) y penalizadores de coste por terreno (barro ceniciento, escombros, agua irradiada) o rampas entre niveles de `elevation`.
   - Caché de rutas cortas y recálculo parcial cuando un bloqueador dinámico invalida el siguiente nodo del camino.
3. **Línea de Visión (LoS) y Memoria de Exploración / Niebla de Guerra (`whatremain-world` + `whatremain-runtime`):**
   - Algoritmo simétrico de *shadowcasting* / Bresenham con conciencia de altura (`elevation` del observador vs. `elevation` + altura de obstáculo `blocksSight`).
   - Matriz de visibilidad por jugador con tres estados clásicos de *Fallout / Diablo*:
     - `UNEXPLORED`: negro absoluto; ni terreno ni entidades se envían/dibujan.
     - `EXPLORED_SHROUDED`: geometría estática recordada atenuada en penumbra fría; las entidades dinámicas enemigas permanecen ocultas (filtradas desde `WorldSnapshot` o marcadas no visibles para impedir *wallhacks* lógicos).
     - `VISIBLE`: dentro del radio de visión actual con LoS despejada; muestra terreno iluminado y entidades activas.
4. **Peligros Ambientales y Zonas de Radiación / Corrupción (`whatremain-world`):**
   - Definición de regiones ambientales (`HazardZone`: cráteres radiactivos, fisuras de plaga arcana, esporas tóxicas) que exponen intensidad por celda para ser consumidas por los sistemas de supervivencia en Fase 3.
5. **Serialización Declarativa de Mapas en JSON (`whatremain-world`):**
   - Cargador y validador de esquemas JSON versionados (`MapDefinitionLoader`) para terrenos, capas de elevación, puntos de aparición (*spawners*), zonas de peligro y portales de transición entre mapas.

#### Definition of Done (DoD) — Fase 2
- [ ] Mapas de al menos `64x64` celdas divididos en *chunks* se cargan desde recursos JSON validados con tests de esquema.
- [ ] El pathfinding A* resuelve rutas óptimas con costes de terreno y puertas dinámicas en `< 2 ms` para distancias de 40 celdas en tests unitarios sobre fixtures ASCII.
- [ ] La Niebla de Guerra respeta muros y diferencias de elevación (un tirador en `elevation = 2` ve por encima de cobertura baja de `elevation = 0`, pero no a través de pilares altos) y persiste las celdas `EXPLORED_SHROUDED`.

---

### 1.6 Fase 3 — Sistema de Combate, IA y Supervivencia

#### Alcance Técnico
1. **Tipos de Daño y Mitigación Compuesta (`whatremain-combat`):**
   - Cinco canales de daño alineados con la ambientación post-apocalíptica oscura: `PHYSICAL` (corte/impacto/balístico), `FIRE` (incendiario), `TOXIC` (veneno biológico), `RADIATION` (contaminación del viejo mundo) y `ARCANE_BLIGHT` (corrupción sobrenatural).
   - Pipeline determinista `DamagePipeline`: `Ataque Base -> Escalado de Atributo/Habilidad -> Crítico -> Umbral de Armadura Plana (estilo Fallout DT) -> Resistencia Porcentual (estilo Diablo, con tope p. ej. 75%) -> Daño Final + Aplicación de Estado`.
2. **Habilidades Cuerpo a Cuerpo, a Distancia y Plaga Arcana (`whatremain-combat`):**
   - Catálogo declarativo `AbilityDefinition` con coste de estamina/corrupción, tiempo de ejecución (*wind-up*), enfriamiento (`cooldown`), alcance y patrón geométrico (`SINGLE_TARGET`, `MELEE_ARC`, `PROJECTILE_LINE`, `GROUND_AOE`).
   - Simulación lógica de proyectiles en `whatremain-combat` apoyada en `whatremain-world` para impacto contra muros o cobertura parcial.
3. **Efectos de Estado Deterministas (`whatremain-combat`):**
   - `StatusEffectSystem` procesando efectos periódicos y modificadores temporales (`BLEEDING`, `BURNING`, `IRRADIATED`, `BLIGHTED`, `CRIPPLED_LEGS`, `STUNNED`) con políticas claras de apilamiento (`REFRESH_DURATION`, `STACK_INTENSITY`, `INDEPENDENT`).
4. **Comportamientos de IA Táctica (`whatremain-combat`):**
   - Arquetipos diferenciados mediante selectores de utilidad / máquinas de estados tácticas:
     - *Berserker / Necrófago:* carga directa y flanqueo cuerpo a cuerpo.
     - *Saqueador Tirador:* mantiene distancia óptima, busca cobertura tras celdas adyacentes a obstáculos y retrocede si el jugador cierra distancia.
     - *Acolito de la Plaga:* lanza zonas `GROUND_AOE` de corrupción y prioriza objetivos debilitados.
   - Alerta grupal por radio acústico lógico cuando se emite un `CombatNoiseEvent`.
5. **Bucle de Supervivencia: Hambre, Estamina y Corrupción (`whatremain-combat`):**
   - Degradación gradual de suministros/saciedad y acumulación de corrupción/radiación al cruzar `HazardZone`s o recibir impactos de plaga.
   - La corrupción acumulada reduce el techo efectivo de `maxHp` (mecánica inspirada en la radiación de *Fallout*), obligando a decidir tácticamente entre arriesgar atajos contaminados o consumir escasos purificadores.

#### Definition of Done (DoD) — Fase 3
- [ ] Todos los cálculos del `DamagePipeline` y ticks de `StatusEffectSystem` están cubiertos por pruebas parametrizadas deterministas (semilla RNG fija).
- [ ] Al menos 3 arquetipos de IA táctica exhiben comportamientos verificables en simulaciones *headless* (p. ej. el tirador se reposiciona cuando pierde LoS o cuando el jugador entra en rango melee).
- [ ] `whatremain-javafx` dibuja telegrafías de AoE en el suelo, proyectiles, números flotantes de daño coloreados por tipo e iconos de estados activos en el HUD.

---

### 1.7 Fase 4 — Inventario, Equipamiento y Progresión RPG

#### Alcance Técnico
1. **Ranuras de Equipamiento y Agregador de Estadísticas (`whatremain-inventory`):**
   - Ranuras tipadas (`EquipmentSlot`: `MAIN_HAND`, `OFF_HAND`, `HEAD`, `ARMOR`, `BOOTS`, `RELIC_1`, `RELIC_2`, `BELT`).
   - `StatAggregator` puro que recalcula de forma determinista las estadísticas efectivas a partir de: `Atributos Base + Bonos de Nivel + Modificadores de Equipo (Planos -> Porcentuales Aditivos -> Multiplicadores) + Efectos de Estado`, evitando errores de redondeo acumulado al equipar y desequipar repetidamente.
2. **Peso, Apilamiento y Sobrecarga (`whatremain-inventory`):**
   - Gestión estricta de peso unitario (`weight * quantity`) frente a capacidad de carga derivada de Fuerza/Vigor.
   - Estados graduados de sobrecarga (`NORMAL`, `ENCUMBERED` con penalización de velocidad y coste extra de estamina, `IMMOBILIZED`).
3. **Generación de Botín Estilo *Diablo* con Semilla Determinista (`whatremain-inventory`):**
   - Tablas jerárquicas `LootTable` con pesos de probabilidad, niveles de rareza (`SCRAP`, `STURDY`, `RELIC`, `CORRUPTED_ARTIFACT`) y generación controlada de afijos (`AffixDefinition`) usando el generador pseudoaleatorio con semilla del `EntityWorld`.
4. **Atributos, Habilidades (*Skills*) y Ventajas (*Perks*) Estilo *Fallout* (`whatremain-inventory` + contratos en `kernel`):**
   - Atributos primarios (p. ej. *Vigor, Destreza, Percepción, Intelecto, Voluntad, Temple*) y *skills* especializadas (*Armas Cuerpo a Cuerpo, Balística, Ocultismo de Plaga, Supervivencia, Mecánica/Cerraduras, Elocuencia*).
   - Árbol de *Perks* cada N niveles que altera reglas mecánicas tanto en combate (p. ej. aprovechar corrupción propia para infligir daño extra) como en exploración/diálogo.

#### Definition of Done (DoD) — Fase 4
- [ ] Pruebas de propiedad/invariantes confirman que `equip -> unequip` restaura al bit exacto las estadísticas previas y que ninguna operación de transferencia/división de pilas pierde ni duplica ítems.
- [ ] Los atributos y *skills* impactan simultáneamente en fórmulas de combate (`whatremain-combat`) y en interacciones con objetos bloqueados del mundo (`whatremain-world`).
- [ ] Interfaz de inventario/equipamiento y ficha de personaje operativa en `whatremain-javafx` exclusivamente mediante envío de `GameCommand`s (`EquipItemCommand`, `DropItemCommand`, `AllocateAttributeCommand`, `SelectPerkCommand`).

---

### 1.8 Fase 5 — Diálogos Ramificados, Misiones y Persistencia

#### Alcance Técnico
1. **Grafo de Diálogo con `ConditionContext` Desacoplado (`whatremain-dialogue`):**
   - Nodos conversacionales cargados desde JSON con predicados declarativos (`AttributeCheck`, `SkillCheck`, `FactionReputationCheck`, `HasItemCheck`, `QuestStageCheck`, `CorruptionThresholdCheck`).
   - `whatremain-dialogue` evalúa estas condiciones contra la interfaz de solo lectura `ConditionContext` (implementada en `whatremain-runtime` reuniendo datos de jugador, inventario y misiones), manteniendo **cero acoplamiento directo** entre `whatremain-dialogue`, `whatremain-inventory` y `whatremain-combat`.
   - Las consecuencias de elegir una línea (`GiveItemEffect`, `GrantXpEffect`, `AdvanceQuestEffect`, `ChangeFactionStandingEffect`, `TriggerHostilityEffect`) se emiten como descriptores puros que `whatremain-runtime` traduce en comandos/eventos transaccionales.
2. **Máquina de Estados de Misiones (`whatremain-dialogue` / `whatremain-runtime`):**
   - `QuestStateMachine` soportando misiones con ramificaciones excluyentes estilo *Fallout* (resolver un conflicto en un asentamiento mediante persuasión, sabotaje mecánico o exterminio), rastreo reactivo de objetivos mediante escucha del `EventBus` y registro de banderas permanentes de mundo (`WorldFlags`).
3. **Snapshots Deterministas de Guardado y Carga (`whatremain-runtime`):**
   - `SaveGameSerializer` que exporta e importa un `SaveGameSnapshot` autodescriptivo y versionado (`schemaVersion`), conteniendo: `tickNumber`, estado de la semilla RNG, deltas de `Chunk`s y niebla de guerra, todos los componentes serializables de `EntityWorld`, inventario, estado de misiones y `WorldFlags`.
   - Al no existir estado de juego dentro de nodos JavaFX, cargar una partida consiste simplemente en reemplazar la instancia interna del mundo en `GameSession`; en el siguiente pulso de `AnimationTimer`, la UI se sincroniza automáticamente leyendo el nuevo `WorldSnapshot`.

#### Definition of Done (DoD) — Fase 5
- [ ] Validación estática automatizada de todos los grafos JSON de diálogo y misiones (cero IDs de nodo colgantes, cero estados inalcanzables involuntarios).
- [ ] Prueba de *round-trip* de persistencia: `Session A -> avanzar 500 ticks con combates/saqueo/misión -> guardar -> restaurar en Session B -> avanzar 100 ticks idénticos en A y B -> assertEquals(A.snapshot(), B.snapshot())`.

---

### 1.9 Fase 6 — Pipeline de Recursos Visuales, Audio, Iluminación 2D y Pulido

#### Alcance Técnico
1. **Atlas de Sprite Sheets y Animaciones en 8 Direcciones (`whatremain-javafx`):**
   - Empaquetado de texturas en *sprite atlases* (`PNG` + descriptor JSON de frames, puntos de pivote isométricos y duraciones) gestionados por `VisualAssetManager`, conservando las geometrías procedurales de Fase 1 como *fallback* de desarrollo seguro si falta un recurso artístico.
   - Mapeo fluido `(archetypeId, ActionState, FacingDirection, animationPhase)` para las 8 orientaciones (`N, NE, E, SE, S, SW, W, NW`).
2. **Recorte Dinámico de Tejados y Muros (*Roof & Wall Cutaway*) (`whatremain-javafx`):**
   - Cuando el superviviente o el cursor se sitúan detrás de muros altos o bajo estructuras techadas, el renderizador aplica un volumen de oclusión/transparencia (alpha graduado o máscara elíptica alrededor del jugador al estilo *Fallout 1/2* y *Diablo II*) sin alterar en absoluto la geometría lógica de `whatremain-world`.
3. **Iluminación 2D Atmosférica y Partículas (`whatremain-javafx`):**
   - Capa *offscreen* de iluminación ambiental oscura con focos cálidos (hogueras, faroles) y resplandores enfermizos (grietas de corrupción arcana, proyectiles), combinada sobre el `Canvas` del mundo.
   - Sistema ligero de partículas puramente visuales (ceniza flotante, chispas, sangre, esporas) alimentado por `GameEvent`s drenados.
4. **Audio Espacial 2D y Skinning UI Definitivo (`whatremain-javafx`):**
   - `SpatialAudioDispatcher` que suscribe los `GameEvent`s drenados por fotograma y calcula volumen por distancia y balance estéreo relativo a `Camera2D`.
   - Hoja de estilos CSS dedicada para `HudAndDialogueOverlay` con estética diegética post-apocalíptica de fantasía oscura (metal oxidado, cuero agrietado, runas marchitas, tipografía de alta legibilidad) y controles de accesibilidad/reescalado.

#### Definition of Done (DoD) — Fase 6
- [ ] Presupuesto de rendimiento sostenido: renderizado estable a `60 FPS` (`<= 16.6 ms` por frame, con simulación `< 3 ms`) en escenas con múltiples *chunks* visibles, 30+ entidades animadas en 8 direcciones, niebla de guerra e iluminación 2D activa.
- [ ] Ninguna adición visual o sonora de Fase 6 introduce dependencias inversas ni modifica las pruebas deterministas de las Fases 1–5.

---

## 2. Decisiones de Diseño Clave y Trade-offs Arquitectónicos

A continuación se documentan las cinco decisiones estructurales más importantes de **WhatRemain**, contrastando las alternativas viables y justificando la elección adoptada para el contexto específico de Java + JavaFX.

---

### 2.1 ECS Ligero Tipado vs. Jerarquía OOP Clásica vs. ECS Puro Orientado a Datos (Archetype)

#### Contexto del Problema
En un RPG inspirado en *Fallout* y *Diablo*, las entidades combinan capacidades de forma cruzada: una puerta reforzada tiene posición, bloqueo de visión y puntos de vida/resistencias (puede destruirse), pero no tiene IA ni inventario; un cofre trampa tiene inventario, diálogo/interacción de desarme y efecto explosivo, pero no se mueve; un NPC mercader tiene diálogo, facción, inventario y también puede entrar en combate si es atacado.

#### Comparativa Estructurada

| Criterio | Jerarquía OOP Clásica (`Entity -> Actor -> Mob / NPC`) | **ECS Ligero Tipado en Java (Elegido)** (`EntityId` + `Component`s en `EntityWorld` + `GameSystem`s) | ECS Puro Orientado a Datos / Archetypes (`SoA`, arrays primitivos contiguos, bytecode/unsafe) |
| :--- | :--- | :--- | :--- |
| **Flexibilidad de composición** | Baja. Sufre el problema del diamante y obliga a inflar clases base (`Actor`) con campos nulos para casos híbridos (puertas destructibles, cofres trampa). | **Alta.** Cualquier `EntityId` compone dinámicamente `PositionComponent`, `HealthComponent`, `InventoryComponent`, `DialogueComponent`, etc. | **Muy Alta.** Composición libre agrupada automáticamente en tablas por arquetipo de componentes. |
| **Claridad e idiomaticidad en Java 17/21+** | Alta al inicio, pero se degrada rápido en clases "Dios" (`Character.java` de 2.000 líneas). | **Muy Alta.** Aprovecha `record`s, `sealed interface`, genéricos seguros (`world.get(id, HealthComponent.class)`) y depuración estándar en IDE. | Baja. Requiere índices manuales en arrays planos, generación de código o APIs verbosas difíciles de leer y depurar. |
| **Rendimiento y localidad de caché** | Moderado; dispersión de punteros y despacho virtual profundo. | **Excelente para escala RPG (cientos a pocos miles de entidades activas).** Mapas indexados por `long`/`EntityId` mantienen tiempos de tick `< 1 ms`. | **Extremo (100.000+ entidades).** Óptimo para simuladores masivos o *bullet-hell*, pero sobredimensionado aquí. |
| **Facilidad de serialización (Save/Load)** | Compleja por referencias circulares entre objetos de dominio. | **Muy Alta.** `EntityWorld` es una colección plana de `(EntityId -> Map<Class, Component>)` sin punteros directos entre entidades (se referencian por `EntityId`). | Moderada-Alta, aunque acoplada al layout binario de los arquetipos. |
| **Testabilidad unitaria** | Media; instanciar una subclase suele arrastrar constructores pesados. | **Muy Alta.** Un test de `CombatSystem` crea un `EntityWorld` con solo 2 entidades y 3 componentes en 5 líneas. | Media; requiere inicializar el motor de arquetipos completo. |

#### Decisión y Justificación
Se adopta un **ECS Ligero Tipado en `whatremain-kernel`**. Ofrece el 95% de los beneficios arquitectónicos de desacoplamiento, composición ortogonal y serialización limpia de un ECS, manteniendo código Java idiomático, fuertemente tipado y sin dependencias externas ni complejidad accidental de memoria *off-heap* que un RPG táctico de centenares de entidades por zona jamás necesitaría.

---

### 2.2 Command Queue + Snapshot Inmutable + Domain Events vs. Observer / JavaFX Observable Binding

#### Contexto del Problema
JavaFX promueve de forma nativa el enlace bidireccional/reactivo mediante `javafx.beans.property.*` (`IntegerProperty`, `ObservableList`). Sin embargo, usar propiedades de JavaFX dentro del modelo de dominio o exponer entidades mutables con *listeners* hacia la vista es la causa número uno de acoplamiento irreversible en juegos hechos con JavaFX.

#### Comparativa Estructurada

| Criterio | Observer Directo / `javafx.beans.Observable` en Dominio | Estado Mutable Compartido con Interfaces Listener Propias | **Command Queue + Immutable `WorldSnapshot` + `GameEvent`s (Elegido)** |
| :--- | :--- | :--- | :--- |
| **Aislamiento de `javafx.*`** | **Nulo.** Contamina las clases de dominio con `javafx.base`, violando la regla de oro de capas. | Alto en imports, pero **bajo en comportamiento**: la UI sigue acoplada al orden exacto de mutación interna. | **Total (100%).** Frontera estricta de datos por valor (`record`s Java puros). |
| **Determinismo y trazabilidad de bugs** | Bajo. Cascadas de *listeners* disparan re-entradas en mitad de un cálculo de daño o muerte de entidad. | Bajo-Medio. Riesgo de `ConcurrentModificationException` si un listener altera el mundo mientras se itera. | **Máximo.** Las mutaciones ocurren **únicamente** dentro de `GameSession.tick()` en un orden fijo de sistemas. |
| **Testabilidad y Replay / Save** | Difícil; hay que simular bindings o verificar efectos laterales dispersos. | Media; requiere *mocks* de múltiples listeners. | **Sobresaliente.** Una secuencia de `(semilla, List<GameCommand>)` reproduce exactamente el mismo `WorldSnapshot` final. |
| **Seguridad frente a multihilo futuro** | Frágil; `Property` de JavaFX exige mutarse en el *FX Application Thread*. | Muy frágil; requiere sincronización fina propensa a *deadlocks*. | **Nativa.** `WorldSnapshot` es inmutable; puede publicarse entre hilos con un simple `AtomicReference<WorldSnapshot>`. |
| **Coste de memoria / GC** | Bajo en asignaciones por frame, alto en memoria retenida por grafos de listeners. | Bajo. | **Muy bajo en JVMs modernas (Generational ZGC / G1).** Los `record`s efímeros mueren en *Eden space* a coste casi nulo para cientos de entidades visibles. |

#### Decisión y Justificación
Se adopta el flujo unidireccional **`GameCommand` (intención entrante) -> `CommandQueue` -> `tick()` -> `WorldSnapshot` inmutable (estado proyectado para render) + `drainEvents()` (sucesos puntuales para VFX/SFX/texto flotante)**.
- `WorldSnapshot` resuelve el **estado continuo** ("¿dónde está cada entidad y cuánta vida tiene ahora mismo?").
- `List<GameEvent>` resuelve los **sucesos transitorios** ("¿ocurrió un golpe crítico o sonó una explosión durante este tick, aunque el enemigo ya haya muerto?").
- **Mitigación de GC para escalado futuro (Fase 2+):** Los tiles estáticos de un *chunk* que no cambian entre ticks pueden compartir listas inmutables cacheadas (`List.copyOf`) dentro del `WorldSnapshot` sin reconstruir miles de instancias `TileView` cada 16 ms.

---

### 2.3 Tiempo Real con Sensación Táctica vs. Híbrido por Turnos

#### Contexto del Problema
**WhatRemain** toma inspiración dual de *Diablo* (acción visceral isométrica en tiempo real, respuesta inmediata de movimiento y habilidades) y *Fallout* (importancia táctica del posicionamiento, línea de visión, gestión de recursos escasos, radiación y diálogos profundos).

#### Comparativa Estructurada

| Criterio | Tiempo Real Puro *Hack & Slash* Frenético | Turnos Estrictos en Cuadrícula (AP / Iniciativa) | Modo Dual Tiempo Real + Turnos (estilo *Fallout 1/2* o *Pathfinder*) | **Tiempo Real con Ritmo Táctico y Escalado de Tiempo (Elegido)** |
| :--- | :--- | :--- | :--- | :--- |
| **Complejidad de diseño y balance** | Media. | Media. | **Extrema.** Exige equilibrar dos juegos distintos (velocidades continuas vs. puntos de acción discretos) y resolver transiciones de entrada/salida de combate. | **Controlada.** Un único motor de simulación continua basado en ticks deterministas (`FIXED_DT`). |
| **Fidelidad a *Diablo* + *Fallout*** | Pierde el peso táctico y la lectura pausada de *Fallout*. | Pierde el flujo visceral de exploración y combate de *Diablo*. | Alta en papel, pero suele sentirse tosca en uno de los dos modos. | **Óptima.** Combate continuo con tiempos de preparación (*wind-up*), bloqueos de LoS, cobertura, estamina limitada y letalidad táctica. |
| **Soporte para Pausa Táctica opcional** | No previsto. | Innecesario. | Redundante/complejo. | **Trivial arquitectónicamente.** Como `CommandQueue` está separada de `tick(dt)`, pausar (`timeScale = 0.0`) o ralentizar mientras se encolan órdenes de habilidad funciona sin cambiar los sistemas. |
| **Encaje con Diálogos en un solo jugador** | Riesgo de ser atacado mientras se lee texto. | Natural. | Natural. | **Limpio.** Mientras `ActiveDialogueView != null` en solitario, `GameSession` puede congelar los sistemas de combate/IA o mantener el mundo en pausa conversacional. |

#### Decisión y Justificación
Se elige **Tiempo Real con Sensación Táctica sobre bucle determinista de paso fijo**. Mantiene un único modelo matemático coherente para movimiento, proyectiles, enfriamientos y supervivencia (evitando duplicar toda la capa de `whatremain-combat` y `whatremain-world` para turnos y tiempo real), mientras que su ritmo pausado —gobernado por estamina, posicionamiento tras cobertura y telegrafía de ataques— preserva la identidad táctica post-apocalíptica y habilita **Pausa Táctica con órdenes encoladas** de forma gratuita gracias al patrón `CommandQueue`.

---

### 2.4 JavaFX Canvas Inmediato + Overlay UI Híbrido vs. SceneGraph Puro

#### Contexto del Problema
JavaFX ofrece dos paradigmas gráficos: el grafo de escena retenido (`Node`, `ImageView`, `Pane`, CSS) y el lienzo de modo inmediato (`Canvas` + `GraphicsContext`). Un mundo isométrico requiere reordenar la profundidad (eje Z visual) de decenas o cientos de sprites dinámicos entre muros cada vez que una entidad avanza una fracción de celda, pero también requiere interfaces ricas en texto como árboles de diálogo estilo *Fallout* y fichas de inventario.

#### Comparativa Estructurada

| Criterio | Todo en JavaFX SceneGraph (`ImageView` por tile y sprite) | Todo en `Canvas` Inmediato (mundo + botones/diálogos pintados a mano) | **Híbrido: `Canvas` para Mundo Isométrico + SceneGraph Overlay para UI (Elegido)** |
| :--- | :--- | :--- | :--- |
| **Rendimiento en mundo isométrico (miles de tiles + depth sort)** | **Deficiente a escala media/alta.** miles de nodos disparan recálculos de *bounds*, CSS y reordenamiento constante de `ObservableList<Node>` en cada frame. | **Excelente.** Culling directo por viewport + caché de *chunks* en `WritableImage` + barrido lineal de `RenderQueueSorter`. | **Excelente.** El mundo usa exactamente el pipeline inmediato de `Canvas` sin sobrecarga de nodos. |
| **Control de iluminación 2D, niebla de guerra y *cutaway*** | Muy rígido; mezclar modos de fusión (`BlendMode`) entre sub-árboles de nodos es costoso e impredecible. | **Total.** Control píxel/capa directo sobre `GraphicsContext` y buffers *offscreen*. | **Total** sobre el `Canvas` del mundo. |
| **Construcción de HUD, Inventario y Diálogos ramificados** | Excelente (layout automático, *word-wrap*, scroll, foco de teclado, CSS). | **Muy costosa y propensa a bugs.** Reimplementar ajuste de línea, scrollbars, *tooltips* y estados hover en `Canvas` desperdicia semanas. | **Excelente.** `HudAndDialogueOverlay` aprovecha `VBox`, `HBox`, `Label`, `ProgressBar` y CSS nativo sobre un `StackPane`. |
| **Gestión de eventos de entrada** | Compleja por captura/burbujeo entre miles de sprites solapados. | Requiere *hit-testing* manual hasta para botones de UI. | **Limpia.** Los paneles UI activos consumen sus clics; los eventos que pasan al `Canvas` inferior se traducen vía `IsometricProjection.screenToWorld`. |

#### Decisión y Justificación
Se adopta la **arquitectura visual híbrida `StackPane(Canvas worldCanvas, Pane uiOverlay)`** dentro de `whatremain-javafx`:
1. **`worldCanvas` (`IsometricCanvasRenderer`)** renderiza en modo inmediato las capas espaciales: fondo vacío, *chunks* de terreno cacheados, indicadores en suelo, cola ordenada por profundidad (`RenderQueueSorter` unificando muros elevados y `EntityView`s), textos flotantes en espacio de mundo y niebla/iluminación.
2. **`uiOverlay` (`HudAndDialogueOverlay`, con `pickOnBounds = false` en contenedores transparentes)** renderiza en espacio de pantalla las barras de supervivencia, inventario rápido, ficha RPG y ventana de diálogo usando controles nativos de JavaFX estilizados con CSS, dejando pasar hacia el `Canvas` cualquier clic realizado fuera de los paneles activos.

---

### 2.5 Simulación Fixed-Step en el Hilo de AnimationTimer vs. Hilo de Simulación Dedicado

#### Contexto del Problema
`AnimationTimer.handle(long now)` se invoca en el *JavaFX Application Thread* en cada pulso de refresco vertical (típicamente 60 Hz, 120 Hz o 144 Hz según el monitor). Es necesario decidir si `GameSession.tick(FIXED_DT)` corre dentro de ese pulso mediante un acumulador temporal o en un `ScheduledExecutorService` / hilo dedicado independiente.

#### Comparativa Estructurada

| Criterio | Paso Variable (`tick(frameDelta)`) en `AnimationTimer` | **Simulación Fixed-Step (`FIXED_DT = 1/60s`) en `AnimationTimer` (Elegido Fase 1–4)** | Hilo de Simulación Dedicado + `AtomicReference<WorldSnapshot>` (Ruta de Escalado Fase 5–6) |
| :--- | :--- | :--- | :--- |
| **Determinismo físico y de juego** | **Malo.** En un monitor de 144 Hz o durante un *lag spike*, las colisiones y acumuladores de punto flotante divergen. | **Exacto.** `GameSession.tick(1.0 / 60.0)` recibe siempre el mismo `FIXED_DT`, independientemente de si el monitor va a 60 Hz o 144 Hz. | **Exacto** (también usa `FIXED_DT`). |
| **Simplicidad operativa y depuración** | Muy simple. | **Muy simple.** Cero condiciones de carrera (*race conditions*), trazas de pila lineales y cierre limpio de aplicación sin hilos huérfanos. | Moderada; exige gestionar ciclo de vida del hilo, excepciones asíncronas, cola concurrente de eventos y sincronización al guardar/cargar. |
| **Aislamiento ante tirones de renderizado o simulación pesada** | Nulo. | Bueno con tope de acumulador (`MAX_ACCUMULATOR = 0.25s` anti *spiral-of-death*), suficiente mientras `tick()` cueste `< 2–3 ms`. | **Máximo.** Si un recálculo masivo de IA o guardado en disco tarda `8 ms`, el hilo de UI sigue interpolando y respondiendo a `144 FPS`. |
| **Coste de migración gracias a nuestra arquitectura** | Alto si hay estado acoplado. | **Punto de partida ideal.** | **Migración en una sola clase adaptadora (`GameLoopRunner` en `whatremain-javafx`)** sin tocar ningún módulo lógico. |

#### Decisión y Justificación
En las **Fases 1 a 4** se ejecuta la **simulación de paso fijo (`FIXED_DT = 1.0 / 60.0`) en el mismo pulso de `AnimationTimer`** con acumulador temporal acotado (`Math.min(frameSeconds, 0.25)`) e interpolación visual opcional `alpha = accumulator / FIXED_DT`:
- Un tick completo de ECS + A* local + combate para decenas de entidades en Java moderno toma fracciones de milisegundo (`~0.2–1.0 ms`), dejando más de `15 ms` libres por fotograma a 60 FPS sin introducir complejidad concurrente prematura.
- **Diseño preparado para evolución sin reescritura:** Precisamente porque `GameSession` solo recibe comandos por valor (`submit`), produce `WorldSnapshot`s inmutables y drena `GameEvent`s inmutables, si en Fase 5/6 un mapa gigantesco requiriese desacoplar hilos, basta con envolver `GameSession` en un `ThreadedSessionDriver` (`ConcurrentLinkedQueue<GameCommand>` + `AtomicReference<WorldSnapshot>`) dentro de `whatremain-javafx`, **sin cambiar una sola interfaz de dominio**.

---

## 3. Estrategia de Pruebas Unitarias y de Arquitectura

### 3.1 Principios de Testabilidad Derivados de la Separación Hexagonal

En arquitecturas tradicionales de videojuegos donde las entidades extienden `Sprite` o invocan `Canvas` / singletons globales de entrada y reloj (`System.nanoTime()`, `Math.random()`), escribir pruebas unitarias resulta inviable: cualquier test requiere levantar una ventana gráfica, esperar tiempos reales con `Thread.sleep()` y tolerar resultados no deterministas.

La arquitectura de **WhatRemain** convierte casi el **90% del código del proyecto en funciones y máquinas de estados puras sobre memoria**:

1. **Tiempo Controlado por el Test:** La lógica jamás llama a `System.currentTimeMillis()` ni duerme hilos; avanza exclusivamente cuando el test invoca `session.tick(1.0 / 60.0)` tantas veces como desee (600 ticks = 10 segundos de juego simulados en `< 5 ms` de CPU real).
2. **Aleatoriedad Reproducible:** Todo cálculo estocástico (críticos, dispersión de daño, *loot tables*, decisiones de IA) consume una abstracción `RandomSource` con semilla explícita (`SeededRandomSource`), haciendo cada test 100% determinista y repetible.
3. **Sin Toolkit Gráfico en CI:** Ni `whatremain-kernel..runtime` ni siquiera las clases matemáticas de `whatremain-javafx` (`IsometricProjection`, `RenderQueueSorter`, `Camera2D`) instancian `javafx.scene.Node` o `javafx.scene.image.Image`, por lo que se ejecutan en JUnit 5 estándar en cualquier contenedor Linux/Windows headless en cuestión de segundos.

---

### 3.2 Pirámide de Pruebas de WhatRemain

```mermaid
flowchart TD
    L4["Nivel 4: Humo Visual / Manual en whatremain-javafx (5% - Ventana real, CSS, audio, percepcion de fluidez)"]
    L3["Nivel 3: Pruebas de Fitness Arquitectonico JPMS + ArchUnit (10% - Cero javafx en logica, aciclicidad, inmutabilidad)"]
    L2["Nivel 2: Escenarios Headless Multi-Tick sobre GameSession (25% - Flujos completos de 100 a 1000 ticks sin UI)"]
    L1["Nivel 1: Pruebas Unitarias Puras de Dominio y Matematica Isometrica (60% - ECS, A*/LoS ASCII, Combate, Inventario, Dialogos, DepthSort)"]

    L1 --> L2
    L2 --> L3
    L3 --> L4
```

---

### 3.3 Catálogo Concreto de Pruebas Unitarias y de Integración Headless

Gracias al aislamiento estricto de capas, la suite automatizada en JUnit 5 cubre de forma directa y determinista las siguientes ocho familias de pruebas:

#### 1. Matemática Determinista de Combate y Mitigación (`whatremain-combat`)
- **Qué se prueba sin UI:** Fórmulas exactas del `DamagePipeline`, interacción entre umbral plano de armadura y resistencias porcentuales por tipo (`PHYSICAL`, `RADIATION`, `ARCANE_BLIGHT`), topes de resistencia máxima/mínima (incluyendo vulnerabilidades negativas), impactos críticos con `SeededRandomSource`, tiempos de reutilización (`cooldowns`) y muerte limpia de entidades (`alive == false`, transición a `ActionState.DEAD`, entrega exacta de XP).
- **Casos borde obligatorios:**
  - Daño bruto inferior a la armadura plana nunca cura al objetivo (piso mínimo `>= 0` o daño mínimo garantizado de `1` según regla explícita).
  - Dos ataques mortales encolados en el mismo tick contra el mismo enemigo no otorgan XP duplicada ni disparan `EntityDiedEvent` dos veces.
  - Enfriamiento residual con pasos fraccionarios (`tick(0.0166)`) permite volver a atacar exactamente al expirar el acumulador, nunca un tick antes.

#### 2. Pathfinding A* y Línea de Visión sobre Fixtures ASCII (`whatremain-world`)
- **Qué se prueba sin UI:** Un *helper* de test construye instancias de `IsometricMap` a partir de diagramas ASCII legibles directamente en el código de prueba (p. ej. `.` suelo caminable, `#` muro alto que bloquea paso y visión, `~` grieta que bloquea paso pero **no** bloquea visión, `1`/`2` niveles de elevación, `S` origen, `G` destino).
- **Invariantes verificadas:**
  - Optimalidad de longitud/coste de la ruta devuelta y ausencia de *corner-cutting* diagonal ilegal entre dos muros ortogonales adyacentes (`#` en `(1,0)` y `(0,1)` impide cruzar de `(0,0)` a `(1,1)`).
  - Destino encerrado o fuera de límites devuelve ruta vacía/parcial controlada en tiempo acotado (sin bucles infinitos).
  - Simetría y conciencia de altura en LoS: una grieta `~` impide caminar cuerpo a cuerpo pero permite LoS de disparo/visión; un muro `#` bloquea ambos.

#### 3. Invariantes de Inventario, Apilamiento y Peso/Sobrecarga (`whatremain-inventory`)
- **Qué se prueba sin UI:** Operaciones de inserción, apilamiento (`maxStack`), división de pilas, consumo de cargas, descarte y equipamiento.
- **Invariantes verificadas:**
  - **Conservación de cantidad:** Al añadir 15 vendas sobre una pila de `8/10`, la ranura queda en `10/10` y se crea una segunda ranura con `5/10`; si el inventario está lleno, el excedente exacto se reporta sin perder ítems silenciosamente.
  - **Conservación de estadísticas:** Aplicar `equip(item)` seguido de `unequip(slot)` para cualquier combinación de afijos planos y porcentuales devuelve exactamente los valores base iniciales.
  - **Cálculo de peso y umbrales de sobrecarga:** Consumir o soltar un objeto actualiza de inmediato el peso total y conmuta limpiamente el estado de sobrecarga.

#### 4. Evaluación de Condiciones y Ramificación de Diálogos (`whatremain-dialogue`)
- **Qué se prueba sin UI:** Recorrido de `DialogueTree` inyectando implementaciones ligeras en memoria de `ConditionContext` (sin necesidad siquiera de levantar un `IsometricMap` o motor de combate).
- **Invariantes verificadas:**
  - Una opción con requisito de atributo/habilidad o posesión de reliquia aparece bloqueada o filtrada (`available == false` en `DialogueOptionView`) cuando el `ConditionContext` no cumple el umbral, y se habilita inmediatamente cuando lo cumple.
  - Intentar enviar un `ChooseDialogueOptionCommand` con un `optionId` inexistente o `available == false` es rechazado de forma segura (protección contra comandos inválidos o desincronizados).
  - Validador estructural sobre todos los diálogos definidos: todo `nextNodeId` referencia un nodo existente o finaliza explícitamente la conversación (`ActiveDialogueView == null`).

#### 5. Degradación de Supervivencia y Efectos de Estado por Ticks (`whatremain-combat` / `whatremain-inventory`)
- **Qué se prueba sin UI:** Evolución matemática de corrupción arcana, radiación, regeneración de estamina y estados periódicos (`BLEEDING`, `IRRADIATED`) a lo largo de cientos de ticks exactos.
- **Invariantes verificadas:**
  - Permanecer exactamente `180 ticks` (`3.0 s` a 60 Hz) dentro de una zona de corrupción acumula la cifra exacta esperada en `corruption` sin deriva numérica y respeta el techo `[0, maxCorruption]`.
  - Usar un consumible purificador reduce la corrupción dentro de los límites válidos (`>= 0`) y consume exactamente `1` unidad de la ranura correspondiente.

#### 6. Escenarios de Juego Completos *Headless* Multi-Tick (`whatremain-runtime`)
- **Qué se prueba sin UI:** Pruebas de aceptación de dominio sobre `GameSession.createDemoSession()` que simulan partidas reales de 200 a 1.000 ticks en JUnit 5:
  1. Inspeccionar `WorldSnapshot` inicial (`tickNumber == 0`, jugador vivo, enemigos/botín/NPC presentes).
  2. Enviar `MovePlayerToCommand` hacia un alijo de suministros -> ejecutar `N` ticks -> verificar que `(worldX, worldY)` del jugador converge al destino sorteando muros y `ActionState` vuelve a `IDLE`.
  3. Enviar `InteractWithEntityCommand` sobre el alijo -> `tick` -> verificar nuevo `ItemSlotView` en `PlayerHudView.inventory()` y emisión del evento de saqueo en `drainEvents()`.
  4. Acercarse o enviar `AttackTargetCommand` sobre una criatura hostil -> avanzar ticks de combate -> verificar reducción mutua de HP, uso de consumible con `UseInventorySlotCommand`, muerte del enemigo y aumento de `xp` del jugador.
  5. Enviar `InteractWithEntityCommand` sobre el NPC -> verificar apertura de `ActiveDialogueView` -> enviar `ChooseDialogueOptionCommand` -> verificar transición o cierre limpio del diálogo.

#### 7. Matemática de Coordenadas Isométricas y Comparador de Profundidad (`whatremain-javafx` sin Toolkit)
- **Qué se prueba sin UI:** Las clases `IsometricProjection`, `Camera2D` y `RenderQueueSorter` dentro de `whatremain-javafx` se diseñan sobre tipos primitivos (`double`, `int`) y records de `whatremain-runtime`, por lo que se prueban con JUnit 5 puro sin llamar a `Platform.startup`:
  - **Identidad de ida y vuelta (*Round-trip*):** Para cualquier `(worldX, worldY, elevation)` y estado de cámara `(camX, camY, zoom)`, proyectar `worldToScreen` y aplicar la inversa `screenToWorld` para esa misma elevación recupera `(worldX, worldY)` con error `< 1e-6`.
  - **Contrato estricto de `Comparator` en `RenderQueueSorter`:** Verificación de reflexividad (`compare(a,a) == 0`), antisimetría (`sgn(compare(a,b)) == -sgn(compare(b,a))`) y transitividad sobre cientos de combinaciones de `TileView` elevados y `EntityView` en bordes de sub-celda, garantizando que `List.sort` (`TimSort`) jamás lance excepciones en producción y que una entidad detrás de un muro (`worldX + worldY` menor) se pinte siempre antes que dicho muro.
  - **Frustum Culling:** Verificar que solo los tiles dentro del rectángulo expandido de cámara son seleccionados para dibujo.

#### 8. Persistencia Determinista y Esquemas Declarativos de Contenido (`whatremain-world` / `whatremain-runtime`)
- **Qué se prueba sin UI:** Validación de carga de mapas, tablas de botín y grafos de diálogo desde JSON, así como el ciclo completo *Save/Load* de `GameSession` (Fases 2–5):
  - **Equivalencia de Simulación Post-Carga:** Guardar el estado en el tick `T`, restaurarlo en una nueva instancia de `GameSession` y avanzar `K` ticks adicionales con los mismos `GameCommand`s produce un `WorldSnapshot` idéntico al de una sesión que nunca se detuvo.
  - **Integridad Referencial de Definiciones:** Ningún mapa o tabla de encuentro referencia un `terrainId`, `archetypeId` o `itemId` ausente en `DefinitionRegistry<T>`.

---

### 3.4 Reglas Automatizadas de Arquitectura (JPMS + ArchUnit)

Confiar únicamente en revisiones manuales de código para mantener la arquitectura limpia falla a medida que el proyecto crece de Fase 1 a Fase 6. Por ello, **WhatRemain** protege sus fronteras mediante **dos barreras automatizadas complementarias**:

#### Barrera 1 — Tiempo de Compilación (Maven + JPMS `module-info.java`)
1. Los `pom.xml` de `whatremain-kernel`, `whatremain-world`, `whatremain-combat`, `whatremain-inventory`, `whatremain-dialogue` y `whatremain-runtime` **no declaran ninguna dependencia** hacia `org.openjfx:javafx-*`. Incluso si un desarrollador escribe accidentalmente `import javafx.scene.paint.Color;` en `whatremain-combat`, `javac` aborta inmediatamente la compilación.
2. Cada módulo declara su `module-info.java` exportando únicamente sus paquetes de contrato público (ocultando implementaciones internas si procede) y exigiendo solo los módulos permitidos en la matriz arquitectónica (por ejemplo, `com.whatremain.dialogue` solo hace `requires transitive com.whatremain.kernel;`, impidiendo cualquier acoplamiento accidental hacia `combat` o `inventory`).

#### Barrera 2 — Tiempo de Pruebas Automatizadas (ArchUnit en `mvn test`)
En el módulo integrador (`whatremain-runtime` o módulo de verificación transversal) se incluyen pruebas de *fitness* arquitectónico con **ArchUnit** (o escaneo equivalente de bytecode/AST en JUnit 5) que verifican automáticamente en cada ejecución de `mvn test`:

```java
// Ejemplo representativo de reglas ArchUnit para WhatRemain
@AnalyzeClasses(packages = "com.whatremain")
class ArchitectureFitnessTest {

    @ArchTest
    static final ArchRule logicModulesMustNeverDependOnJavaFxOrAwt =
        noClasses()
            .that().resideInAnyPackage(
                "com.whatremain.kernel..",
                "com.whatremain.world..",
                "com.whatremain.combat..",
                "com.whatremain.inventory..",
                "com.whatremain.dialogue..",
                "com.whatremain.runtime.."
            )
            .should().dependOnClassesThat().resideInAnyPackage(
                "javafx..",
                "com.whatremain.javafx..",
                "java.awt..",
                "javax.swing.."
            );

    @ArchTest
    static final ArchRule domainModulesMustNotDependUpwardsOnRuntime =
        noClasses()
            .that().resideInAnyPackage(
                "com.whatremain.kernel..",
                "com.whatremain.world..",
                "com.whatremain.combat..",
                "com.whatremain.inventory..",
                "com.whatremain.dialogue.."
            )
            .should().dependOnClassesThat().resideInAPackage("com.whatremain.runtime..");

    @ArchTest
    static final ArchRule snapshotsAndCommandsMustBeImmutableRecords =
        classes()
            .that().resideInAnyPackage(
                "com.whatremain.runtime.snapshot..",
                "com.whatremain.runtime.command.."
            )
            .and().areNotEnums()
            .and().areNotInterfaces()
            .should().beRecords();
}
```

#### Resumen de Garantías de la Estrategia de Testing

| Riesgo Clásico en Juegos Indie/RPG | Mecanismo Preventivo en `WhatRemain` | Cuándo Falla si se Viola |
| :--- | :--- | :--- |
| Lógica de negocio filtrada en controladores UI (`javafx.*` en dominio) | `pom.xml` sin OpenJFX + `module-info.java` + regla ArchUnit | En compilación (`javac`) y en `mvn test` |
| Dependencias circulares entre Combate, Inventario y Diálogo | Grafo acíclico hacia `whatremain-kernel` + puerto `ConditionContext` | En compilación JPMS (`cyclic dependence`) |
| Bugs intermitentes de renderizado por mutación concurrente de entidades | `WorldSnapshot` y `GameCommand` forzados como `record`s inmutables | En revisión de tipos / regla ArchUnit |
| Regresiones en fórmulas de daño, peso o rutas A* al añadir contenido | Suite JUnit 5 determinista con `SeededRandomSource` y mapas ASCII | En `< 3 segundos` al ejecutar `mvn test` |
| Artefactos visuales de sprites atravesando muros isométricos | Tests unitarios del contrato `Comparator` y casos borde en `RenderQueueSorter` | En `mvn test -pl whatremain-javafx` sin abrir ventana |
