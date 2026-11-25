package com.whatremain.javafx.iso;

/**
 * Pure-math 2D isometric camera maintaining focus point (camX, camY) in projected isometric pixels,
 * zoom factor, and current viewport dimensions. Free of JavaFX toolkit dependencies.
 */
public final class Camera2D {

    public static final double MIN_ZOOM = 0.5;
    public static final double MAX_ZOOM = 2.5;
    public static final double DEFAULT_ZOOM = 1.0;

    private double camX;
    private double camY;
    private double zoom;
    private double viewportWidth;
    private double viewportHeight;
    private boolean followTarget = true;

    public Camera2D(double viewportWidth, double viewportHeight) {
        this(0.0, 0.0, DEFAULT_ZOOM, viewportWidth, viewportHeight);
    }

    public Camera2D(double camX, double camY, double zoom, double viewportWidth, double viewportHeight) {
        this.camX = camX;
        this.camY = camY;
        this.zoom = clampZoom(zoom);
        this.viewportWidth = Math.max(1.0, viewportWidth);
        this.viewportHeight = Math.max(1.0, viewportHeight);
    }

    public double getCamX() {
        return camX;
    }

    public double getCamY() {
        return camY;
    }

    public void setPosition(double camX, double camY) {
        this.camX = camX;
        this.camY = camY;
    }

    public double getZoom() {
        return zoom;
    }

    public void setZoom(double zoom) {
        this.zoom = clampZoom(zoom);
    }

    public double getViewportWidth() {
        return viewportWidth;
    }

    public double getViewportHeight() {
        return viewportHeight;
    }

    public void setViewportSize(double viewportWidth, double viewportHeight) {
        this.viewportWidth = Math.max(1.0, viewportWidth);
        this.viewportHeight = Math.max(1.0, viewportHeight);
    }

    public boolean isFollowTarget() {
        return followTarget;
    }

    public void setFollowTarget(boolean followTarget) {
        this.followTarget = followTarget;
    }

    /**
     * Immediately centers the camera on the projected isometric coordinates of (worldX, worldY, worldZ).
     */
    public void centerOnWorld(double worldX, double worldY, double worldZ) {
        ScreenPoint iso = IsometricProjection.worldToIso(worldX, worldY, worldZ);
        this.camX = iso.x();
        this.camY = iso.y();
    }

    /**
     * Smoothly interpolates the camera toward (worldX, worldY, worldZ) when followTarget is active.
     */
    public void smoothFollowWorld(double worldX, double worldY, double worldZ, double lerpAlpha) {
        if (!followTarget) {
            return;
        }
        double t = Math.max(0.0, Math.min(1.0, lerpAlpha));
        ScreenPoint targetIso = IsometricProjection.worldToIso(worldX, worldY, worldZ);
        this.camX += (targetIso.x() - this.camX) * t;
        this.camY += (targetIso.y() - this.camY) * t;
    }

    /**
     * Pans the camera according to a drag delta in screen pixels.
     */
    public void panByScreenDelta(double deltaScreenX, double deltaScreenY) {
        this.camX -= deltaScreenX / this.zoom;
        this.camY -= deltaScreenY / this.zoom;
    }

    /**
     * Adjusts zoom around a specific screen coordinate (e.g., mouse cursor) so the underlying
     * world/isometric point remains anchored under that screen pixel.
     */
    public void zoomAtScreenPoint(double zoomMultiplier, double screenX, double screenY) {
        ScreenPoint isoUnderCursor = IsometricProjection.screenToIso(screenX, screenY, this);
        double newZoom = clampZoom(this.zoom * zoomMultiplier);
        this.zoom = newZoom;
        this.camX = isoUnderCursor.x() - (screenX - this.viewportWidth * 0.5) / newZoom;
        this.camY = isoUnderCursor.y() - (screenY - this.viewportHeight * 0.5) / newZoom;
    }

    private static double clampZoom(double value) {
        if (Double.isNaN(value) || Double.isInfinite(value)) {
            return DEFAULT_ZOOM;
        }
        return Math.max(MIN_ZOOM, Math.min(MAX_ZOOM, value));
    }
}
