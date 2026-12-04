# 02 — Integración con JavaFX y Estrategia de Renderizado Isométrico 2D

> **Proyecto**: *WhatRemain* — RPG de acción y supervivencia post-apocalíptico de fantasía oscura en perspectiva isométrica 2D (inspirado en *Fallout 1/2* y *Diablo I/II*).  
> **Módulo cubierto**: `whatremain-javafx` (`com.whatremain.javafx`)  
> **Alcance del documento**: Entregable 3 (*Punto de integración con JavaFX*) y Entregable 4 (*Estrategia de renderizado isométrico 2D en JavaFX*).

---

## 1. Principios Rectores de la Capa Visual (`whatremain-javafx`)

En la arquitectura hexagonal/modular de **WhatRemain**, el módulo `whatremain-javafx` actúa simultáneamente como **adaptador primario** (captura eventos físicos de ratón y teclado de JavaFX y los traduce en intenciones lógicas `GameCommand`) y como **adaptador secundario de presentación** (consume instantáneas inmutables `WorldSnapshot` y eventos de dominio `GameEvent` emitidos por `whatremain-runtime` para proyectarlos en pantalla y audio).

```mermaid
flowchart LR
    subgraph JavaFX["Módulo whatremain-javafx (Único con javafx.*)"]
        Loop["FixedStepGameLoop\n(AnimationTimer)"]
        Input["JavaFxInputController +\nInputTranslator"]
        Cam["Camera2D &\nIsometricProjection"]
        Sorter["RenderQueueSorter &\nWallCutawayEvaluator"]
        Assets["VisualAssetManager /\nVisualAssetCatalog"]
        CanvasR["IsometricCanvasRenderer\n(Capas 0..4 en Canvas)"]
        Overlay["HudAndDialogueOverlay\n(Capa 5 en SceneGraph)"]
    end

    subgraph Runtime["Módulos Puros Java (Cero javafx.*)"]
        Session["GameSession\n(whatremain-runtime)"]
        Cmd["GameCommand\n(whatremain-kernel / runtime)"]
        Snap["WorldSnapshot\n(inmutable)"]
        Ev["List<GameEvent>\n(drainEvents)"]
    end

    Input -->|"traduce con Cam"| Cmd
    Cmd -->|"session.submit(cmd)"| Session
    Loop -->|"session.tick(FIXED_DT)"| Session
    Session -->|"session.snapshot()"| Snap
    Session -->|"session.drainEvents()"| Ev
    Snap --> CanvasR
    Snap --> Overlay
    Snap --> Input
    Ev --> CanvasR
    Ev --> Overlay
    Ev --> Assets
    Cam --> CanvasR
    Sorter --> CanvasR
    Assets --> CanvasR
```

### Invariantes arquitectónicas estrictas
1. **Unidireccionalidad de dependencias**: `whatremain-javafx` requiere `com.whatremain.runtime` (y transitivamente `com.whatremain.kernel` para las interfaces marcador `GameCommand` y `GameEvent`) más `javafx.controls` / `javafx.graphics`. Ningún módulo de dominio (`kernel`, `world`, `combat`, `inventory`, `dialogue`, `runtime`) declara ni importa paquetes `javafx.*`.
2. **Núcleo matemático isométrico libre del toolkit (`com.whatremain.javafx.iso`)**: Las clases `IsometricProjection`, `Camera2D`, `RenderQueueSorter`, `WallCutawayEvaluator` e `InputTranslator` están escritas en Java puro sin referenciar `javafx.scene.*` ni `javafx.geometry.*`. Esto permite ejecutar pruebas unitarias deterministas con JUnit 5 en milisegundos sin inicializar el *JavaFX Application Thread* ni requerir servidor gráfico (*headless CI*).
3. ** Estado visual efímero separado del estado de juego**: Animaciones de *sprites*, partículas de ceniza, textos flotantes de daño, destellos de impacto, posición suave de cámara (`Camera2D`) y cachés de *chunks* de terreno viven exclusivamente en `whatremain-javafx`. Si se destruye y recrea la ventana JavaFX en mitad de una partida conectándola a la misma instancia de `GameSession`, el estado lógico del mundo permanece intacto.

### Estructura de paquetes de `whatremain-javafx`

| Paquete | Clases principales | ¿Importa `javafx.*`? | Responsabilidad |
| :--- | :--- | :---: | :--- |
| `com.whatremain.javafx` | `WhatRemainFxApplication`, `FixedStepGameLoop` | Sí (`Application`, `AnimationTimer`) | Arranque de ventana, composición del `StackPane` híbrido y bucle principal con acumulador de tiempo fijo. |
| `com.whatremain.javafx.iso` | `IsometricProjection`, `Camera2D`, `FixedStepClock`, `RenderQueueSorter`, `RenderableItem`, `RenderSubLayer`, `WallCutawayEvaluator`, `ScreenPoint`, `WorldPoint`, `TileBounds`, `TileCoord` | **No** (100 % puro Java) | Proyección dimétrica 2:1 directa/inversa, reloj de paso fijo, *picking* con elevación, *frustum culling*, Algoritmo del Pintor topológico y cálculo de recorte de muros. |
| `com.whatremain.javafx.input` | `InputTranslator`, `JavaFxInputController` | `InputTranslator`: **No**<br>`JavaFxInputController`: Sí | Traducción pura de clics/teclas a `GameCommand` (`InputTranslator`) y enlace de oyentes de `Scene`/`Canvas` (`JavaFxInputController`). |
| `com.whatremain.javafx.asset` | `VisualAssetManager`, `VisualAssetCatalog`, `AssetPathResolver`, `SpriteSheetLayout`, `ResolvedAssetSource`, `SpriteFrame` | `AssetPathResolver`, `SpriteSheetLayout`: **No**<br>`VisualAssetCatalog`: Sí (`Image`, `WritableImage`) | Resolución de PNGs externos (`./assets/`), recursos de classpath (`/assets/`), hojas de sprites 8-direcciones, recarga en caliente (`F5`) y respaldo procedural. |
| `com.whatremain.javafx.render` | `IsometricCanvasRenderer`, `TerrainChunkCache`, `FloatingCombatText` | Sí (`Canvas`, `GraphicsContext`) | Pipeline de renderizado inmediato de las capas 0 a 4 sobre `Canvas`. |
| `com.whatremain.javafx.ui` | `HudAndDialogueOverlay` | Sí (`BorderPane`, `HBox`, `VBox`, `Label`, `Button`, `ProgressBar`) | Capa 5 retenida: HUD de salud/vigor/corrupción, cinturón rápido de inventario y cuadro modal de diálogo ramificado estilo *Fallout*. |

