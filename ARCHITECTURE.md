# WhatRemain — Arquitectura de Software y Guía Maestra del Proyecto

> **Género y Ambientación**: ARPG / CRPG Táctico Isométrico 2D Post-Apocalíptico de Fantasía Oscura (inspirado en *Fallout 1/2* y *Diablo I/II*).  
> **Plataforma Técnica**: Java 21 (JPMS `module-info.java`, `records`, `sealed interfaces`) + Maven Multi-Módulo (`0.1.0-SNAPSHOT`) + JavaFX 21 (`Canvas` + `SceneGraph` híbrido).  
> **Principio Rector**: **Separación hexagonal estricta al 100 %** entre la simulación lógica pura y la capa visual en JavaFX.

---

## 1. Visión Ejecutiva de la Arquitectura

**WhatRemain** está diseñado desde el primer corte vertical para evitar el antipatrón más habitual en videojuegos construidos sobre frameworks de escritorio: acoplar las entidades del mundo, el combate o el inventario a tipos visuales (`javafx.scene.*`, `javafx.beans.value.ObservableValue`, imágenes o temporizadores de interfaz).

La arquitectura divide el sistema en **dos hemisferios estrictamente aislados** en tiempo de compilación mediante Maven y el sistema de módulos de la plataforma Java (**JPMS**):

1. **Núcleo de Dominio y Simulación Pura (6 módulos Java 21 — cero dependencias `javafx.*`)**:
   - `whatremain-kernel`, `whatremain-world`, `whatremain-combat`, `whatremain-inventory`, `whatremain-dialogue` y `whatremain-runtime`.
   - Modela las entidades mediante un **ECS ligero tipado y determinista**, resuelve geometría isométrica continua/discreta con elevación, línea de visión (LoS) y navegación **A\***, ejecuta el pipeline híbrido de daño (*Umbral de Armadura* estilo *Fallout* + *Resistencias* estilo *Diablo*), gestiona inventario/peso/corrupción y evalúa árboles de diálogo ramificados desacoplados.
   - Corre al **100 % en modo *headless*** en milisegundos bajo JUnit 5 sin inicializar el toolkit gráfico de JavaFX.
2. **Adaptador Primario/Secundario de Presentación (`whatremain-javafx`)**:
   - Es el **único módulo** que conoce `org.openjfx:*`.
   - Conduce el reloj de paso fijo (`FIXED_DT = 1/60 s`) desde `AnimationTimer`, traduce eventos de ratón/teclado a registros inmutables `GameCommand` usando proyección dimétrica inversa `2:1`, y renderiza cada `WorldSnapshot` inmutable junto con los `GameEvent` drenados sobre una vista híbrida `StackPane(Canvas worldCanvas, HudAndDialogueOverlay)`.

```mermaid
flowchart LR
    subgraph FX["Hemisferio Visual — whatremain-javafx (Único con javafx.*)"]
        IN["JavaFxInputController +\nInputTranslator"]
        LOOP["FixedStepGameLoop\n(AnimationTimer, FIXED_DT=1/60s)"]
        ISO["IsometricProjection (64x32) +\nCamera2D + RenderQueueSorter"]
        CVS["IsometricCanvasRenderer\n(Capas 0..4 + WallCutaway)"]
        HUD["HudAndDialogueOverlay\n(Capa 5 SceneGraph)"]
    end

    subgraph PORT["Frontera Hexagonal Inmutable"]
        CMD["GameCommand\n(Intenciones de entrada)"]
        SNAP["WorldSnapshot\n(Estado inmutable de lectura)"]
        EVT["List de GameEvent\n(Hechos transitorios VFX/SFX)"]
    end

    subgraph CORE["Hemisferio Lógico Puro — Java 21 Estándar (CERO javafx.*)"]
        RT["whatremain-runtime\n(GameSession)"]
        WLD["whatremain-world\n(IsometricMap, Elevación, LoS, A*)"]
        CMB["whatremain-combat\n(CombatResolver, Resistencias, IA)"]
        INV["whatremain-inventory\n(Items, Equipo, Peso, Corrupción, XP)"]
        DLG["whatremain-dialogue\n(DialogueTree, Condition, Sealed Effects)"]
        KRN["whatremain-kernel\n(ECS Tipado, CommandQueue, EventBus, AssetId)"]

        RT --> WLD
        RT --> CMB
        RT --> INV
        RT --> DLG
        RT --> KRN
        CMB --> WLD
        WLD --> KRN
        CMB --> KRN
        INV --> KRN
        DLG --> KRN
    end

    IN -->|"submit(cmd)"| CMD --> RT
    LOOP -->|"tick(1/60)"| RT
    RT -->|"snapshot()"| SNAP
    RT -->|"drainEvents()"| EVT
    SNAP --> ISO --> CVS
    SNAP --> HUD
    SNAP --> IN
    EVT --> CVS
    EVT --> HUD
```

