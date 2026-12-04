package com.whatremain.javafx.ui.cutscene;

import com.whatremain.runtime.CharacterClassId;
import com.whatremain.runtime.snapshot.ActionState;
import com.whatremain.runtime.snapshot.FacingDirection;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Pure-Java deterministic timeline and state machine for the intro abduction cutscene.
 *
 * <p>Contains zero {@code javafx.*} imports so beat progression, camera keyframes, actor positions,
 * audio cues, class adaptation, and idempotent skip behavior are 100% unit-testable in JUnit 5.
 */
public final class IntroCutsceneModel {

    public static final double TOTAL_DURATION_SECONDS = 12.0;

    public enum Beat {
        CALM_BEFORE_STORM,   // 0.0 .. 2.6s: Hero and sister at the sanctuary threshold
        COLOSSUS_EMERGENCE,  // 2.6 .. 5.8s: Giant Archon emerges from the abyssal rift
        ABDUCTION_DESCENT,   // 5.8 .. 9.2s: Giant seizes sister and drags her into the depths
        VOW_AND_FADE         // 9.2 .. 12.0s: Hero vows to rescue her; fade to gameplay
    }

    private final IntroCutsceneNarrative narrative;
    private final List<String> pendingAudioCues = new ArrayList<>();

    private double elapsedSeconds;
    private long animationTick;
    private boolean finished;
    private boolean skipped;
    private Beat lastAnnouncedBeat;

    // Interpolated scene actor & camera coordinates (world space on 9x9 intro stage)
    private double heroX = 3.2;
    private double heroY = 4.8;
    private FacingDirection heroFacing = FacingDirection.E;
    private ActionState heroState = ActionState.IDLE;

    private double sisterX = 4.3;
    private double sisterY = 4.3;
    private double sisterZ = 0.0;
    private FacingDirection sisterFacing = FacingDirection.SE;
    private ActionState sisterState = ActionState.IDLE;
    private boolean sisterVisible = true;

    private double bossX = 7.4;
    private double bossY = 2.0;
    private double bossZ = 2.2;
    private FacingDirection bossFacing = FacingDirection.SW;
    private ActionState bossState = ActionState.IDLE;
    private boolean bossVisible = false;
    private double bossOpacity = 0.0;

    private double riftIntensity = 0.0;
    private double cameraFocusX = 4.0;
    private double cameraFocusY = 4.5;
    private double cameraZoom = 1.48;
    private double cameraShake = 0.0;
    private double fadeToBlackAlpha = 0.0;