---

## 2. Punto de Integración con JavaFX (Entregable 3)

### 2.1 Bucle de Juego con `AnimationTimer` y Acumulador de Paso Fijo (`FixedStepGameLoop`)

`javafx.animation.AnimationTimer` invoca `handle(long nowNanos)` una vez por pulso de renderizado de Prism (típicamente sincronizado por VSync a 60 Hz, 120 Hz o 144 Hz, pero sujeto a fluctuaciones por recolección de basura o bloqueo del gestor de ventanas del sistema operativo al arrastrar la barra de título en Windows).

Alimentar `GameSession.tick(dt)` directamente con un `dt` variable acoplaría la física de movimiento, los *cooldowns* de combate y la acumulación de corrupción a la tasa de refresco del monitor, provocando errores de túnel en colisiones e imposibilitando reproducir partidas en tests. Por ello, `FixedStepGameLoop` implementa el patrón canónico **Fixed-Timestep Accumulator con protección contra *Spiral of Death* e interpolación opcional `alpha`**:

- **Paso lógico fijo (`FIXED_DT`)**: $\Delta t_{\text{fijo}} = \frac{1}{60}\text{ s} \approx 0.0166667\text{ s}$.
- **Tope de delta por fotograma (`MAX_FRAME_DELTA`)**: $0.25\text{ s}$ (evita ejecutar cientos de ticks de golpe tras minimizar la ventana o pausar en un *breakpoint*).
- **Tope de subpasos por pulso (`MAX_STEPS_PER_FRAME`)**: $5$ ticks por pulso; si la simulación aún no alcanza al reloj real, se descarta el remanente del acumulador priorizando la estabilidad interactiva frente al bloqueo total.
- **Factor de interpolación visual (`alpha`)**: $\alpha = \frac{\text{accumulator}}{\text{FIXED\_DT}} \in [0, 1)$, disponible para interpolar linealmente la posición visual de entidades entre `previousSnapshot` y `currentSnapshot`:
  $$\mathbf{p}_{\text{render}}(e) = (1 - \alpha)\,\mathbf{p}_{t-1}(e) + \alpha\,\mathbf{p}_{t}(e)$$

```java
public final class FixedStepGameLoop extends AnimationTimer {
    public static final double FIXED_DT = 1.0 / 60.0;
    public static final double MAX_FRAME_DELTA = 0.25;
    public static final int MAX_STEPS_PER_FRAME = 5;

    private final GameSession session;
    private final FrameConsumer frameConsumer;

    private long lastTimeNanos = -1L;
    private double accumulatorSeconds = 0.0;
    private WorldSnapshot previousSnapshot;
    private WorldSnapshot currentSnapshot;

    @Override
    public void handle(long nowNanos) {
        if (lastTimeNanos < 0L) {
            lastTimeNanos = nowNanos;
            currentSnapshot = session.snapshot();
            previousSnapshot = currentSnapshot;
            frameConsumer.onRenderFrame(previousSnapshot, currentSnapshot, 0.0, 0.0, session.drainEvents());
            return;
        }

        double rawDelta = (nowNanos - lastTimeNanos) * 1e-9;
        lastTimeNanos = nowNanos;
        double clampedDelta = Math.min(Math.max(rawDelta, 0.0), MAX_FRAME_DELTA);
        accumulatorSeconds += clampedDelta;

        List<GameEvent> frameEvents = new ArrayList<>();
        int steps = 0;
        while (accumulatorSeconds >= FIXED_DT && steps < MAX_STEPS_PER_FRAME) {
            previousSnapshot = currentSnapshot;
            session.tick(FIXED_DT);
            currentSnapshot = session.snapshot();
            frameEvents.addAll(session.drainEvents());
            accumulatorSeconds -= FIXED_DT;
            steps++;
        }

        if (steps == MAX_STEPS_PER_FRAME && accumulatorSeconds >= FIXED_DT) {
            // Protección anti "spiral of death": descartar deuda acumulada irrecuperable
            accumulatorSeconds = 0.0;
        }

        double alpha = accumulatorSeconds / FIXED_DT;
        frameConsumer.onRenderFrame(previousSnapshot, currentSnapshot, alpha, clampedDelta, frameEvents);
    }
}
```

#### Análisis de Trade-offs: Mismo Hilo (`JavaFX Application Thread`) vs Hilo de Simulación Dedicado

Gracias a que `GameCommand` y `WorldSnapshot` son `record`s inmutables de Java, el contrato `GameSession` admite **ambos modelos de concurrencia sin cambiar una sola línea de los módulos de dominio**:

| Criterio | Opción A (Elegida en Fase 1–3): Paso fijo en el `JavaFX Application Thread` | Opción B (Escalable en Fase 4+): Hilo dedicado + `AtomicReference<WorldSnapshot>` |
| :--- | :--- | :--- |
| **Mecanismo de intercambio** | Llamada síncrona secuencial: `submit()` $\rightarrow$ `tick(FIXED_DT)` $\rightarrow$ `snapshot()` $\rightarrow$ `render()`. | Cola `ConcurrentLinkedQueue<GameCommand>` hacia un `ScheduledExecutorService` (o hilo dedicado con `LockSupport.parkNanos`) que publica cada tick en `AtomicReference<WorldSnapshot>` y un buffer de eventos `ConcurrentLinkedQueue<GameEvent>`. |
| **Presupuesto de CPU por fotograma (60 Hz = 16.6 ms)** | Lógica + Render comparten los 16.6 ms en un núcleo (~1–2 ms lógica + ~3–5 ms Canvas en mapas medianos). | La lógica dispone de 16.6 ms completos en su propio núcleo de CPU mientras Prism/JavaFX renderiza en paralelo el `WorldSnapshot` anterior. |
| **Complejidad y riesgos de concurrencia** | **Nula**: cero condiciones de carrera, cero contención de memoria, depuración paso a paso trivial. | Moderada: requiere garantizar inmutabilidad profunda estricta en todas las colecciones de `WorldSnapshot` (`List.copyOf`) y coordinar parada limpia del ejecutor en `Application.stop()`. |
| **Sensibilidad a tirones de UI** | Si un redimensionado de ventana bloquea el hilo FX 80 ms, la simulación recupera hasta `MAX_STEPS_PER_FRAME` ticks en el siguiente pulso. | La simulación del mundo sigue corriendo a 60 Hz exactos aunque el hilo de renderizado sufra una caída puntual de fotogramas. |
| **Recomendación arquitectónica** | **Óptima para Fases 1 a 3**: con mapas de hasta ~128×128 celdas y decenas de entidades activas, un tick ECS + A* acotado tarda < 1.5 ms. | **Ruta de migración directa** si en fases avanzadas se simula IA de facciones fuera de pantalla o generación procedural pesada, envolviendo `GameSession` en un `AsyncGameSessionAdapter` sin tocar la lógica ni el renderizador. |

---

### 2.2 Traducción de Entrada a Comandos Puros (`JavaFxInputController` + `InputTranslator`)

La traducción de entrada se divide deliberadamente en dos clases para mantener la lógica de decisión 100 % testeable en seco:

1. **`JavaFxInputController`** (acoplada a `javafx.scene.input.*`):
   - Registra oyentes sobre el `Canvas` del mundo (`setOnMouseMoved`, `setOnMousePressed`, `setOnMouseDragged`, `setOnScroll`) y sobre la `Scene` (`setOnKeyPressed`, `setOnKeyReleased`).
   - Gestiona controles estrictamente visuales que **no alteran el estado lógico de la partida**:
     - Arrastrar con botón secundario o central del ratón $\rightarrow$ desplaza `Camera2D` (`panByScreenDelta`) y desactiva temporalmente el seguimiento automático del jugador.
     - Rueda del ratón (`ScrollEvent`) $\rightarrow$ aplica zoom centrado en el cursor (`camera.zoomAtScreenPoint(factor, sx, sy)`) dentro del rango $[0.5\times, 2.5\times]$.
     - Tecla `Space` o `C` $\rightarrow$ recentra y reactiva el seguimiento suave de cámara sobre el superviviente.
   - En cada pulso o clic primario, delega las coordenadas crudas `(sx, sy)` o el conjunto de teclas direccionales activas a `InputTranslator` y entrega cada `GameCommand` resultante a `session.submit(command)`.

2. **`InputTranslator`** (100 % libre de `javafx.*`):
   - Recibe tipos primitivos/propios (`sx`, `sy`, banderas de dirección WASD, índice de tecla numérica `1..9`) junto con `Camera2D` y la última `WorldSnapshot`.
   - **Resolución contextual de clic primario (inspirada en *Diablo* / *Fallout*)**:
     1. Si `playerHud.activeDialogue() != null`, el mundo subyacente queda bloqueado frente a órdenes de movimiento o ataque (los clics los gestiona el panel modal de diálogo).
     2. Se consulta `IsometricProjection.pickEntity(sx, sy, snapshot.entities(), camera)` evaluando las cajas envolventes en pantalla **de mayor a menor profundidad topológica** (primero el actor más cercano a cámara):
        - Si la entidad seleccionada está viva y es `EntityKind.ENEMY` $\rightarrow$ emite `new AttackTargetCommand(entity.id())`.
        - Si es `EntityKind.NPC` o `EntityKind.LOOT` $\rightarrow$ emite `new InteractWithEntityCommand(entity.id())`.
     3. Si no se impacta ninguna entidad interactuable, se invoca `IsometricProjection.pickWorldPoint(sx, sy, snapshot.tiles(), camera)` (con soporte de elevación) y se emite `new MovePlayerToCommand(worldPoint.worldX(), worldPoint.worldY())`.
   - **Conversión de movimiento direccional continuo (WASD / Cursores)**:
     En una proyección isométrica donde el eje $+X$ del mundo apunta hacia abajo-derecha (SE en pantalla) y el eje $+Y$ apunta hacia abajo-izquierda (SW en pantalla), pulsar `W` ("arriba" visual en el monitor) debe mover al personaje hacia el Norte visual `(-X, -Y)`, no a lo largo de un solo eje lógico. La matriz ortogonal de transformación de teclado en pantalla $(k_x, k_y) \in [-1, 1]^2$ (con $k_x = +1$ derecha/`D`, $k_y = +1$ abajo/`S`) al plano del mundo $(d_x, d_y)$ es:
     $$\begin{bmatrix} d_x \\ d_y \end{bmatrix} = \text{normalizar}\!\left(\begin{bmatrix} k_x + k_y \\ -k_x + k_y \end{bmatrix}\right)$$
     De este modo:
     - `W` $(k_x=0, k_y=-1) \Rightarrow (-0.7071, -0.7071)$ (Norte en pantalla).
     - `S` $(k_x=0, k_y=+1) \Rightarrow (+0.7071, +0.7071)$ (Sur en pantalla).
     - `D` $(k_x=+1, k_y=0) \Rightarrow (+0.7071, -0.7071)$ (Este en pantalla).
     - `A` $(k_x=-1, k_y=0) \Rightarrow (-0.7071, +0.7071)$ (Oeste en pantalla).
     - Diagonales (`W+D`, `W+A`, `S+D`, `S+A`) se alinean exactamente con los ejes cardinales de la rejilla lógica $(\pm 1, 0)$ y $(0, \pm 1)$, emitiendo `MovePlayerDirectionCommand(dx, dy)`.
   - **Atajos numéricos contextuales (`1`–`9`)**:
     - Con diálogo activo: selecciona la $i$-ésima opción disponible $\rightarrow$ `ChooseDialogueOptionCommand(option.optionId())`.
     - En exploración/combate: activa el slot correspondiente del cinturón rápido $\rightarrow$ `UseInventorySlotCommand(slotIndex)`.