---

## 2. Mapa de Navegación de los Entregables y Guías Técnicas

Toda la especificación detallada en español se organiza en cuatro documentos técnicos bajo `docs/`, respaldados por la implementación ejecutable de la **Fase 1** y el pipeline editable de assets en [`assets/`](assets/README.md):

| Entregable / Guía | Documento Maestro | Síntesis de Contenidos Clave |
| :--- | :--- | :--- |
| **1. Estructura de paquetes y módulos**, responsabilidades y matriz de dependencias permitidas | [`docs/01-modulos-y-capa-logica.md`](docs/01-modulos-y-capa-logica.md) *(§1 – §2)* | Árbol de los 7 módulos Maven/JPMS, matriz explícita de dependencias prohibiendo `javafx.*` en lógica, encapsulación fuerte de `whatremain-runtime` y partición limpia de **gestión de recursos** entre definiciones lógicas (`AssetId`, `DefinitionRegistry`) y activos visuales (`VisualAssetCatalog`). |
| **2. Interfaces y clases principales de la capa lógica** (entidades, mundo, combate, inventario, diálogos, eventos) | [`docs/01-modulos-y-capa-logica.md`](docs/01-modulos-y-capa-logica.md) *(§3)* | ECS tipado (`EntityId`, `Component`, `EntityWorld`, `GameSystem`), protocolo CQRS en tiempo real (`CommandQueue`, `EventBus`, `WorldSnapshot`), mundo lógico (`GridCoord`, `WorldPos`, `IsometricMap`, LoS Bresenham 3D, `AStarPathfinder`), combate (`CombatResolver`, `ResistanceProfile`, `AiBehaviorComponent`), inventario/supervivencia (`InventoryComponent`, `EquipmentComponent`, `SurvivalStatsComponent`) y diálogos (`DialogueContext`, `DialogueCondition`, `sealed interface DialogueEffect`, `DialogueTree`). |
| **3. Punto de integración con JavaFX** (game loop, renderizado isométrico y traducción de entrada a comandos) | [`docs/02-javafx-e-isometrico.md`](docs/02-javafx-e-isometrico.md) *(§1 – §2)* | `FixedStepGameLoop` sobre `AnimationTimer` con acumulador fijo (`FIXED_DT = 1/60s`), tope anti-*spiral of death* e interpolación `alpha`; `JavaFxInputController` + `InputTranslator` (conversión ortogonal WASD isométrica y *picking* contextual ratón $\rightarrow$ `GameCommand`); y `VisualAssetManager` / `VisualAssetCatalog` con pivote en los pies, carga PNG externa/classpath y respaldo procedural. |
| **4. Estrategia de renderizado isométrico 2D en JavaFX** (coordenadas, ordenamiento de profundidad y capas) | [`docs/02-javafx-e-isometrico.md`](docs/02-javafx-e-isometrico.md) *(§3)* | Arquitectura híbrida `StackPane(Canvas, HudAndDialogueOverlay)`, álgebra exacta dimétrica `2:1` (`64x32 px`, `ELEVATION_STEP = 16 px`), *picking* inverso consciente de elevación, *frustum culling* analítico, Algoritmo del Pintor topológico sub-celda (`RenderQueueSorter`), huellas multi-celda, translucidez elíptica de muros (`WallCutawayEvaluator`) y pipeline de 6 capas (Capas 0..5 con `TerrainChunkCache`). |
| **5. Plan de implementación por fases ordenado por dependencias**, trade-offs de diseño y estrategia de pruebas unitarias | [`docs/03-fases-tradeoffs-y-testing.md`](docs/03-fases-tradeoffs-y-testing.md) *(§1 – §3)* | Hoja de ruta incremental **Fases 1 a 6** comenzando por el *Vertical Architectural Slice* jugable; 5 tablas comparativas de trade-offs (ECS tipado vs OOP vs Archetype ECS; Snapshots/Commands vs `Observable`; Tiempo real táctico vs Turnos; `Canvas` híbrido vs SceneGraph; hilo único fixed-step vs hilo dedicado); y catálogo de 8 familias de tests JUnit 5 *headless* + barreras JPMS/ArchUnit. |
| **6. Guía práctica de Assets y Modificación (`F5`)** | [`docs/04-guia-de-assets-y-modificacion.md`](docs/04-guia-de-assets-y-modificacion.md) | Catálogo completo de todos los `terrainId` (8), `archetypeId` (9) e `itemId` (5) reales del juego, cascada `Disco externo (./assets/) -> Classpath -> Procedural`, plantillas en píxeles/pivotes para baldosas `64x32`, muros, *sprite sheets* de 8 direcciones e iconos, recarga en caliente con `F5` y recetas paso a paso para añadir contenido nuevo. |

