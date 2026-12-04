package com.whatremain.javafx.ui.screens;

import com.whatremain.runtime.CharacterClassId;
import com.whatremain.runtime.snapshot.ActionState;
import com.whatremain.runtime.snapshot.CharacterClassView;
import com.whatremain.runtime.snapshot.FacingDirection;

import java.util.List;
import java.util.Objects;

/**
 * Pure-Java headless state machine backing {@link CharacterSelectionScreen}.
 *
 * <p>Contains zero {@code javafx.*} imports so keyboard/gamepad card browsing, 8-way preview rotation,
 * skill preview pose timing, and confirmation target selection are 100% unit-testable in JUnit 5.
 */
public final class CharacterSelectionModel {

    public enum FocusZone {
        CLASS_CARDS,
        CONFIRM_BUTTON,
        BACK_BUTTON
    }

    private static final FacingDirection[] CLOCKWISE_DIRECTIONS = FacingDirection.values();
    private static final int SKILL_PREVIEW_DURATION_TICKS = 42;

    private final List<CharacterClassView> classes;
    private int selectedIndex;
    private FocusZone focusZone = FocusZone.CLASS_CARDS;
    private FacingDirection previewFacing = FacingDirection.SE;
    private int skillPreviewTicksRemaining;
    private long animationTick;

    public CharacterSelectionModel(List<CharacterClassView> classes) {
        Objects.requireNonNull(classes, "classes");
        if (classes.isEmpty()) {
            throw new IllegalArgumentException("Character class list must not be empty");
        }
        this.classes = List.copyOf(classes);
    }

    public List<CharacterClassView> getClasses() {
        return classes;
    }

    public int getSelectedIndex() {
        return selectedIndex;
    }

    public void selectIndex(int index) {
        if (index >= 0 && index < classes.size()) {
            this.selectedIndex = index;
            this.previewFacing = FacingDirection.SE;
            this.skillPreviewTicksRemaining = 0;
        }
    }

    public void selectPreviousClass() {
        int next = (selectedIndex - 1 + classes.size()) % classes.size();
        selectIndex(next);
    }

    public void selectNextClass() {
        int next = (selectedIndex + 1) % classes.size();
        selectIndex(next);
    }

    public CharacterClassView selectedClass() {
        return classes.get(selectedIndex);
    }

    public CharacterClassId selectedClassId() {
        return selectedClass().classId();
    }

    public FocusZone getFocusZone() {
        return focusZone;
    }

    public void setFocusZone(FocusZone focusZone) {
        this.focusZone = Objects.requireNonNull(focusZone, "focusZone");
    }

    public FacingDirection getPreviewFacing() {
        return previewFacing;
    }

    public void rotatePreviewClockwise() {
        int idx = (previewFacing.ordinal() + 1) % CLOCKWISE_DIRECTIONS.length;
        previewFacing = CLOCKWISE_DIRECTIONS[idx];
    }

    public void rotatePreviewCounterClockwise() {
        int idx = (previewFacing.ordinal() - 1 + CLOCKWISE_DIRECTIONS.length) % CLOCKWISE_DIRECTIONS.length;
        previewFacing = CLOCKWISE_DIRECTIONS[idx];
    }

    public void triggerSkillPreview() {
        this.skillPreviewTicksRemaining = SKILL_PREVIEW_DURATION_TICKS;
    }

    public boolean isSkillPreviewActive() {
        return skillPreviewTicksRemaining > 0;
    }

    public ActionState currentPreviewActionState() {
        return skillPreviewTicksRemaining > 0 ? ActionState.ATTACKING : ActionState.MOVING;
    }

    public long getAnimationTick() {
        return animationTick;
    }

    public void advancePreviewTick() {
        animationTick++;
        if (skillPreviewTicksRemaining > 0) {
            skillPreviewTicksRemaining--;
        }
    }

    /**
     * Processes a logical navigation input and returns {@code true} if the user confirmed the selected class
     * and the router should launch {@code GameSession.createNewSession(selectedClassId())}.
     */
    public boolean handleNavInput(UiNavInput input, Runnable onBackRequested) {
        Objects.requireNonNull(input, "input");
        switch (input) {
            case LEFT -> {
                if (focusZone == FocusZone.CLASS_CARDS) {
                    selectPreviousClass();
                } else if (focusZone == FocusZone.BACK_BUTTON) {
                    focusZone = FocusZone.CONFIRM_BUTTON;
                }
            }
            case RIGHT -> {
                if (focusZone == FocusZone.CLASS_CARDS) {
                    selectNextClass();
                } else if (focusZone == FocusZone.CONFIRM_BUTTON) {
                    focusZone = FocusZone.BACK_BUTTON;
                }
            }
            case DOWN, NEXT_FOCUS -> focusZone = switch (focusZone) {
                case CLASS_CARDS -> FocusZone.CONFIRM_BUTTON;
                case CONFIRM_BUTTON -> FocusZone.BACK_BUTTON;
                case BACK_BUTTON -> FocusZone.CLASS_CARDS;
            };
            case UP, PREV_FOCUS -> focusZone = switch (focusZone) {
                case CLASS_CARDS -> FocusZone.BACK_BUTTON;
                case CONFIRM_BUTTON -> FocusZone.CLASS_CARDS;
                case BACK_BUTTON -> FocusZone.CONFIRM_BUTTON;
            };
            case ROTATE_CCW -> rotatePreviewCounterClockwise();
            case ROTATE_CW -> rotatePreviewClockwise();
            case SECONDARY_ACTION -> triggerSkillPreview();
            case CONFIRM -> {
                if (focusZone == FocusZone.CLASS_CARDS) {
                    focusZone = FocusZone.CONFIRM_BUTTON;
                    triggerSkillPreview();
                    return false;
                }
                if (focusZone == FocusZone.CONFIRM_BUTTON) {
                    return true;
                }
                if (focusZone == FocusZone.BACK_BUTTON && onBackRequested != null) {
                    onBackRequested.run();
                }
            }
            case CANCEL -> {
                if (focusZone != FocusZone.CLASS_CARDS) {
                    focusZone = FocusZone.CLASS_CARDS;
                } else if (onBackRequested != null) {
                    onBackRequested.run();
                }
            }
            default -> {
            }
        }
        return false;
    }
}