---

### 2.3 Gestión de Recursos Visuales y Sonoros (`VisualAssetManager` / `VisualAssetCatalog`)

Uno de los puntos más propensos a romper la separación de capas en videojuegos JavaFX es mezclar la definición lógica de una entidad o ítem (p. ej. alcance de un arma, bloqueabilidad de un terreno, peso de un consumible) con su representación gráfica (`javafx.scene.image.Image`).

En **WhatRemain**, la gestión de recursos se parte por un **identificador semántico inmutable (`String` / `AssetId`)**:

- **En la capa lógica (`whatremain-world`, `whatremain-inventory`, `whatremain-runtime`)**: solo existen claves simbólicas como `terrainId = "ash_wasteland"`, `archetypeId = "wasteland_ghoul"`, `itemId = "purified_salve"`.
- **En `whatremain-javafx` (`com.whatremain.javafx.asset`)**: `VisualAssetManager` (implementado por `VisualAssetCatalog`) resuelve dichas claves simbólicas hacia regiones UV de texturas JavaFX (`SpriteFrame`) y efectos de audio.

#### Contrato de `SpriteFrame` y `VisualAssetManager`

```java
public record SpriteFrame(
        Image atlasImage,
        double srcX,
        double srcY,
        double srcW,
        double srcH,
        double pivotX, // Anclaje horizontal en píxeles respecto a srcX (centro de los pies)
        double pivotY  // Anclaje vertical en píxeles respecto a srcY (base de apoyo en el suelo)
) {}

public interface VisualAssetManager {
    SpriteFrame resolveTerrainTile(String terrainId, int elevation, boolean blocksSight);
    SpriteFrame resolveEntitySprite(
            String archetypeId,
            EntityKind kind,
            FacingDirection facing,
            ActionState actionState,
            long animationTick);
    Image resolveItemIcon(String itemId);
    void reloadAssets();
    void onGameEvent(GameEvent event);
}
```

> **Guía práctica completa de assets**: Consulta [`04-guia-de-assets-y-modificacion.md`](./04-guia-de-assets-y-modificacion.md) para el catálogo exhaustivo de IDs del juego, dimensiones exactas de PNGs y *sprite sheets*, recarga en caliente con `F5` y recetas paso a paso para modificar o añadir terrenos, entidades, ítems y diálogos.

#### Estrategia de Atlas, Fallback Procedural y Audio Reactivo
1. **Atlas de Sprites Direccionales (8 direcciones × Estados de acción)**:
   Cada hoja de *sprites* de un actor organiza sus filas por `FacingDirection` en sentido horario (`N, NE, E, SE, S, SW, W, NW`) y sus columnas por `ActionState` (`IDLE`, `MOVING`, `ATTACKING`, `INTERACTING`, `DEAD`) + fotograma temporal `frameIdx = (int) ((animationTick / ticksPerFrame) % frameCount)`. Almacenar todos los fotogramas de un arquetipo en una sola instancia `Image` minimiza cambios de textura activa (*texture swaps*) en el pipeline Prism de JavaFX al dibujar con `gc.drawImage(atlas, sx, sy, sw, sh, dx, dy, dw, dh)`.
2. **Anclaje por Pivote en los Pies (`pivotX`, `pivotY`)**:
   En perspectiva isométrica, un personaje o una columna de ruina de 96 px de alto apoya su base física sobre un punto $(w_x, w_y, w_z)$ cercano al borde inferior del *sprite*. Al proyectar $(w_x, w_y, w_z) \rightarrow (s_x, s_y)$, el *sprite* se dibuja en $(s_x - \text{pivotX}\cdot\text{zoom},\; s_y - \text{pivotY}\cdot\text{zoom})$, garantizando que actores de cualquier estatura pisen exactamente sobre su coordenada lógica.
3. **Generación Procedural Determinista de Respaldo (`VisualAssetCatalog`)**:
   En la Fase 1 (y como red de seguridad permanente ante `terrainId` o `archetypeId` nuevos añadidos por diseñadores antes de contar con arte final), `VisualAssetCatalog` sintetiza en memoria y cachea texturas nítidas mediante `WritableImage` + `PixelWriter` / `Canvas` *offscreen*:
   - **Baldosas isométricas biseladas (`64×(32 + 16·elev + wallH)`)**: cara superior en diamante con textura de ceniza, losa agrietada, cieno corrupto o roca, más faldones laterales izquierdo (sombra media) y derecho (sombra profunda) que refuerzan la lectura volumétrica de las cotas de elevación y los muros altos (`blocksSight`).
   - **Siluetas legibles por `EntityKind` y `FacingDirection`**: superviviente con gabardina y farol cálido, necrófago/saqueador del páramo con acentos carmesí e indicador direccional, cronista NPC encapuchado, alijo de suministros con herrajes ámbar y obeliscos/escombros.
   - **Fallback universal por hash**: cualquier identificador desconocido recibe una paleta oscura coherente derivada de `id.hashCode()` en lugar de lanzar excepciones o detener el renderizado.
4. **Disparo de Audio y Feedback desde `GameEvent`**:
   En cada fotograma, la lista devuelta por `session.drainEvents()` se entrega a `VisualAssetManager.onGameEvent(event)` y al subsistema de VFX del renderizador. Eventos de golpe, muerte, recogida de botín o corrupción disparan `AudioClip` pre-cacheados de baja latencia (con atenuación opcional por distancia a la cámara) y generan instancias efímeras de `FloatingCombatText` sin que `whatremain-combat` sepa qué es un altavoz o una fuente tipográfica.

---

## 3. Estrategia de Renderizado Isométrico 2D en JavaFX (Entregable 4)

### 3.1 Análisis de Trade-offs: `Canvas` Inmediato vs `SceneGraph` Retenido vs Arquitectura Híbrida

JavaFX ofrece dos paradigmas gráficos fundamentalmente distintos sobre su motor acelerado por GPU (**Prism**, con *backends* Direct3D en Windows, Metal/OpenGL en macOS/Linux):

