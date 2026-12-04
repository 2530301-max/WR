package com.whatremain.javafx.ui.cutscene;

/**
 * Decoupled audio cue callback triggered by cutscene beats and skip events.
 * Allows plugging in JavaFX Media/AudioClip playback later without coupling the timeline model.
 */
@FunctionalInterface
public interface CutsceneAudioHook {

    CutsceneAudioHook NO_OP = cueId -> { };

    void playCue(String cueId);
}
