# Carpeta de Assets Editables (`assets/`) — WhatRemain

Coloca aquí tus archivos `.png` personalizados para reemplazar al instante los gráficos procedurales del juego **sin recompilar**. Con el juego abierto (`mvn javafx:run`), pulsa **`F5`** para recargar todos los assets en caliente.

## Estructura y Convenciones Rápidas

| Subcarpeta | Patrón de nombre | Dimensiones recomendadas | Punto de pivote automático |
| :--- | :--- | :--- | :--- |
| `assets/tiles/` | `<terrainId>.png` o `<terrainId>_e<elev>.png` | `64×36` px (cota 0) o `64×(36 + 16·elev)` px (diamante superior `64×32` px) | `(32, 16)` (centro del rombo superior) |
| `assets/walls/` | `<terrainId>.png` o `<terrainId>_e<elev>.png` | `64×76` px (`32` px techo + `44` px muro vertical) | `(w/2, h - 16)` (centro de la base del muro) |
| `assets/entities/` | `<archetypeId>_sheet.png`<br>`<archetypeId>_<state>_<facing>.png`<br>`<archetypeId>.png` | Frame base `48×64` px (sheet 8×8: `384×512` px; 8 filas `N,NE,E,SE,S,SW,W,NW`) | `(w/2, h - 6)` (pies / base de apoyo) |
| `assets/icons/` | `<itemId>.png` | `28×28` o `32×32` px | Escalado automático en ranura HUD (`18×18` px) |

## Prioridad de Carga
1. **Disco externo** (`./assets/...`, `../assets/...` o ruta indicada con `-Dwhatremain.assets.dir=...`)
2. **Classpath empaquetado** (`whatremain-javafx/src/main/resources/assets/...`)
3. **Generador procedural en memoria** (`VisualAssetCatalog`, respaldo automático si falta el PNG)

Consulta la documentación completa de IDs, plantillas de *sprite sheets* y creación de nuevos terrenos/entidades/ítems en [`docs/04-guia-de-assets-y-modificacion.md`](../docs/04-guia-de-assets-y-modificacion.md).