| Dimensión Técnica | Modo Retenido Puro (`Group` / `Pane` con miles de `ImageView`) | Modo Inmediato Puro (Todo el juego, incluido HUD/diálogos, en un `Canvas`) | **Arquitectura Híbrida Elegida**: `StackPane(Canvas worldCanvas, HudAndDialogueOverlay)` |
| :--- | :--- | :--- | :--- |
| **Coste de miles de tiles y *props*** | **Alto sobrecoste de memoria y CPU**: un mapa de $100\times 100$ = $10\,000$ instancias `ImageView` con escuchas CSS, cálculo de *bounds*, matrices afines individuales y recorrido del grafo en cada pulso. | **Muy ligero**: cero nodos por celda; un bucle compacto emite comandos `drawImage` sobre el buffer de comandos de Prism. | **Muy ligero para el mundo**: el mapa y todas las entidades viven exclusivamente como llamadas de dibujo en `worldCanvas`. |
| **Reordenamiento de profundidad dinámico (60 FPS)** | **Costoso**: mutar el orden de hijos `ObservableList<Node>` o recalcular `viewOrder` dispara invalidaciones estructurales y *dirty regions* en el SceneGraph cada fotograma. | **Óptimo**: ordenar un `List<RenderableItem>` ligero en memoria ($O(N\log N)$ sobre unos pocos cientos de elementos visibles tras *culling*) toma $< 0.15\text{ ms}$. | **Óptimo**: `RenderQueueSorter` ordena referencias planas en memoria antes de volcar las capas 2 y 3 en `worldCanvas`. |
| **Efectos de *chunk caching*, niebla de guerra y recorte de muros** | Complejo y propenso a fugas de memoria con `Blend` / `Clip` por nodo. | Directo mediante `WritableImage` *offscreen*, `gc.setGlobalAlpha(...)` y máscaras compuestas. | Directo y determinista sobre `GraphicsContext`. |
| **Interfaz de usuario rica (HUD, inventario, diálogos ramificados)** | Excelente: diseño declarativo, ajuste automático de texto multilínea, *scroll*, accesibilidad, CSS y estados `:hover`/`:disabled`. | **Tedioso y frágil**: obliga a reinventar desde cero un motor de *layout*, ajuste de párrafos, *hit-testing* de botones y barras de desplazamiento. | **Excelente**: `HudAndDialogueOverlay` aprovecha los controles nativos de JavaFX (`ProgressBar`, `VBox`, `Button`, `Label`) estilizados con estética gótico-industrial. |
| **Enrutamiento de eventos de ratón** | Requiere gestionar propagación entre miles de nodos superpuestos. | Requiere *hit-testing* manual de rectángulos UI antes del *picking* del mundo. | **Limpio con `pickOnBounds(false)`**: los paneles opacos del HUD/diálogo consumen el clic automáticamente; las zonas vacías del `Overlay` dejan pasar el evento directamente a `worldCanvas`. |

> **Decisión arquitectónica**: Se adopta la **Arquitectura Híbrida `StackPane(Canvas worldCanvas, HudAndDialogueOverlay uiOverlay)`**. `worldCanvas` se redimensiona reactivamente al tamaño del contenedor raíz para renderizar el mundo isométrico (Capas 0 a 4), mientras `HudAndDialogueOverlay` (`pickOnBounds(false)`) renderiza el HUD de supervivencia, el cinturón de inventario y los diálogos ramificados (Capa 5) con nitidez tipográfica subpíxel.

---

### 3.2 Matemática Exacta de Proyección Isométrica 2:1, Cámara y *Picking* Inverso

En los juegos clásicos 2D "isométricos" de arte pixel/pintado (*Fallout*, *Diablo II*, *Age of Empires*), la proyección estándar de la industria es la **proyección dimétrica de relación $2:1$** (donde la diagonal horizontal del diamante mide exactamente el doble que la vertical, produciendo pendientes de arista limpias de $2\text{ px}$ horizontales por cada $1\text{ px}$ vertical, equivalente a un ángulo $\arctan(0.5) \approx 26.565^\circ$).

#### Parámetros geométricos canónicos (`IsometricProjection`)
- `TILE_WIDTH` ($W = 64\text{ px}$), semiancho $W_h = \frac{W}{2} = 32\text{ px}$.
- `TILE_HEIGHT` ($H = 32\text{ px}$), semialto $H_h = \frac{H}{2} = 16\text{ px}$.
- `ELEVATION_STEP` ($E = 16\text{ px}$ verticales por cada unidad entera o continua de cota $w_z$).

#### Convención del sistema de coordenadas del mundo
- Una celda discreta `(col, row)` ocupa el cuadrado lógico $[col,\, col + 1) \times [row,\, row + 1)$, por lo que su **centro geométrico** se encuentra en $(w_x, w_y) = (col + 0.5,\; row + 0.5)$ y sus 4 vértices son:
  - Vértice Norte (superior en pantalla): $(col,\; row)$
  - Vértice Este (derecho en pantalla): $(col + 1,\; row)$
  - Vértice Sur (inferior en pantalla): $(col + 1,\; row + 1)$
  - Vértice Oeste (izquierdo en pantalla): $(col,\; row + 1)$
- Incrementar $w_x$ desplaza en pantalla hacia **Abajo-Derecha (SE)**: $(+W_h, +H_h) = (+32, +16)$.
- Incrementar $w_y$ desplaza en pantalla hacia **Abajo-Izquierda (SW)**: $(-W_h, +H_h) = (-32, +16)$.
- Incrementar $w_z$ desplaza en pantalla **verticalmente hacia Arriba**: $(0, -E) = (0, -16)$.

#### 1) Proyección Directa: Mundo $(w_x, w_y, w_z) \longrightarrow$ Espacio Isométrico $(i_x, i_y) \longrightarrow$ Pantalla $(s_x, s_y)$

Primero proyectamos las coordenadas del mundo a píxeles isométricos absolutos $(i_x, i_y)$ independientes de la cámara:

$$\begin{aligned}
i_x &= (w_x - w_y) \cdot W_h = 32\,(w_x - w_y) \\
i_y &= (w_x + w_y) \cdot H_h - w_z \cdot E = 16\,(w_x + w_y) - 16\,w_z
\end{aligned}$$