---

## 3. Síntesis de Decisiones Arquitectónicas Clave (Trade-offs)

1. **ECS Ligero Tipado (`EntityWorld`) frente a Herencia OOP Clásica**:
   Evita jerarquías rígidas (`Actor -> Monster / NPC`) y clases *God Object*, permitiendo componer libremente entidades híbridas propias de *Fallout/Diablo* (puertas destructibles, cofres con trampa, NPCs que pueden entrar en combate) con código Java 21 idiomático y determinista.
2. **`CommandQueue` + `WorldSnapshot` Inmutable + `GameEvent` frente a `javafx.beans.Observable`**:
   Impide que `javafx.base` contamine el dominio, elimina mutaciones a mitad de tick por cascadas de *listeners*, facilita *Save/Load* determinista y permite migrar la simulación a un hilo dedicado con `AtomicReference<WorldSnapshot>` sin tocar los módulos lógicos.
3. **Tiempo Real con Ritmo Táctico sobre Paso Fijo (`1/60 s`)**:
   Combina la respuesta visceral de exploración y combate de *Diablo* con el posicionamiento táctico, línea de visión, gestión de estamina/corrupción y diálogos pausados de *Fallout*, habilitando pausa táctica con órdenes encoladas sin duplicar motores de reglas.
4. **Renderizado Híbrido `StackPane(Canvas worldCanvas, HudAndDialogueOverlay)`**:
   `Canvas` ofrece rendimiento óptimo y control total para miles de celdas cacheadas por *chunks*, ordenamiento dinámico de profundidad a 60 FPS y recorte translúcido de muros, mientras que el overlay `SceneGraph` resuelve con nitidez tipográfica el HUD, el cinturón de inventario y los cuadros de diálogo ramificados.
5. **Núcleo Matemático Isométrico Libre del Toolkit (`com.whatremain.javafx.iso`)**:
   Incluso dentro de `whatremain-javafx`, las clases geométricas y de ordenamiento (`IsometricProjection`, `Camera2D`, `FixedStepClock`, `RenderQueueSorter`, `WallCutawayEvaluator`, `InputTranslator`) carecen de imports `javafx.*`, permitiendo validar con JUnit 5 todas las invariantes de proyección y profundidad sin servidor gráfico.

---

## 4. Estructura del Código Implementado (Prototipo Fase 1 — *Vertical Slice*)

El repositorio incluye una implementación completa, compilable y jugable de la **Fase 1 ("Ruinas del Bastión Ceniza")** que ejercita los 7 módulos de extremo a extremo:

