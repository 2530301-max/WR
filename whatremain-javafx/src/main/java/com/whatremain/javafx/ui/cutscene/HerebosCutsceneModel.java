package com.whatremain.javafx.ui.cutscene;

import com.whatremain.runtime.CharacterClassId;
import com.whatremain.runtime.snapshot.ActionState;
import com.whatremain.runtime.snapshot.FacingDirection;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Pure-Java deterministic timeline for the Level 5 Golden Treasure Hall confrontation with Herebos Fiel.
 *
 * <p>Herebos attempts to persuade the hero while his speech is forcibly cut off mid-sentence
 * as the protagonist lunges straight into live combat (zero possibility of dialogue completion).
 */
public final class HerebosCutsceneModel {

    public static final double TOTAL_DURATION_SECONDS = 8.0;

    public enum Beat {
        GOLDEN_ARRIVAL,          // 0.0 .. 2.4s: Hero enters the opulent treasure hall
        INTERRUPTED_PERSUASION,  // 2.4 .. 6.2s: Herebos speaks of Lyra's sacrifice, cut off mid-sentence
        PROTAGONIST_LUNGE        // 6.2 .. 8.0s: Hero lunges into attack; direct transition into gameplay
    }

    private final HerebosCutsceneNarrative narrative;
    private final List<String> pendingAudioCues = new ArrayList<>();

    private double elapsedSeconds;
    private long animationTick;
    private boolean finished;
    private boolean skipped;
    private Beat lastAnnouncedBeat;

    private double heroX = 2.6;
    private double heroY = 4.5;
    private FacingDirection heroFacing = FacingDirection.E;
    private ActionState heroState = ActionState.MOVING;

    private final double herebosX = 5.4;
    private final double herebosY = 4.5;
    private FacingDirection herebosFacing = FacingDirection.W;
    private ActionState herebosState = ActionState.IDLE;

    private double cameraFocusX = 4.0;
    private double cameraFocusY = 4.5;
    private double cameraZoom = 1.45;
    private double cameraShake = 0.0;
    private double attackFlashAlpha = 0.0;

    public HerebosCutsceneModel(CharacterClassId classId) {
        this.narrative = HerebosCutsceneNarrative.forClass(Objects.requireNonNull(classId, "classId"));
        reset();
    }

    public void reset() {
        elapsedSeconds = 0.0;
        animationTick = 0L;
        finished = false;
        skipped = false;
        lastAnnouncedBeat = null;
        pendingAudioCues.clear();
        evaluateTimeline();
    }

    public void update(double deltaSeconds) {
        if (finished || deltaSeconds <= 0.0) {
            return;
        }
        double clampedDt = Math.min(deltaSeconds, 0.10);
        elapsedSeconds = Math.min(TOTAL_DURATION_SECONDS, elapsedSeconds + clampedDt);
        animationTick++;
        evaluateTimeline();
        if (elapsedSeconds >= TOTAL_DURATION_SECONDS) {
            finished = true;
        }
    }

    public boolean requestSkip() {
        if (finished) {
            return false;
        }
        skipped = true;
        finished = true;
        pendingAudioCues.add("sfx:hero_lunge_combat");
        return true;
    }

    public boolean isFinished() {
        return finished;
    }

    public boolean wasSkipped() {
        return skipped;
    }

    public double getElapsedSeconds() {
        return elapsedSeconds;
    }

    public double getProgressRatio() {
        return Math.max(0.0, Math.min(1.0, elapsedSeconds / TOTAL_DURATION_SECONDS));
    }

    public long getAnimationTick() {
        return animationTick;
    }

    public HerebosCutsceneNarrative getNarrative() {
        return narrative;
    }

    public Beat currentBeat() {
        if (elapsedSeconds < 2.4) {
            return Beat.GOLDEN_ARRIVAL;
        }
        if (elapsedSeconds < 6.2) {
            return Beat.INTERRUPTED_PERSUASION;
        }
        return Beat.PROTAGONIST_LUNGE;
    }

    public String currentSpeakerLabel() {
        return switch (currentBeat()) {
            case GOLDEN_ARRIVAL -> "Sala de las Riquezas";
            case INTERRUPTED_PERSUASION -> "Herebos Fiel, Vasallo de Malakor";
            case PROTAGONIST_LUNGE -> narrative.heroDisplayName() + " — ¡Al Ataque!";
        };
    }

    public String currentSubtitleText() {
        return switch (currentBeat()) {
            case GOLDEN_ARRIVAL -> narrative.entranceCaptionEs();
            case INTERRUPTED_PERSUASION -> narrative.herebosInterruptedSpeechEs();
            case PROTAGONIST_LUNGE -> narrative.heroAttackShoutEs();
        };
    }