A continuación aplicamos la cámara `Camera2D(camX, camY, zoom, viewportW, viewportH)`, donde `(camX, camY)` representa el punto del plano isométrico enfocado en el centro exacto del *viewport*:

$$\begin{aligned}
s_x &= (i_x - \text{camX}) \cdot \text{zoom} + \frac{\text{viewportW}}{2} \\
s_y &= (i_y - \text{camY}) \cdot \text{zoom} + \frac{\text{viewportH}}{2}
\end{aligned}$$

#### 2) Transformación Inversa Analítica: Pantalla $(s_x, s_y)$ a cota conocida $w_z \longrightarrow$ Mundo $(w_x, w_y)$

Dado un clic o posición de cursor $(s_x, s_y)$ en el `Canvas`, deshacemos primero la transformación afín de la cámara:

$$\begin{aligned}
i_x &= \frac{s_x - \text{viewportW} / 2}{\text{zoom}} + \text{camX} \\
i_y &= \frac{s_y - \text{viewportH} / 2}{\text{zoom}} + \text{camY}
\end{aligned}$$

Para despejar $(w_x, w_y)$ sobre un plano horizontal de elevación $w_z$, definimos la ordenada compensada por altura $i_y^* = i_y + w_z \cdot E$:

$$\frac{i_x}{W_h} = w_x - w_y, \qquad \frac{i_y^*}{H_h} = w_x + w_y$$

Sumando y restando ambas ecuaciones lineales obtenemos la inversión exacta y libre de singularidades:

$$\begin{aligned}
w_x &= \frac{1}{2}\left(\frac{i_x}{W_h} + \frac{i_y + w_z \cdot E}{H_h}\right) = \frac{1}{2}\left(\frac{i_x}{32} + \frac{i_y + 16\,w_z}{16}\right) \\
w_y &= \frac{1}{2}\left(\frac{i_y + w_z \cdot E}{H_h} - \frac{i_x}{W_h}\right) = \frac{1}{2}\left(\frac{i_y + 16\,w_z}{16} - \frac{i_x}{32}\right)
\end{aligned}$$

#### 3) *Picking* Consciente de Elevación (*Elevation-Aware Tile & Entity Picking*)

Cuando el mapa posee plataformas elevadas ($w_z > 0$), un mismo píxel de pantalla $(s_x, s_y)$ atraviesa múltiples planos horizontales: la cara superior de una meseta elevada en $(col_A, row_A, z=2)$ puede proyectarse visualmente encima de una celda baja situada detrás en $(col_B, row_B, z=0)$. Si simplemente evaluáramos $w_z = 0$, el clic atravesaría la plataforma elevada seleccionando erróneamente el suelo oculto detrás.

`IsometricProjection.pickTile(...)` resuelve este problema con precisión geométrica sin necesidad de *color-picking buffers* en GPU:

1. Se determina la elevación máxima presente en la región (`maxElevation`).
2. Se itera de forma descendente $z = \text{maxElevation}, \text{maxElevation}-1, \dots, 0$ (y análogamente ordenando candidatos por profundidad frontal $(col + row)$ descendente cuando una celda elevada cercana compite con otra más lejana):
   - Para cada cota $z$, se calcula $(w_x^{(z)}, w_y^{(z)}) = \text{screenToWorld}(s_x, s_y, z, \text{camera})$.
   - Se obtiene la celda candidata $c = \lfloor w_x^{(z)} \rfloor$, $r = \lfloor w_y^{(z)} \rfloor$.
   - Si la celda $(c, r)$ existe en el mapa y su elevación real `tile.elevation() == z`, el punto $(w_x^{(z)}, w_y^{(z)})$ cae **exactamente dentro del rombo superior** de dicha baldosa (pues $[c, c+1) \times [r, r+1)$ en el espacio mundo es la preimagen exacta del diamante en pantalla).
   - Para deshacer empates cuando la cara superior de una celda elevada frontal solapa una celda trasera, entre todas las coincidencias válidas se elige aquella con mayor clave de oclusión frontal (`col + row`, y ante igualdad mayor `elevation`).

Para **entidades dinámicas (`pickEntity`)**, cada `EntityView` proyecta su punto de apoyo $(w_x, w_y, w_z) \rightarrow (s_x^e, s_y^e)$ y define su caja de impacto en pantalla escalada por `zoom` (p. ej. ancho $36\cdot\text{zoom}$, alto $52\cdot\text{zoom}$ hacia arriba desde los pies). Se recorren las entidades en **orden inverso al del Algoritmo del Pintor** (del frente hacia el fondo) y se devuelve la primera cuya caja contenga el cursor.

#### 4) *Viewport Frustum Culling* Analítico

Dibujar las celdas fuera de pantalla desperdicia ancho de banda. `IsometricProjection.computeVisibleTileBounds(camera, mapWidth, mapHeight, maxElevation, marginTiles)` proyecta las 4 esquinas del *viewport* $(0,0)$, $(W_v, 0)$, $(0, H_v)$ y $(W_v, H_v)$ tanto en $w_z = 0$ como en $w_z = \text{maxElevation}$, toma el mínimo y máximo de $\lfloor w_x \rfloor$ y $\lfloor w_y \rfloor$, añade un margen de seguridad (`marginTiles = 2` para muros altos cuyos *sprites* sobresalen por encima de su base) y recorta al dominio $[0, \text{mapWidth}-1] \times [0, \text{mapHeight}-1]$. Así el coste por fotograma depende únicamente del área visible en pantalla, no del tamaño total del mundo.

---

### 3.3 Ordenamiento de Profundidad (*Painter's Algorithm*) y Oclusión Isométrica

En 2D sin *Z-buffer* por píxel en hardware, la ilusión tridimensional exige pintar los elementos desde el más lejano al observador (Norte / arriba en pantalla) hasta el más cercano (Sur / abajo en pantalla).

#### Clave Topológica en `RenderQueueSorter`

