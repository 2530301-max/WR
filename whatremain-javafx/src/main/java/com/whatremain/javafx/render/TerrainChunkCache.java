package com.whatremain.javafx.render;

import com.whatremain.javafx.asset.SpriteFrame;
import com.whatremain.javafx.asset.VisualAssetManager;
import com.whatremain.javafx.iso.IsometricProjection;
import com.whatremain.javafx.iso.ScreenPoint;
import com.whatremain.javafx.iso.TileBounds;
import com.whatremain.runtime.snapshot.TileView;
import javafx.scene.image.PixelReader;
import javafx.scene.image.PixelWriter;
import javafx.scene.image.WritableImage;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Layer 1 offscreen chunk cache grouping static ground tiles into {@code 16x16} isometric {@link WritableImage}s.
 * Rebuilds a chunk only when its constituent tile state hash ({@code terrainId}, {@code elevation}, {@code blocksSight})
 * changes, drastically reducing per-frame {@code GraphicsContext.drawImage} calls.
 */
public final class TerrainChunkCache {

    public static final int CHUNK_SIZE = 16;

    public record CachedChunk(
            int chunkCol,
            int chunkRow,
            int stateSignature,
            double originIsoX,
            double originIsoY,
            int widthPx,
            int heightPx,
            WritableImage image
    ) {
    }

    private final Map<Long, CachedChunk> chunks = new HashMap<>();
    private List<TileView> indexedTileListRef;
    private int indexedWidth;
    private int indexedHeight;
    private TileView[] cachedGrid;

    public List<CachedChunk> resolveVisibleChunks(
            List<TileView> allTiles,
            int mapWidth,
            int mapHeight,
            TileBounds visibleBounds,
            VisualAssetManager assets) {
        Objects.requireNonNull(allTiles, "allTiles");
        Objects.requireNonNull(visibleBounds, "visibleBounds");
        Objects.requireNonNull(assets, "assets");

        if (visibleBounds.isEmpty() || allTiles.isEmpty()) {
            return List.of();
        }

        // Index tiles once per immutable level tile list (O(1) reuse on every subsequent 60 FPS frame)
        if (allTiles != indexedTileListRef || mapWidth != indexedWidth || mapHeight != indexedHeight || cachedGrid == null) {
            if (mapWidth != indexedWidth || mapHeight != indexedHeight || cachedGrid == null) {
                chunks.clear();
                cachedGrid = new TileView[mapWidth * mapHeight];
            }
            for (TileView tile : allTiles) {
                if (tile.col() >= 0 && tile.col() < mapWidth && tile.row() >= 0 && tile.row() < mapHeight) {
                    cachedGrid[tile.row() * mapWidth + tile.col()] = tile;
                }
            }
            indexedTileListRef = allTiles;
            indexedWidth = mapWidth;
            indexedHeight = mapHeight;
        }
        TileView[] grid = cachedGrid;

        int minChunkCol = visibleBounds.minCol() / CHUNK_SIZE;
        int maxChunkCol = visibleBounds.maxCol() / CHUNK_SIZE;
        int minChunkRow = visibleBounds.minRow() / CHUNK_SIZE;
        int maxChunkRow = visibleBounds.maxRow() / CHUNK_SIZE;

        List<CachedChunk> visibleChunks = new ArrayList<>();
        // Iterate chunks in topological Painter's order (chunkCol + chunkRow ascending)
        List<int[]> coords = new ArrayList<>();
        for (int cr = minChunkRow; cr <= maxChunkRow; cr++) {
            for (int cc = minChunkCol; cc <= maxChunkCol; cc++) {
                coords.add(new int[]{cc, cr});
            }
        }
        coords.sort(Comparator.comparingInt((int[] c) -> c[0] + c[1]).thenComparingInt(c -> c[0]));

        for (int[] c : coords) {
            int chunkCol = c[0];
            int chunkRow = c[1];
            CachedChunk chunk = getOrBakeChunk(chunkCol, chunkRow, grid, mapWidth, mapHeight, assets);
            if (chunk != null) {
                visibleChunks.add(chunk);
            }
        }
        return visibleChunks;
    }

    public void clear() {
        chunks.clear();
        indexedTileListRef = null;
        cachedGrid = null;
    }