    public boolean isCombatAlertVisible() {
        return currentBeat() == Beat.PROTAGONIST_LUNGE;
    }

    public List<String> drainAudioCues() {
        if (pendingAudioCues.isEmpty()) {
            return List.of();
        }
        List<String> copy = List.copyOf(pendingAudioCues);
        pendingAudioCues.clear();
        return copy;
    }

    public double getHeroX() {
        return heroX;
    }

    public double getHeroY() {
        return heroY;
    }

    public FacingDirection getHeroFacing() {
        return heroFacing;
    }

    public ActionState getHeroState() {
        return heroState;
    }

    public double getHerebosX() {
        return herebosX;
    }

    public double getHerebosY() {
        return herebosY;
    }

    public FacingDirection getHerebosFacing() {
        return herebosFacing;
    }

    public ActionState getHerebosState() {
        return herebosState;
    }

    public double getCameraFocusX() {
        return cameraFocusX;
    }

    public double getCameraFocusY() {
        return cameraFocusY;
    }

    public double getCameraZoom() {
        return cameraZoom;
    }

    public double getCameraShake() {
        return cameraShake;
    }

    public double getAttackFlashAlpha() {
        return attackFlashAlpha;
    }

    private void evaluateTimeline() {
        Beat beat = currentBeat();
        if (beat != lastAnnouncedBeat) {
            lastAnnouncedBeat = beat;
            switch (beat) {
                case GOLDEN_ARRIVAL -> pendingAudioCues.add("bgm:golden_treasury_hall");
                case INTERRUPTED_PERSUASION -> pendingAudioCues.add("sfx:herebos_persuasion");
                case PROTAGONIST_LUNGE -> {
                    pendingAudioCues.add("sfx:hero_battle_cry");
                    pendingAudioCues.add("sfx:hero_lunge_combat");
                }
            }
        }

        switch (beat) {
            case GOLDEN_ARRIVAL -> {
                double t = clamp01(elapsedSeconds / 2.4);
                heroX = lerp(1.8, 3.6, smoothstep(0.0, 1.0, t));
                heroY = 4.5;
                heroFacing = FacingDirection.E;
                heroState = t < 0.92 ? ActionState.MOVING : ActionState.IDLE;

                herebosFacing = FacingDirection.W;
                herebosState = ActionState.IDLE;

                cameraFocusX = lerp(3.4, 4.5, t);
                cameraFocusY = 4.5;
                cameraZoom = lerp(1.38, 1.56, t);
                cameraShake = 0.0;
                attackFlashAlpha = elapsedSeconds < 0.4 ? 1.0 - (elapsedSeconds / 0.4) : 0.0;
            }
            case INTERRUPTED_PERSUASION -> {
                double t = clamp01((elapsedSeconds - 2.4) / 3.8);
                heroX = 3.6;
                heroY = 4.5;
                heroFacing = FacingDirection.E;
                heroState = ActionState.IDLE;

                herebosFacing = FacingDirection.W;
                herebosState = ActionState.INTERACTING;

                cameraFocusX = lerp(4.5, 4.9, t);
                cameraFocusY = 4.5;
                cameraZoom = lerp(1.56, 1.66, t);
                cameraShake = 0.0;
                attackFlashAlpha = 0.0;
            }
            case PROTAGONIST_LUNGE -> {
                double t = clamp01((elapsedSeconds - 6.2) / 1.8);
                // Protagonist cuts Herebos off mid-sentence and charges directly into combat
                heroX = lerp(3.6, 4.85, smoothstep(0.0, 0.75, t));
                heroY = 4.5;
                heroFacing = FacingDirection.E;
                heroState = ActionState.ATTACKING;

                herebosFacing = FacingDirection.W;
                herebosState = t > 0.35 ? ActionState.ATTACKING : ActionState.IDLE;

                cameraFocusX = lerp(4.9, 4.7, t);
                cameraFocusY = 4.5;
                cameraZoom = lerp(1.66, 1.74, t);
                cameraShake = Math.max(0.0, 6.0 * (1.0 - t));
                attackFlashAlpha = t < 0.25 ? 0.35 * (1.0 - t / 0.25) : 0.0;
            }
        }
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    private static double clamp01(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }

    private static double smoothstep(double edge0, double edge1, double x) {
        double t = clamp01((x - edge0) / (edge1 - edge0));
        return t * t * (3.0 - 2.0 * t);
    }
}
