package com.whatremain.javafx.input.binding;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Properties;

/**
 * Persistent UTF-8 {@code .properties} store for {@link ControlBindingsProfile}
 * (defaults to {@code ./config/controls.properties}, overridable via {@code -Dwhatremain.controls.file} or constructor).
 */
public final class ControlBindingsStore {

    public static final String CONTROLS_FILE_PROPERTY = "whatremain.controls.file";

    private final Path configFile;

    public ControlBindingsStore() {
        this(defaultConfigPath());
    }

    public ControlBindingsStore(Path configFile) {
        this.configFile = Objects.requireNonNull(configFile, "configFile");
    }

    public static Path defaultConfigPath() {
        String configured = System.getProperty(CONTROLS_FILE_PROPERTY);
        if (configured != null && !configured.isBlank()) {
            return Path.of(configured.trim());
        }
        return Path.of("config", "controls.properties");
    }

    public Path getConfigFile() {
        return configFile;
    }

    public boolean exists() {
        return Files.isRegularFile(configFile);
    }

    public ControlBindingsProfile loadOrDefault() {
        ControlBindingsProfile profile = ControlBindingsProfile.createDefault();
        if (!Files.isRegularFile(configFile)) {
            return profile;
        }

        Properties props = new Properties();
        try (Reader reader = Files.newBufferedReader(configFile, StandardCharsets.UTF_8)) {
            props.load(reader);
        } catch (IOException ignored) {
            return profile;
        }

        // Apply stored bindings cleanly; resolve swaps if pairs were swapped compared to defaults
        for (ControlAction action : ControlAction.values()) {
            String keyProp = props.getProperty("action." + action.name() + ".key");
            if (keyProp != null && !keyProp.isBlank()) {
                profile.tryBindKey(action, keyProp)
                        .ifPresent(profile::resolveConflictBySwapping);
            }
            String padProp = props.getProperty("action." + action.name() + ".gamepad");
            if (padProp != null && !padProp.isBlank()) {
                try {
                    GamepadButton button = GamepadButton.valueOf(padProp.trim());
                    profile.tryBindGamepad(action, button)
                            .ifPresent(profile::resolveConflictBySwapping);
                } catch (IllegalArgumentException ignored) {
                    // Ignore unknown gamepad token and retain valid binding
                }
            }
        }
        return profile;
    }

    public void save(ControlBindingsProfile profile) throws IOException {
        Objects.requireNonNull(profile, "profile");
        Path parent = configFile.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        Properties props = new Properties();
        for (ControlAction action : ControlAction.values()) {
            ActionBinding binding = profile.get(action);
            props.setProperty("action." + action.name() + ".key", binding.primaryKey());
            props.setProperty("action." + action.name() + ".gamepad", binding.gamepadButton().name());
        }

        try (Writer writer = Files.newBufferedWriter(configFile, StandardCharsets.UTF_8)) {
            props.store(writer, "WhatRemain — Perfil persistente de controles (Teclado y Mando)");
        }
    }
}
