# 04 — Guía Completa de Assets y Formas de Modificarlos

> **Proyecto**: *WhatRemain* — RPG isométrico 2D post-apocalíptico de fantasía oscura en Java 21 + JavaFX 21.  
> **Módulos implicados**: `whatremain-runtime` (definiciones lógicas) y `whatremain-javafx` + carpeta raíz [`assets/`](../assets/) (representación visual y recarga en caliente con `F5`).

---

## 1. Cómo Funcionan los Assets en *WhatRemain* (Separación Hexagonal)

Para garantizar que toda la lógica del juego pueda ejecutarse y probarse sin abrir ninguna ventana gráfica (*0 dependencias de `javafx.*` en los módulos de dominio*), cada elemento del mundo está dividido en **dos planos estrictamente desacoplados** unidos únicamente por un **identificador textual (`id`)**:

1. **Plano Lógico (Qué *hace* el elemento en las reglas del juego)**:
   - Vive en `whatremain-runtime` ([`CoreContentCatalog.java`](../whatremain-runtime/src/main/java/com/whatremain/runtime/content/CoreContentCatalog.java) y [`DemoScenarioFactory.java`](../whatremain-runtime/src/main/java/com/whatremain/runtime/content/DemoScenarioFactory.java)) apoyado en los modelos de `world`, `combat`, `inventory` y `dialogue`.
   - Define propiedades puras de simulación: si una baldosa es caminable o bloquea la línea de visión, cuánta corrupción por segundo aplica una ciénaga, cuánta vida cura un ungüento, cuánto daño hace un enemigo o qué opciones ofrece un diálogo.
   - **Nunca** contiene rutas `.png`, tamaños en píxeles ni objetos `javafx.scene.image.Image`. Solo declara claves como `"scorched_earth"`, `"wasteland_ghoul"` o `"stimpak_salve"`.