    public IntroCutsceneModel(CharacterClassId classId) {
        this.narrative = IntroCutsceneNarrative.forClass(Objects.requireNonNull(classId, "classId"));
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

    /**
     * Immediately marks the cutscene as finished due to player skip input.
     * Idempotent: returns {@code true} only on the first transition to finished state.
     */
    public boolean requestSkip() {
        if (finished) {
            return false;
        }
        skipped = true;
        finished = true;
        pendingAudioCues.add("sfx:ui_skip");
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

    public IntroCutsceneNarrative getNarrative() {
        return narrative;
    }

    public Beat currentBeat() {
        if (elapsedSeconds < 2.6) {
            return Beat.CALM_BEFORE_STORM;
        }
        if (elapsedSeconds < 5.8) {
            return Beat.COLOSSUS_EMERGENCE;
        }
        if (elapsedSeconds < 9.2) {
            return Beat.ABDUCTION_DESCENT;
        }
        return Beat.VOW_AND_FADE;
    }

    public String currentSpeakerLabel() {
        return switch (currentBeat()) {
            case CALM_BEFORE_STORM -> "Crónica del Umbral";
            case COLOSSUS_EMERGENCE -> narrative.sisterDisplayName();
            case ABDUCTION_DESCENT -> "Arconte Malakor";
            case VOW_AND_FADE -> narrative.heroDisplayName();
        };
    }

    public String currentSubtitleText() {
        return switch (currentBeat()) {
            case CALM_BEFORE_STORM -> narrative.openingCaptionEs();
            case COLOSSUS_EMERGENCE -> narrative.sisterCryEs();
            case ABDUCTION_DESCENT -> "«Esta luz pertenece a las profundidades. ¡Desciende si osas reclamarla!»";
            case VOW_AND_FADE -> narrative.heroVowEs();
        };
    }

    public boolean isObjectiveBannerVisible() {
        return currentBeat() == Beat.VOW_AND_FADE;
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

    public double getSisterX() {
        return sisterX;
    }

    public double getSisterY() {
        return sisterY;
    }

    public double getSisterZ() {
        return sisterZ;
    }

    public FacingDirection getSisterFacing() {
        return sisterFacing;
    }

    public ActionState getSisterState() {
        return sisterState;
    }

    public boolean isSisterVisible() {
        return sisterVisible;
    }

    public double getBossX() {
        return bossX;
    }

    public double getBossY() {
        return bossY;
    }

    public double getBossZ() {
        return bossZ;
    }

    public FacingDirection getBossFacing() {
        return bossFacing;
    }

    public ActionState getBossState() {
        return bossState;
    }

    public boolean isBossVisible() {
        return bossVisible;
    }

    public double getBossOpacity() {
        return bossOpacity;
    }

    public double getRiftIntensity() {
        return riftIntensity;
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

    public double getFadeToBlackAlpha() {
        return fadeToBlackAlpha;
    }

    private void evaluateTimeline() {
        Beat beat = currentBeat();
        if (beat != lastAnnouncedBeat) {
            lastAnnouncedBeat = beat;
            switch (beat) {
                case CALM_BEFORE_STORM -> pendingAudioCues.add("bgm:ash_ruins_intro");
                case COLOSSUS_EMERGENCE -> {
                    pendingAudioCues.add("sfx:quake_impact");
                    pendingAudioCues.add("sfx:archon_roar");
                }
                case ABDUCTION_DESCENT -> pendingAudioCues.add("sfx:portal_vortex");
                case VOW_AND_FADE -> pendingAudioCues.add("sfx:portal_seal");
            }
        }

        switch (beat) {
            case CALM_BEFORE_STORM -> {
                double t = clamp01(elapsedSeconds / 2.6);
                heroX = lerp(2.8, 3.3, t);
                heroY = lerp(5.1, 4.7, t);
                heroFacing = FacingDirection.NE;
                heroState = t < 0.75 ? ActionState.MOVING : ActionState.IDLE;

                sisterX = lerp(4.0, 4.4, t);
                sisterY = lerp(4.6, 4.2, t);
                sisterZ = 0.0;
                sisterFacing = FacingDirection.NE;
                sisterState = ActionState.IDLE;
                sisterVisible = true;

                bossVisible = false;
                bossOpacity = 0.0;
                riftIntensity = smoothstep(0.65, 1.0, t) * 0.65;
                cameraFocusX = lerp(3.6, 4.3, t);
                cameraFocusY = lerp(4.8, 4.3, t);
                cameraZoom = lerp(1.42, 1.56, t);
                cameraShake = t > 0.75 ? (t - 0.75) * 4.0 : 0.0;
                fadeToBlackAlpha = elapsedSeconds < 0.5 ? 1.0 - (elapsedSeconds / 0.5) : 0.0;
            }
            case COLOSSUS_EMERGENCE -> {
                double t = clamp01((elapsedSeconds - 2.6) / 3.2);
                heroX = 3.3;
                heroY = 4.7;
                heroFacing = FacingDirection.NE;
                heroState = t > 0.55 ? ActionState.ATTACKING : ActionState.IDLE;

                sisterX = lerp(4.4, 4.8, smoothstep(0.3, 1.0, t));
                sisterY = lerp(4.2, 3.8, smoothstep(0.3, 1.0, t));
                sisterZ = 0.0;
                sisterFacing = FacingDirection.NE;
                sisterState = ActionState.MOVING;
                sisterVisible = true;

                bossVisible = true;
                bossOpacity = smoothstep(0.0, 0.35, t);
                bossX = lerp(6.8, 5.2, smoothstep(0.15, 0.95, t));
                bossY = lerp(2.0, 3.4, smoothstep(0.15, 0.95, t));
                bossZ = lerp(1.8, 0.0, smoothstep(0.0, 0.55, t));
                bossFacing = FacingDirection.SW;
                bossState = t > 0.6 ? ActionState.ATTACKING : ActionState.MOVING;

                riftIntensity = 0.85 + 0.15 * Math.sin(elapsedSeconds * 8.0);
                cameraFocusX = lerp(4.3, 4.7, t);
                cameraFocusY = lerp(4.3, 3.8, t);
                cameraZoom = lerp(1.56, 1.70, t);
                cameraShake = Math.max(0.0, 7.5 * (1.0 - t * 0.7));
                fadeToBlackAlpha = 0.0;
            }
            case ABDUCTION_DESCENT -> {
                double t = clamp01((elapsedSeconds - 5.8) / 3.4);
                // Protagonist lunges forward toward the giant, then is pushed back as the rift closes
                double lunge = t < 0.5 ? smoothstep(0.0, 0.5, t) : 1.0 - smoothstep(0.5, 0.9, t) * 0.3;
                heroX = lerp(3.3, 4.4, lunge);
                heroY = lerp(4.7, 3.9, lunge);
                heroFacing = FacingDirection.NE;
                heroState = t < 0.55 ? ActionState.ATTACKING : ActionState.IDLE;

                // Giant drags sister backward toward the abyssal portal at (6.8, 2.0)
                double drag = smoothstep(0.05, 0.92, t);
                bossVisible = t < 0.96;
                bossOpacity = 1.0 - smoothstep(0.72, 0.96, t);
                bossX = lerp(5.2, 6.9, drag);
                bossY = lerp(3.4, 2.0, drag);
                bossZ = lerp(0.0, 0.3, drag);
                bossFacing = FacingDirection.SW;
                bossState = ActionState.MOVING;

                sisterVisible = t < 0.94;
                sisterX = bossX - 0.35;
                sisterY = bossY + 0.35;
                sisterZ = bossZ + 0.35;
                sisterFacing = FacingDirection.SW;
                sisterState = ActionState.INTERACTING;

                riftIntensity = 1.0 - smoothstep(0.75, 1.0, t);
                cameraFocusX = lerp(4.7, 5.4, drag * 0.7);
                cameraFocusY = lerp(3.8, 3.1, drag * 0.7);
                cameraZoom = lerp(1.70, 1.52, t);
                cameraShake = (t < 0.35) ? 5.0 * (1.0 - t / 0.35) : 1.5;
                fadeToBlackAlpha = 0.0;
            }
            case VOW_AND_FADE -> {
                double t = clamp01((elapsedSeconds - 9.2) / 2.8);
                heroX = 4.1;
                heroY = 4.1;
                heroFacing = FacingDirection.NE;
                heroState = ActionState.IDLE;

                sisterVisible = false;
                bossVisible = false;
                bossOpacity = 0.0;
                riftIntensity = 0.0;

                cameraFocusX = heroX;
                cameraFocusY = heroY;
                cameraZoom = lerp(1.52, 1.68, t);
                cameraShake = 0.0;
                fadeToBlackAlpha = smoothstep(0.58, 1.0, t);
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
