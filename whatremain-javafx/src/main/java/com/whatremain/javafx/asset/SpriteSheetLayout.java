package com.whatremain.javafx.asset;

import com.whatremain.runtime.snapshot.ActionState;
import com.whatremain.runtime.snapshot.FacingDirection;

/**
 * Pure-Java UV cell calculator for 8-directional entity sprite sheets
 * ({@code assets/entities/<archetypeId>_sheet.png}).
 *
 * <p>Row convention (8 rows top-to-bottom matching {@link FacingDirection#ordinal()}):
 * {@code 0=N, 1=NE, 2=E, 3=SE, 4=S, 5=SW, 6=W, 7=NW}.
 *
 * <p>Supported column layouts:
 * <ul>
 *   <li><b>8 columns (standard animated)</b>:
 *       Col 0..1 = IDLE (2 frames), Col 2..3 = MOVING (2 frames),
 *       Col 4..5 = ATTACKING (2 frames), Col 6 = INTERACTING, Col 7 = DEAD.</li>
 *   <li><b>5 columns (compact state-per-column)</b>:
 *       Col 0 = IDLE, Col 1 = MOVING, Col 2 = ATTACKING, Col 3 = INTERACTING, Col 4 = DEAD.</li>
 *   <li><b>1 column (directional static)</b>:
 *       Single pose per {@link FacingDirection}.</li>
 * </ul>
 */
public final class SpriteSheetLayout {

    public static final int DIRECTION_ROWS = 8;

    public record CellRegion(
            double srcX,
            double srcY,
            double srcW,
            double srcH,
            double pivotX,
            double pivotY,
            int row,
            int col,
            int totalCols
    ) {
    }

    private SpriteSheetLayout() {
    }

    public static CellRegion computeCell(
            int sheetWidth,
            int sheetHeight,
            FacingDirection facing,
            ActionState actionState,
            int animPhase) {
        int safeWidth = Math.max(1, sheetWidth);
        int safeHeight = Math.max(DIRECTION_ROWS, sheetHeight);
        FacingDirection dir = facing != null ? facing : FacingDirection.S;
        ActionState state = actionState != null ? actionState : ActionState.IDLE;
        int phase = Math.max(0, animPhase) % 2;

        int totalCols = detectColumnCount(safeWidth, safeHeight);
        int col = selectColumn(totalCols, state, phase);
        int row = dir.ordinal();

        double cellW = (double) safeWidth / totalCols;
        double cellH = (double) safeHeight / DIRECTION_ROWS;
        double srcX = col * cellW;
        double srcY = row * cellH;
        double pivotX = cellW * 0.5;
        double footInset = Math.max(2.0, Math.round(cellH * (6.0 / 64.0)));
        double pivotY = Math.max(cellH * 0.5, cellH - footInset);

        return new CellRegion(srcX, srcY, cellW, cellH, pivotX, pivotY, row, col, totalCols);
    }

    public static int detectColumnCount(int sheetWidth, int sheetHeight) {
        double cellH = (double) sheetHeight / DIRECTION_ROWS;
        double widthInCellHeights = sheetWidth / Math.max(1.0, cellH);
        if (widthInCellHeights <= 2.0) {
            return 1;
        }
        if (sheetWidth % 5 == 0 && widthInCellHeights <= 5.4) {
            return 5;
        }
        if (sheetWidth % 8 == 0) {
            return 8;
        }
        if (sheetWidth % 5 == 0) {
            return 5;
        }
        return 8;
    }

    private static int selectColumn(int totalCols, ActionState state, int phase) {
        if (totalCols <= 1) {
            return 0;
        }
        if (totalCols == 5) {
            return Math.min(4, state.ordinal());
        }
        return switch (state) {
            case IDLE -> phase;
            case MOVING -> 2 + phase;
            case ATTACKING -> 4 + phase;
            case INTERACTING -> 6;
            case DEAD -> 7;
        };
    }
}