2. **Plano Visual (Cómo *se ve* el elemento en pantalla)**:
   - Vive exclusivamente en `whatremain-javafx` ([`AssetPathResolver.java`](../whatremain-javafx/src/main/java/com/whatremain/javafx/asset/AssetPathResolver.java), [`SpriteSheetLayout.java`](../whatremain-javafx/src/main/java/com/whatremain/javafx/asset/SpriteSheetLayout.java) y [`VisualAssetCatalog.java`](../whatremain-javafx/src/main/java/com/whatremain/javafx/asset/VisualAssetCatalog.java)) y en la carpeta editable [`c:\Opens\what-remain\assets\`](../assets/).
   - Cuando el renderizador necesita pintar un `terrainId`, `archetypeId` o `itemId`, lo busca siguiendo una **cascada de 3 niveles de prioridad**:

```mermaid
flowchart LR
    ID["ID Lógico del Snapshot\n(terrainId / archetypeId / itemId)"] --> Resolver["AssetPathResolver"]
    Resolver -->|"Prioridad 1 (Modding / Edición en vivo)"| Ext["Carpeta Externa en Disco\n./assets/{tiles,walls,entities,icons}/*.png"]
    Resolver -->|"Prioridad 2 (Empaquetado en JAR)"| CP["Classpath de Recursos\n/assets/{tiles,walls,entities,icons}/*.png"]
    Resolver -->|"Prioridad 3 (Si no hay PNG)"| Proc["Generador Procedural en Memoria\nVisualAssetCatalog (WritableImage)"]
    Ext --> Frame["SpriteFrame + Pivote Isométrico"]
    CP --> Frame
    Proc --> Frame
    F5["Tecla F5 en partida"] -.->|"reloadAssets() +\nchunkCache.clear()"| Resolver
```

### Ventajas prácticas de este diseño
- **Cero pantallas rotas o errores por archivos faltantes**: puedes reemplazar **un único sprite** (por ejemplo solo el protagonista o solo un tipo de baldosa) dejando el resto del juego funcionando con el generador procedural.
- **Edición en vivo con `F5` sin reiniciar ni recompilar**: mientras el juego está abierto con `mvn javafx:run`, guardas tu `.png` en `c:\Opens\what-remain\assets\...`, pulsas **`F5`** en la ventana del juego y el motor vacía la caché de imágenes, regenera los *chunks* del terreno y actualiza los iconos del HUD en el siguiente fotograma.

---

## 2. Catálogo Completo de IDs Actuales del Juego

Usa exactamente estos identificadores para nombrar tus archivos `.png` o al editar los registros del juego.

### 2.1 Terrenos y Muros (`terrainId`)
Definidos en [`CoreContentCatalog.registerTerrains()`](../whatremain-runtime/src/main/java/com/whatremain/runtime/content/CoreContentCatalog.java#L51-L68):

| `terrainId` | `AssetId` lógico | Caminable | Bloquea Visión (`blocksSight`) | Corrupción / s | Ruta PNG de suelo (Capa 1) | Ruta PNG de muro vertical (Capa 3) |
| :--- | :--- | :---: | :---: | :---: | :--- | :--- |
| `scorched_earth` | `terrain:scorched_earth` | Sí | No | `0` | `assets/tiles/scorched_earth.png` | — |
| `cracked_asphalt` | `terrain:cracked_asphalt` | Sí | No | `0` | `assets/tiles/cracked_asphalt.png` | — |
| `ancient_flagstone` | `terrain:ancient_flagstone` | Sí | No | `0` | `assets/tiles/ancient_flagstone.png`<br>*(o `ancient_flagstone_e1.png`, `_e2.png`)* | — |
| `stone_ramp` | `terrain:stone_ramp` | Sí | No | `0` | `assets/tiles/stone_ramp.png` | — |
| `blighted_mire` | `terrain:blighted_mire` | Sí | No | **`5`** | `assets/tiles/blighted_mire.png` | — |
| `ruined_wall` | `terrain:ruined_wall` | **No** | **Sí** | `0` | `assets/tiles/ruined_wall.png` *(base)* | `assets/walls/ruined_wall.png` |
| `collapsed_rubble` | `terrain:collapsed_rubble` | **No** | No | `0` | `assets/tiles/collapsed_rubble.png` | — |
| `irradiated_chasm` | `terrain:irradiated_chasm` | **No** | No | `0` | `assets/tiles/irradiated_chasm.png` | — |

> **Variantes por elevación**: cualquier terreno admite opcionalmente un archivo específico por altura `assets/tiles/<terrainId>_e<elevacion>.png` (por ejemplo `assets/tiles/ancient_flagstone_e2.png` para la terraza superior de cota 2). Si no existe la variante `_e<N>`, se usa `assets/tiles/<terrainId>.png`.

---

### 2.2 Personajes, Enemigos, NPCs, Contenedores de Botín y Props (`archetypeId`)
Instanciados en [`DemoScenarioFactory.buildDemo()`](../whatremain-runtime/src/main/java/com/whatremain/runtime/content/DemoScenarioFactory.java#L110-L211):

| `archetypeId` | Rol (`EntityKind`) | Nombre en el juego | Celda inicial `(col, row)` | Sprite Sheet animado (opción A) | PNG estático rápido (opción C) |
| :--- | :--- | :--- | :---: | :--- | :--- |
| `survivor_wanderer` | `PLAYER` | Errante del Yermo | `(2, 3)` | `assets/entities/survivor_wanderer_sheet.png` | `assets/entities/survivor_wanderer.png` |
| `npc_chronicler` | `NPC` | Cronista Vael | `(5, 3)` | `assets/entities/npc_chronicler_sheet.png` | `assets/entities/npc_chronicler.png` |
| `wasteland_ghoul` | `ENEMY` | Necrófago Cenizo | `(9, 6)` | `assets/entities/wasteland_ghoul_sheet.png` | `assets/entities/wasteland_ghoul.png` |
| `ash_raider` | `ENEMY` | Saqueador del Cráter | `(11, 10)` | `assets/entities/ash_raider_sheet.png` | `assets/entities/ash_raider.png` |
| `blight_stalker` | `ENEMY` | Acechador Arcano | `(13, 12)` | `assets/entities/blight_stalker_sheet.png` | `assets/entities/blight_stalker.png` |
| `loot_supply_crate` | `LOOT` | Caja de Suministros | `(3, 6)` | `assets/entities/loot_supply_crate_sheet.png` | `assets/entities/loot_supply_crate.png` |
| `loot_reliquary` | `LOOT` | Relicario del Bastión | `(13, 13)` | `assets/entities/loot_reliquary_sheet.png` | `assets/entities/loot_reliquary.png` |
| `prop_brazier` | `PROP` | Brasero Rúnico | `(5, 2)` | `assets/entities/prop_brazier_sheet.png` | `assets/entities/prop_brazier.png` |
| `prop_obelisk` | `PROP` | Obelisco Fracturado | `(13, 11)` | `assets/entities/prop_obelisk_sheet.png` | `assets/entities/prop_obelisk.png` |

---

### 2.3 Ítems y Equipamiento (`itemId`)
Definidos en [`CoreContentCatalog.registerItems()`](../whatremain-runtime/src/main/java/com/whatremain/runtime/content/CoreContentCatalog.java#L70-L121):

| `itemId` | Nombre en HUD | Categoría (`ItemCategory`) | Peso / Stack máx. | Efecto mecánico | Ruta PNG de icono |
| :--- | :--- | :--- | :---: | :--- | :--- |
| `stimpak_salve` | Ungüento Purificador | `CONSUMABLE` | `0.5` / `5` | `+35` Salud, `+10` Vigor, `-25` Corrupción | `assets/icons/stimpak_salve.png` |
| `ration_pack` | Ración de Ceniza | `CONSUMABLE` | `0.8` / `5` | `+15` Salud, `+45` Vigor | `assets/icons/ration_pack.png` |
| `relic_blade` | Hoja Rúnica Templada | `WEAPON` (`MAIN_HAND`) | `3.2` / `1` | `+12` Daño de ataque al equipar/usar | `assets/icons/relic_blade.png` |
| `warden_coat` | Gabardina de Guardián | `ARMOR` (`BODY_ARMOR`) | `5.5` / `1` | `+5` Armadura plana al equipar/usar | `assets/icons/warden_coat.png` |
| `ancient_relic_shard` | Fragmento de Reliquia Arcana | `QUEST` | `0.3` / `1` | Objeto de misión para el Cronista Vael | `assets/icons/ancient_relic_shard.png` |

---

## 3. Las 3 Formas de Modificar o Añadir Assets

Según tu objetivo, puedes trabajar únicamente con archivos de imagen externos, ajustar el generador procedural o ampliar también las reglas y entidades del mundo.

---

### Forma 1 — Reemplazar o Añadir Archivos PNG en `assets/` (Sin Recompilar + `F5`)

Es la vía recomendada para artistas 2D y *modding* visual rápido.

#### Flujo de trabajo paso a paso
1. Arranca el juego desde `c:\Opens\what-remain` con `mvn javafx:run`.
2. Abre tu editor de pixel art / ilustración digital (Aseprite, LibreSprite, Krita, GIMP, Photoshop) con **fondo transparente (RGBA)**.
3. Guarda el archivo `.png` en la subcarpeta correspondiente dentro de `c:\Opens\what-remain\assets\` (también puedes apuntar a cualquier otra carpeta externa pasando `-Dwhatremain.assets.dir=D:\MisSprites`).
4. Vuelve a la ventana del juego y pulsa **`F5`**: verás el mensaje flotante `↻ Assets recargados (F5)` y tus nuevas texturas se aplicarán en el acto.

#### Especificaciones geométricas y plantillas en píxeles

##### A) Baldosas de Terreno (`assets/tiles/<terrainId>.png`)
El motor utiliza proyección dimétrica **2:1** con constantes `TILE_WIDTH = 64 px`, `TILE_HEIGHT = 32 px` y `ELEVATION_STEP = 16 px`:

```text
          (32, 0)  <-- Vértice Norte
           /   \
          /     \      Cara superior en diamante: 64 x 32 px
  (0, 16)   +(32,16)   (Pendiente exacta: 2 px horizontal por 1 px vertical)
   |      \     /    |
   |       \   /     | <-- Faldón lateral (grosor / acantilado):
   |       (32,32)   |     - Cota 0: +4 px  -> Lienzo total 64 x 36 px
   \        |        /     - Cota 1: +20 px -> Lienzo total 64 x 52 px
    \_______|_______/      - Cota 2: +36 px -> Lienzo total 64 x 68 px
```
- **Pivote automático**: el motor ancla `(w / 2, 16)` (para ancho `64`, el punto `(32, 16)`) sobre el centro proyectado de la celda. Así la cara superior encaja al milímetro en la rejilla con independencia de la altura del faldón inferior.

##### B) Muros Verticales (`assets/walls/<terrainId>.png`)
Se dibujan en la Capa 3 ordenados por profundidad y se vuelven semitransparentes automáticamente (`alpha = 0.28`) cuando ocultan al jugador:
- **Tamaño recomendado**: **`64 × 76 px`** (`32 px` para el rombo del techo arriba + `44 px` de altura de pared hacia abajo; puedes hacer muros más altos o más bajos aumentando la altura del lienzo, p. ej. `64 × 96 px`).
- **Pivote automático**: `(w / 2, h - 16)` (centro del rombo inferior donde el muro apoya sobre su celda).

##### C) Entidades, Personajes y Props (`assets/entities/...`)
Para cada `archetypeId`, `AssetPathResolver` comprueba **en este orden de prioridad**:

1. **Formato A — Hoja de Sprites de 8 Direcciones (`assets/entities/<archetypeId>_sheet.png`)**:
   - Siempre tiene **8 filas** de arriba abajo siguiendo el orden horario de `FacingDirection`:
     | Fila | Dirección (`FacingDirection`) | Orientación en pantalla |
     | :---: | :---: | :--- |
     | `0` | `N` | Arriba (espaldas a cámara) |
     | `1` | `NE` | Arriba-Derecha |
     | `2` | `E` | Derecha |
     | `3` | `SE` | Abajo-Derecha |
     | `4` | `S` | Abajo (frente a cámara) |
     | `5` | `SW` | Abajo-Izquierda |
     | `6` | `W` | Izquierda |
     | `7` | `NW` | Arriba-Izquierda |
   - Admite automáticamente **3 diseños de columnas** (con tamaño de celda base recomendado de **`48 × 64 px`**, o cualquier múltiplo proporcional como `64 × 64 px` o `96 × 128 px`):
     - **8 columnas (Animado completo — ej. `384 × 512 px` para celdas `48 × 64`)**:
       - Col `0`, `1`: `IDLE` (reposo, fotogramas 0 y 1)
       - Col `2`, `3`: `MOVING` (caminar/correr, fotogramas 0 y 1)
       - Col `4`, `5`: `ATTACKING` (ataque, fotogramas 0 y 1)
       - Col `6`: `INTERACTING` (interacción)
       - Col `7`: `DEAD` (abatido en el suelo)
     - **5 columnas (Compacto por estado — ej. `240 × 512 px` para celdas `48 × 64`)**:
       - Col `0`: `IDLE` | Col `1`: `MOVING` | Col `2`: `ATTACKING` | Col `3`: `INTERACTING` | Col `4`: `DEAD`.
     - **1 columna (Estático direccional — ej. `48 × 512 px`)**:
       - 1 pose por cada una de las 8 direcciones.
   - **Pivote en los pies**: cada celda sitúa los pies del personaje centrados horizontalmente y a ~`6 px` del borde inferior (`pivotX = cellW / 2`, `pivotY = cellH - round(cellH * 6 / 64)` $\rightarrow$ `(24, 58)` en una celda `48 × 64`).

2. **Formato B — PNGs sueltos por pose/dirección** *(en minúsculas)*:
   - `assets/entities/<id>_<estado>_<direccion>_<fase>.png` (ej. `survivor_wanderer_moving_se_0.png`, `survivor_wanderer_moving_se_1.png`)
   - `assets/entities/<id>_<estado>_<direccion>.png` (ej. `wasteland_ghoul_attacking_nw.png`)
   - `assets/entities/<id>_<estado>.png` (ej. `ash_raider_dead.png`)
   *(Valores válidos de `<estado>`: `idle`, `moving`, `attacking`, `interacting`, `dead`. Valores de `<direccion>`: `n`, `ne`, `e`, `se`, `s`, `sw`, `w`, `nw`. Valores de `<fase>`: `0` o `1`.)*

3. **Formato C — PNG estático simple (`assets/entities/<archetypeId>.png`)**:
   - Ejemplos: `assets/entities/loot_supply_crate.png`, `assets/entities/prop_brazier.png` o un boceto rápido `assets/entities/survivor_wanderer.png` (`48 × 64 px`, pies apoyados en `(24, 58)`).

##### D) Iconos de Inventario (`assets/icons/<itemId>.png`)
- **Tamaño recomendado**: **`28 × 28 px`** o **`32 × 32 px`** cuadrado con transparencia. El cinturón rápido del HUD lo escala limpiamente a `18 × 18 px` junto al nombre y cantidad del objeto.

##### E) Empaquetado opcional dentro del JAR (Nivel 2 — Classpath)
Cuando quieras distribuir el juego como un ejecutable cerrado sin depender de la carpeta externa `./assets/`, copia tus PNG terminados a:
`c:\Opens\what-remain\whatremain-javafx\src\main\resources\assets\{tiles,walls,entities,icons}\`
Maven los incluirá automáticamente dentro de `whatremain-javafx-0.1.0-SNAPSHOT.jar`, manteniendo aún la posibilidad de que un usuario los sobreescriba desde `./assets/` externo.

---

### Forma 2 — Modificar el Arte Procedural en `VisualAssetCatalog.java`

Si prefieres iterar el aspecto visual por código (cambiar paletas de color, ruido de textura, altura de muros o formas geométricas de los personajes sin dibujar PNGs), edita [`VisualAssetCatalog.java`](../whatremain-javafx/src/main/java/com/whatremain/javafx/asset/VisualAssetCatalog.java):

| Qué quieres cambiar | Método / Constante en `VisualAssetCatalog.java` | Ejemplo de ajuste |
| :--- | :--- | :--- |
| **Altura de los muros de ruinas** | `WALL_HEIGHT_PX` (por defecto `44`) | Subir a `60` para muros catedralicios más altos. |
| **Velocidad de animación al caminar/atacar** | `resolveEntitySprite(...)` (`animationTick / 8L`) | Cambiar `8L` a `5L` para zancadas más rápidas (a 60 ticks/s, `8` = 7.5 FPS de sprite). |
| **Colores base de cada terreno** | `chooseTerrainBaseColor(terrainId, blocksSight)` | Cambiar los códigos `Color.web("#...")` de `scorched_earth`, `blighted_mire`, `ancient_flagstone`, etc. |
| **Vetas de corrupción / grietas en losas** | `buildProceduralTerrainTile(...)` | Ajustar el umbral de `pseudoNoise(...) > 0.86` o añadir patrones geométricos en el bucle del diamante. |
| **Colores de capa, capucha, armas o braseros** | `buildProceduralEntitySprite(...)`, `drawRunicBrazier(...)`, `drawSupplyCrate(...)` | Personalizar `cloakColor`, `accentColor` o dibujar cascos/escudos adicionales con `fillRect`, `fillCircle` y `fillTrapezoid`. |
| **Iconos procedurales del inventario** | `buildProceduralItemIcon(String itemId)` | Añadir formas específicas para pociones, espadas o armaduras según el `itemId`. |

Tras editar `.java`, simplemente vuelve a lanzar `mvn javafx:run` (Maven recompilará únicamente `whatremain-javafx` en ~1.5 s).

---

### Forma 3 — Modificar Mecánicas o Crear Nuevos Terrenos, Ítems y Entidades

Cuando quieres **añadir contenido nuevo al juego** (no solo cambiar la imagen de uno existente) o **ajustar estadísticas** (vida, daño, curación, peso, mapa), el proceso siempre sigue dos pasos limpios: **(1) registrar su lógica con un nuevo `id` en `whatremain-runtime`** y **(2) colocar su PNG con ese mismo `id` en `assets/`** (o dejar que el fallback procedural lo dibuje de inmediato).

#### Receta A: Añadir un nuevo tipo de terreno (ej. `acidic_sludge`)
1. **Regístralo en [`CoreContentCatalog.registerTerrains()`](../whatremain-runtime/src/main/java/com/whatremain/runtime/content/CoreContentCatalog.java)**:
   ```java
   // walkable = true, blocksSight = false, corruptionPerSecond = 8
   terrains.register(new TerrainDefinition(
           "acidic_sludge", AssetId.of("terrain:acidic_sludge"), true, false, 8));
   ```
2. **Píntalo en el mapa dentro de [`DemoScenarioFactory.buildDemo()`](../whatremain-runtime/src/main/java/com/whatremain/runtime/content/DemoScenarioFactory.java)**:
   ```java
   TerrainDefinition sludge = catalog.terrains().getOrThrow("acidic_sludge");
   map.setTile(4, 5, 0, sludge);
   ```
3. **Añade su textura (opcional)**: guarda `c:\Opens\what-remain\assets\tiles\acidic_sludge.png` (`64×36 px`). Si aún no creas el PNG, `VisualAssetCatalog` generará una losa procedural automáticamente a partir del hash de `"acidic_sludge"`.

#### Receta B: Añadir un nuevo ítem consumible o arma (ej. `anti_blight_tonic`)
1. **Regístralo en [`CoreContentCatalog.registerItems()`](../whatremain-runtime/src/main/java/com/whatremain/runtime/content/CoreContentCatalog.java)**:
   ```java
   items.register(new ItemDefinition(
           "anti_blight_tonic",
           "Tónico Anticorrupción",
           ItemCategory.CONSUMABLE,
           AssetId.of("item:anti_blight_tonic"),
           0.4,                 // peso
           5,                   // cantidad máxima por stack
           Optional.empty(),    // sin ranura de equipo (consumible)
           ItemEffect.consumable(10, 20, 60) // +10 HP, +20 Vigor, -60 Corrupción
   ));
   ```
2. **Entrégalo en el inventario inicial o en un cofre en [`DemoScenarioFactory.buildDemo()`](../whatremain-runtime/src/main/java/com/whatremain/runtime/content/DemoScenarioFactory.java)**:
   ```java
   playerInv.addItem(catalog.items().getOrThrow("anti_blight_tonic"), 2);
   ```
3. **Añade su icono (opcional)**: guarda `c:\Opens\what-remain\assets\icons\anti_blight_tonic.png` (`28×28 px`).

#### Receta C: Añadir un nuevo enemigo o NPC (ej. `cultist_zealot`)
1. **Instáncialo en [`DemoScenarioFactory.buildDemo()`](../whatremain-runtime/src/main/java/com/whatremain/runtime/content/DemoScenarioFactory.java)**:
   ```java
   spawnEnemy(
           world, map,
           "cultist_zealot", "Fanático de la Ceniza",
           new GridCoord(8, 9),
           55, 70, 15, DamageType.ARCANE_BLIGHT,
           1.70, 1.10, 2,
           2.7, 5.5, 10.0
   );
   ```
2. **Añade su arte en `assets/entities/`**:
   - Boceto rápido estático: `assets/entities/cultist_zealot.png` (`48×64 px`), o
   - Hoja animada completa de 8 direcciones: `assets/entities/cultist_zealot_sheet.png` (`384×512 px`).
3. Ejecuta `mvn clean test` para verificar que todas las invariantes de arquitectura y simulación siguen en verde, y `mvn javafx:run` para probarlo en el mundo isométrico.