Observando la ecuación de proyección vertical $i_y = H_h\,(w_x + w_y) - E\,w_z$, el término planar $(w_x + w_y)$ mide exactamente la distancia proyectada hacia la cámara sobre el plano horizontal:
- Para celdas discretas, esto corresponde a la suma topológica diagonal **`col + row`**.
- Para entidades móviles con coordenadas continuas (`double worldX, double worldY`), usar únicamente `floor(worldX) + floor(worldY)` provocaría saltos bruscos de solapamiento al cruzar la frontera de una baldosa o cuando dos personajes comparten la misma celda. Usar la **profundidad continua `frontDepth = maxWorldX + maxWorldY`** permite que un superviviente y un enemigo se adelanten y oculten mutuamente con suavidad sub-celda en cualquier dirección.

`RenderQueueSorter` ordena una lista de `RenderableItem` aplicando el siguiente comparador lexicográfico total y transitivo (garantizando cumplimiento estricto del contrato `Comparator` de TimSort en Java):

1. **`frontDepth = maxWorldX + maxWorldY` ascendente** (con cuantización o comparación directa exacta): los objetos con menor `wx + wy` están detrás y se pintan primero.
2. **`worldZ` ascendente**: en la misma línea diagonal `wx + wy`, la base o cota inferior se dibuja antes que el elemento situado encima.
3. **`RenderSubLayer` ascendente** (`TERRAIN_BLOCK(0)` $\rightarrow$ `GROUND_PROP(1)` $\rightarrow$ `SHADOW(2)` $\rightarrow$ `CORPSE(3)` $\rightarrow$ `LOOT_OR_PROP(4)` $\rightarrow$ `ACTOR(5)` $\rightarrow$ `WALL_OCCLUDER(6)` $\rightarrow$ `WORLD_VFX(7)`): garantiza, por ejemplo, que un cadáver o alijo en el suelo nunca se dibuje por encima de las botas de un actor vivo situado en el mismo punto.
4. **Coordenada transversal `(minWorldX - minWorldY)` ascendente** (izquierda a derecha en pantalla) seguida de **`stableId` (`long`) ascendente**: elimina al 100 % el parpadeo entre fotogramas (*Z-fighting / sprite flickering*) cuando dos entidades coinciden exactamente en profundidad.

#### Manejo de Objetos de Huella Múltiple (*Multi-Tile Footprints*)

Un muro de ruina o altar de dimensiones $2\times 1$ o $2\times 2$ celdas rompe el orden ingenuo por centroide si un actor camina junto a su cara lateral: en determinados ángulos existe la clásica paradoja cíclica de cajas isométricas si los volúmenes se solapan en X/Y de forma oblicua. Aplicamos dos reglas complementarias:

1. **Partición modular en columnas $1\times 1$ (estrategia preferida para muros, vallas y ruinas largas)**: los muros y pilares del mapa se descomponen en segmentos de $1\times 1$ celda (`TileView` con `blocksSight = true` o `PROP` unitarios). Para rejillas convexas de $1\times 1$ sin interpenetración física, el orden por `maxWorldX + maxWorldY` es **matemáticamente exacto y libre de ciclos** para cualquier posición del jugador o enemigos.
2. **Cajas AABB `RenderableItem` de huella $(w_{x,\min}, w_{y,\min}) \dots (w_{x,\max}, w_{y,\max})$**: para piezas indivisibles (p. ej. un sarcófago o máquina oxidada $2\times 1$ bloqueada a la navegación), `RenderableItem` registra su esquina frontal sur `(maxWorldX, maxWorldY)` como clave `frontDepth = maxWorldX + maxWorldY`, asegurando que cualquier personaje delante de su cara frontal la oculte correctamente y cualquier personaje detrás de su huella no la atraviese visualmente.

#### Translucidez Táctica de Muros y Techos (*Fallout / Diablo Wall Cutaway Stencil*)

En un juego de exploración y combate táctico, los muros altos (`blocksSight == true` o `elevation > playerZ`) situados al Sur-Este del jugador lo taparían por completo impidiendo ver amenazas o botín cercano.

`WallCutawayEvaluator` calcula por cada obstáculo alto su factor de opacidad $\alpha_{\text{wall}} \in [0.28, 1.0]$ antes de dibujarlo en la Capa 3:

1. **Condición de precedencia topológica**: el obstáculo debe estar **estrictamente delante** del jugador respecto a la cámara:
   $$\text{item.frontDepth()} > \text{playerDepth} + 0.05$$
2. **Condición de proximidad espacial en el mundo**: distancia Chebyshev/Euclídea acotada (p. ej. $\le 4.5$ celdas detrás del muro) para no volver transparentes edificios lejanos irrelevantes.
3. **Condición de oclusión en pantalla (máscara elíptica tipo *stencil* suave)**: la distancia en espacio isométrico proyectado entre el cuerpo del obstáculo y el torso del jugador cae dentro de un radio elíptico $(R_x = 72\text{ px},\; R_y = 56\text{ px})$ alrededor del superviviente:
   $$d_{\text{norm}} = \sqrt{\left(\frac{\Delta i_x}{R_x}\right)^2 + \left(\frac{\Delta i_y}{R_y}\right)^2} < 1.0$$
   Cuando $d_{\text{norm}} < 1.0$, la opacidad se atenúa suavemente hasta $\alpha_{\text{min}} = 0.28$:
   $$\alpha_{\text{wall}} = \alpha_{\text{min}} + (1 - \alpha_{\text{min}})\cdot \text{smoothstep}(0.35,\, 1.0,\, d_{\text{norm}})$$
   Esto reproduce fielmente el clásico recorte circular translúcido alrededor del personaje de *Fallout 1/2* y *Diablo II* usando operaciones estándar de `GraphicsContext.setGlobalAlpha(alpha)` sin requerir *shaders* propietarios fuera de JavaFX estándar.

---

### 3.4 Pipeline de Renderizado en 6 Capas (Capas 0 a 5)

Cada pulso de renderizado ejecuta una secuencia determinista de capas desde el vacío de fondo hasta la interfaz de usuario:

```mermaid
flowchart TD
    L0["Capa 0: Vacío de Fondo (Background Void)\nGradiente abisal ceniza/obsidiana + limpieza de Canvas"]
    L1["Capa 1: Terreno Estático Cacheado + Frustum Culling\nTerrainChunkCache (chunks 16x16 en WritableImage) + faldones de elevación"]
    L2["Capa 2: Decals de Suelo y Guías Tácticas\nRombo de celda bajo cursor, anillos de selección/amenaza, telégrafos AoE"]
    L3["Capa 3: Objetos y Sprites Ordenados por Profundidad\nRenderQueueSorter + Sombras elípticas + Muros con WallCutawayEvaluator"]
    L4["Capa 4: UI Diegética en Espacio de Mundo y VFX\nBarras de vida sobre heridos, etiquetas en hover, FloatingCombatText (GameEvents)"]
    L5["Capa 5: Overlay Retenido en Espacio de Pantalla\nHudAndDialogueOverlay: HP/Stamina/Corrupción, Inventario 1-8, Diálogo Fallout"]

    L0 --> L1 --> L2 --> L3 --> L4 --> L5
```

#### Detalle Técnico de Cada Capa

- **Capa 0 — Vacío de Fondo (*Background Void*)**:
  Rellena `worldCanvas` con una atmósfera oscura post-apocalíptica (`#0d0f12` $\rightarrow$ `#171318`) que enmarca los bordes exteriores del mapa de ruinas sin artefactos residuales del fotograma anterior.

- **Capa 1 — Terreno Estático Cacheado por *Chunks* (`TerrainChunkCache`) + *Frustum Culling***:
  - El mapa lógico se divide conceptualmente en **chunks de $16\times 16$ celdas**. Cada *chunk* pre-renderiza una sola vez sus baldosas caminables y faldones de elevación (ordenados por `col + row` interno) en una imagen `WritableImage` *offscreen* mediante un `Canvas` auxiliar cuando el *chunk* entra en vista por primera vez o cuando cambia su huella de estado (`terrainId` / `elevation`).
  - En cada fotograma de juego normal, `IsometricCanvasRenderer` calcula el rectángulo de *chunks* visibles con `computeVisibleTileBounds(...)` y dibuja apenas entre 4 y 9 imágenes de *chunk* pre-compuestas en lugar de emitir miles de llamadas individuales por cada losa del suelo.
  - *Nota sobre muros altos con recorte dinámico*: las celdas cuyo `blocksSight() == true` dibujan su base de suelo en la Capa 1, pero delegan su columna de muro vertical a la Capa 3 para que puedan intercalarse correctamente delante/detrás de los actores y volverse translúcidas con `WallCutawayEvaluator`.

- **Capa 2 — Calcomanías de Suelo (*Ground Decals*), Selección y Telégrafos**:
  - Se dibujan ceñidas al rombo isométrico de la cota correspondiente antes de pintar cuerpos verticales para que los pies de los personajes pisen *encima* de los indicadores:
    - Cursor táctico sobre la celda apuntada por el ratón (verde esmeralda tenue si `walkable`, carmesí si está bloqueada).
    - Anillo dorado/ámbar bajo el superviviente, anillo carmesí bajo enemigos hostiles, halo cian/ocre bajo NPCs o contenedores de botín interactuables y telégrafos de áreas de efecto (AoE) o zonas de radiación/corrupción.

- **Capa 3 — Objetos Ordenados por Profundidad, Muros y *Sprites* Dinámicos**:
  - Construye la cola visible de `RenderableItem` combinando los muros verticales (`blocksSight`) dentro del *frustum* y las `EntityView` de `WorldSnapshot.entities()`.
  - Ordena con `RenderQueueSorter.sort(items)`.
  - Por cada actor vivo, proyecta primero una sombra elíptica semitransparente sobre su punto $(w_x, w_y, w_z)$ y seguidamente dibuja el `SpriteFrame` resuelto por `VisualAssetCatalog` según `(archetypeId, kind, facing, actionState, tickNumber)`.
  - Aplica `WallCutawayEvaluator` a los muros oclusores delante del jugador, restaurando `gc.setGlobalAlpha(1.0)` inmediatamente después.

- **Capa 4 — Espacio de Mundo Diegético (*World-Space Floating Text, Health Bars & VFX*)**:
  - Se dibuja encima de la geometría del mundo pero aún proyectada mediante `Camera2D`:
    - Barras compactas de vitalidad sobre enemigos o superviviente cuando `hp < maxHp` o están bajo el cursor.
    - Etiqueta contextual (*nameplate*) sobre la entidad actualmente apuntada (`displayName` + indicador `[Atacar]` / `[Hablar]` / `[Saquear]`).
    - Textos flotantes ascendentes (`FloatingCombatText`) y ondas de impacto alimentados por los `GameEvent` drenados en cada tick (daño infligido, curación, botín obtenido, aviso de corrupción).

- **Capa 5 — Superposición UI en Espacio de Pantalla (`HudAndDialogueOverlay`)**:
  - Contenedor JavaFX `BorderPane` superpuesto en el `StackPane` raíz con `setPickOnBounds(false)`:
    - **Panel Superior Izquierdo (Estado del Superviviente)**: barras estilizadas de **Salud** (`hp / maxHp`), **Vigor** (`stamina / maxStamina`) y **Corrupción Arcana / Radiación** (`corruption / maxCorruption`), más insignia de `Nivel` y `XP`.
    - **Panel Superior Derecho (Crónica del Páramo y Controles)**: registro compacto de los últimos eventos del mundo y recordatorio de controles tácticos.
    - **Panel Inferior Central (Cinturón Rápido de Inventario)**: ranuras numeradas (`1..8`) sincronizadas con `PlayerHudView.inventory()`, mostrando nombre, cantidad apilada y estado `usable`; pulsar con clic o tecla numérica envía `UseInventorySlotCommand(slotIndex)`.
    - **Panel Modal Inferior (Diálogo Ramificado estilo *Fallout*)**: se muestra automáticamente cuando `playerHud.activeDialogue() != null`, presentando el nombre del interlocutor (`speakerName`), el texto narrativo de la rama actual y botones interactivos numerados por cada `DialogueOptionView` (deshabilitando visualmente opciones cuyos requisitos de atributo/ítem marquen `available == false`), emitiendo `ChooseDialogueOptionCommand(option.optionId())` al elegir.