```text
c:\Opens\what-remain\
├── ARCHITECTURE.md                            # Índice ejecutivo y guía de compilación/ejecución
├── pom.xml                                    # Agregador Maven (Java 21, 7 módulos en orden topológico)
├── assets/                                    # Carpeta editable de PNGs externos (tiles, walls, entities, icons) + F5
├── docs/
│   ├── 01-modulos-y-capa-logica.md            # Entregables 1 y 2
│   ├── 02-javafx-e-isometrico.md              # Entregables 3 y 4
│   ├── 03-fases-tradeoffs-y-testing.md        # Entregable 5, Trade-offs y Estrategia de Testing
│   └── 04-guia-de-assets-y-modificacion.md    # Guía práctica de Assets, Sprite Sheets, IDs y Modding
├── whatremain-kernel/                         # ECS tipado, CommandQueue, EventBus, AssetId, DefinitionRegistry
├── whatremain-world/                          # GridCoord, WorldPos, IsometricMap (elevación/LoS), AStarPathfinder
├── whatremain-combat/                         # CombatResolver, DamagePacket, ResistanceProfile, AiBehaviorComponent
├── whatremain-inventory/                      # InventoryComponent, EquipmentComponent, LootContainer, SurvivalStats
├── whatremain-dialogue/                       # DialogueTree, DialogueCondition, sealed DialogueEffect, Context
├── whatremain-runtime/                        # Fachada GameSession, Commands, WorldSnapshot y DemoScenarioFactory
└── whatremain-javafx/                         # WhatRemainFxApplication, FixedStepGameLoop, IsometricCanvasRenderer, HUD
```

### Contenido del Escenario Demo (`GameSession.createDemoSession()`)
- **Mapa Isométrico `16x16` con Elevación y Peligros**: carretera agrietada, muros en ruinas que bloquean paso y visión (`elevation = 2`, `blocksSight = true`), ciénaga radiactiva/arcana (`blighted_mire`), abismo irradiado (`blocksSight = false`, `walkable = false`) y terraza escalonada de santuario (`elevation = 1..2`) accesible por rampas.
- **Superviviente Jugable (`Errante del Yermo`)**: navegación A* al clicar suelo, movimiento directo WASD con deslizamiento contra muros, inventario inicial, equipo y medidores de salud, vigor y corrupción.
- **Amenazas Hostiles con IA (`Necrófago Ceniza` y `Saqueador del Yermo`)**: detección por radio + línea de visión real, persecución A*, ataque con enfriamiento y retorno a posición base (*leash*).
- **Contenedores de Botín y Supervivencia**: alijos saqueables con vendas, bálsamos purificadores de corrupción y reliquias equipables.
- **NPC con Diálogo Ramificado**: conversación interactiva con condiciones de disponibilidad y efectos sellados (`SetFlagEffect`, `GrantItemEffect`, `ModifyCorruptionEffect`, `GrantXpEffect`, `HealPlayerEffect`).

---

## 5. Estado de Verificación Arquitectónica y Suite de Pruebas

La base de código ha sido verificada automáticamente frente a todas las invariantes arquitectónicas:

- **Aislamiento de Capas Verificado (`0` fugas)**: escaneo estático completo sobre `.java` y `pom.xml` en `whatremain-kernel`, `whatremain-world`, `whatremain-combat`, `whatremain-inventory`, `whatremain-dialogue` y `whatremain-runtime` confirma **cero referencias** a `javafx.*`, `org.openjfx.*`, `java.awt.*` o `javax.swing.*`.
- **Encapsulación JPMS Estricta**: `whatremain-runtime` exporta únicamente `com.whatremain.runtime`, `com.whatremain.runtime.command` y `com.whatremain.runtime.snapshot`; los módulos internos y el paquete `content` permanecen inaccesibles para `whatremain-javafx`.
- **Compilación y Pruebas Unitarias (`40 / 40` tests JUnit 5 en verde)**:

| Módulo | Clases de Prueba | Tests | Qué Valida (100 % Headless) |
| :--- | :--- | :---: | :--- |
| `whatremain-kernel` | `KernelEcsAndMessagingTest` | 4 | Ciclo de vida ECS, consultas multi-componente, `CommandQueue`, `EventBus` y registros. |
| `whatremain-world` | `IsometricMapAndPathfindingTest` | 4 | Restricciones de elevación/rampas, prevención de *corner-cutting*, LoS 3D y rutas óptimas A*. |
| `whatremain-combat` | `CombatResolverTest` | 3 | Mitigación híbrida armadura plana + resistencias, críticos deterministas y letalidad. |
| `whatremain-inventory` | `InventoryAndSurvivalTest` | 3 | Apilamiento de ítems, cálculo de peso/sobrecarga, bonos de equipo, corrupción y subida de nivel. |
| `whatremain-dialogue` | `DialogueTreeEvaluationTest` | 1 | Visibilidad/disponibilidad condicional de opciones y despacho de efectos desacoplados. |
| `whatremain-runtime` | `GameSessionHeadlessSimulationTest` | 4 | Partida completa multi-tick sin UI (movimiento A*, saqueo, combate, uso de ítem y diálogo). |
| `whatremain-javafx` | `IsometricProjectionTest`, `RenderQueueSorterTest`, `InputTranslatorTest`, `FixedStepClockTest`, `JavaFxRuntimeContractIntegrationTest`, `AssetPipelineTest` | 21 | Ida y vuelta mundo $\leftrightarrow$ pantalla con cámara/elevación, Painter's Algorithm, traducción de input, cascada de resolución de assets/sprite sheets y contrato runtime. |
| **Total Reactor** | **12 suites JUnit 5** | **40** | **0 fallos, 0 errores, ejecución total < 10 s** |

---

## 6. Guía Rápida de Compilación, Pruebas y Ejecución

### Requisitos Previos
- **JDK 21+** (`java -version`)
- **Apache Maven 3.9+** (`mvn -version`)

### 1. Compilar todo el reactor y ejecutar las 40 pruebas unitarias (modo headless)
```powershell
cd c:\Opens\what-remain
mvn clean test
```

### 2. Ejecutar únicamente los 6 módulos de lógica pura (sin compilar ni tocar JavaFX)
```powershell
mvn test -pl whatremain-kernel,whatremain-world,whatremain-combat,whatremain-inventory,whatremain-dialogue,whatremain-runtime
```

### 3. Lanzar el prototipo jugable isométrico en JavaFX
Desde la raíz `c:\Opens\what-remain` (funciona directamente incluso tras `mvn clean`, ya que `whatremain-parent` y los 6 módulos lógicos configuran `<skip>true</skip>` en `javafx-maven-plugin` y solo `whatremain-javafx` activa `<skip>false</skip>`):
```powershell
cd c:\Opens\what-remain
mvn javafx:run
```

O seleccionando explícitamente el cliente y sus dependencias en el reactor:
```powershell
mvn -pl whatremain-javafx -am javafx:run
```

*(Opcional — prueba de humo automatizada de ventana/renderizado de 3 fotogramas reales y cierre limpio)*:
```powershell
mvn javafx:run "-Djavafx.args=--smoke-test"
```

### Controles del Prototipo Jugable (`whatremain-javafx`)

| Entrada | Acción en el Juego |
| :--- | :--- |
| **Clic Izquierdo en Suelo** | Calcula ruta **A\*** y desplaza al superviviente (`MovePlayerToCommand`). |
| **Clic Izquierdo en Enemigo** | Se aproxima hasta rango de arma y ataca (`AttackTargetCommand`). |
| **Clic Izquierdo en Botín / NPC** | Se aproxima y saquea el contenedor o inicia diálogo (`InteractWithEntityCommand`). |
| **`W` `A` `S` `D` / Flechas** | Movimiento continuo en las direcciones visuales de la pantalla isométrica (`MovePlayerDirectionCommand`). |
| **Teclas `1` – `8` (o clic en HUD)** | Usa consumible o equipa objeto de la ranura rápida (`UseInventorySlotCommand`), o elige opción de diálogo si hay conversación activa (`ChooseDialogueOptionCommand`). |
| **Arrastrar Clic Derecho / Central** | Desplaza libremente la cámara (`Camera2D`) por el mapa. |
| **Rueda del Ratón** | Zoom progresivo centrado en el cursor (`0.5x` – `2.5x`). |
| **`Espacio` o `C`** | Recentra y reactiva el seguimiento suave de cámara sobre el superviviente. |
| **`F5`** | Recarga en caliente los assets PNG/sprite sheets desde `./assets/` e invalida la caché de terreno sin reiniciar. |
