package com.clarkcounty.ccupdates;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.UUID;

/** Per-player "last read" marker (epoch millis of the newest published update they have seen). */
public final class SeenStore {
    private final File file;
    private final YamlConfiguration yml;
    private boolean dirty;

    public SeenStore(File file, long now) {
        this.file = file;
        this.yml = file.exists() ? YamlConfiguration.loadConfiguration(file) : new YamlConfiguration();
        if (!yml.contains("baseline")) { yml.set("baseline", now); dirty = true; }
    }

    public synchronized long seen(UUID id) { return yml.getLong("players." + id, yml.getLong("baseline")); }

    public synchronized void markSeen(UUID id, long upTo) {
        if (upTo > yml.getLong("players." + id, 0)) { yml.set("players." + id, upTo); dirty = true; }
    }

    public synchronized void flush() {
        if (!dirty) return;
        try { file.getParentFile().mkdirs(); yml.save(file); dirty = false; } catch (IOException ignored) { }
    }
}
