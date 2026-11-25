package com.whatremain.kernel.event;

/**
 * Immutable domain fact emitted when something meaningful occurred during simulation.
 * Consumed both by intra-domain subscribers and outbound presentation adapters (SFX, VFX, combat log).
 */
public interface GameEvent {
}