    private CachedChunk getOrBakeChunk(
            int chunkCol,
            int chunkRow,
            TileView[] grid,
            int mapWidth,
            int mapHeight,
            VisualAssetManager assets) {
        int cStart = chunkCol * CHUNK_SIZE;
        int rStart = chunkRow * CHUNK_SIZE;
        int cEnd = Math.min(mapWidth - 1, cStart + CHUNK_SIZE - 1);
        int rEnd = Math.min(mapHeight - 1, rStart + CHUNK_SIZE - 1);
        if (cEnd < cStart || rEnd < rStart) {
            return null;
        }

        long key = (((long) chunkCol) << 32) ^ (chunkRow & 0xFFFFFFFFL);
        CachedChunk fastHit = chunks.get(key);

        List<TileView> chunkTiles = new ArrayList<>((cEnd - cStart + 1) * (rEnd - rStart + 1));
        int signature = 17;
        for (int r = rStart; r <= rEnd; r++) {
            for (int c = cStart; c <= cEnd; c++) {
                TileView t = grid[r * mapWidth + c];
                if (t != null) {
                    chunkTiles.add(t);
                    signature = 31 * signature + t.col();
                    signature = 31 * signature + t.row();
                    signature = 31 * signature + t.elevation();
                    signature = 31 * signature + Objects.hashCode(t.terrainId());
                    signature = 31 * signature + (t.blocksSight() ? 1 : 0);
                }
            }
        }

        if (fastHit != null && fastHit.stateSignature() == signature) {
            return fastHit;
        }

        if (chunkTiles.isEmpty()) {
            return null;
        }

        // Painter's Algorithm inside chunk: (col + row) ascending, then elevation ascending, then col ascending
        chunkTiles.sort(Comparator
                .comparingInt((TileView t) -> t.col() + t.row())
                .thenComparingInt(TileView::elevation)
                .thenComparingInt(TileView::col));

        double minIsoX = Double.POSITIVE_INFINITY;
        double minIsoY = Double.POSITIVE_INFINITY;
        double maxIsoX = Double.NEGATIVE_INFINITY;
        double maxIsoY = Double.NEGATIVE_INFINITY;

        for (TileView tile : chunkTiles) {
            SpriteFrame frame = assets.resolveTerrainTile(tile.terrainId(), tile.elevation(), tile.blocksSight());
            ScreenPoint isoCenter = IsometricProjection.worldToIso(
                    tile.col() + 0.5, tile.row() + 0.5, tile.elevation());
            double left = isoCenter.x() - frame.pivotX();
            double top = isoCenter.y() - frame.pivotY();
            minIsoX = Math.min(minIsoX, left);
            minIsoY = Math.min(minIsoY, top);
            maxIsoX = Math.max(maxIsoX, left + frame.srcW());
            maxIsoY = Math.max(maxIsoY, top + frame.srcH());
        }

        int originX = (int) Math.floor(minIsoX);
        int originY = (int) Math.floor(minIsoY);
        int widthPx = Math.max(1, (int) Math.ceil(maxIsoX) - originX);
        int heightPx = Math.max(1, (int) Math.ceil(maxIsoY) - originY);

        WritableImage chunkImage = new WritableImage(widthPx, heightPx);
        PixelWriter writer = chunkImage.getPixelWriter();
        PixelReader destReader = chunkImage.getPixelReader();

        for (TileView tile : chunkTiles) {
            SpriteFrame frame = assets.resolveTerrainTile(tile.terrainId(), tile.elevation(), tile.blocksSight());
            PixelReader srcReader = frame.atlasImage().getPixelReader();
            if (srcReader == null) {
                continue;
            }
            ScreenPoint isoCenter = IsometricProjection.worldToIso(
                    tile.col() + 0.5, tile.row() + 0.5, tile.elevation());
            int destX0 = (int) Math.round(isoCenter.x() - frame.pivotX()) - originX;
            int destY0 = (int) Math.round(isoCenter.y() - frame.pivotY()) - originY;
            int srcX0 = (int) Math.round(frame.srcX());
            int srcY0 = (int) Math.round(frame.srcY());
            int w = (int) Math.round(frame.srcW());
            int h = (int) Math.round(frame.srcH());

            for (int sy = 0; sy < h; sy++) {
                int dy = destY0 + sy;
                if (dy < 0 || dy >= heightPx) {
                    continue;
                }
                for (int sx = 0; sx < w; sx++) {
                    int dx = destX0 + sx;
                    if (dx < 0 || dx >= widthPx) {
                        continue;
                    }
                    int argb = srcReader.getArgb(srcX0 + sx, srcY0 + sy);
                    int alpha = (argb >>> 24) & 0xFF;
                    if (alpha == 255) {
                        writer.setArgb(dx, dy, argb);
                    } else if (alpha > 0) {
                        int dstArgb = destReader.getArgb(dx, dy);
                        writer.setArgb(dx, dy, blendOver(argb, dstArgb));
                    }
                }
            }
        }

        CachedChunk baked = new CachedChunk(
                chunkCol, chunkRow, signature, originX, originY, widthPx, heightPx, chunkImage);
        chunks.put(key, baked);
        return baked;
    }

    private static int blendOver(int srcArgb, int dstArgb) {
        int sa = (srcArgb >>> 24) & 0xFF;
        int da = (dstArgb >>> 24) & 0xFF;
        if (da == 0) {
            return srcArgb;
        }
        int invSa = 255 - sa;
        int outA = sa + (da * invSa) / 255;
        if (outA == 0) {
            return 0;
        }
        int sr = (srcArgb >>> 16) & 0xFF;
        int sg = (srcArgb >>> 8) & 0xFF;
        int sb = srcArgb & 0xFF;
        int dr = (dstArgb >>> 16) & 0xFF;
        int dg = (dstArgb >>> 8) & 0xFF;
        int db = dstArgb & 0xFF;

        int outR = (sr * sa + ((dr * da) / 255) * invSa) / outA;
        int outG = (sg * sa + ((dg * da) / 255) * invSa) / outA;
        int outB = (sb * sa + ((db * da) / 255) * invSa) / outA;
        return (Math.min(255, outA) << 24)
                | (Math.min(255, outR) << 16)
                | (Math.min(255, outG) << 8)
                | Math.min(255, outB);
    }
}
