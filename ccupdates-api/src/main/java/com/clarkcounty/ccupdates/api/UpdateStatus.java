package com.clarkcounty.ccupdates.api;

/** Lifecycle of a changelog entry. Only {@link #RELEASED} entries are announced as live. */
public enum UpdateStatus {
    RELEASED("Released"),
    IN_DEVELOPMENT("In Development"),
    COMING_SOON("Coming Soon");

    private final String display;

    UpdateStatus(String display) { this.display = display; }

    public String display() { return display; }

    /** Lenient parser: "in development", "in-development" and "IN_DEVELOPMENT" all match. */
    public static UpdateStatus parse(String raw) {
        if (raw == null) return null;
        String n = raw.trim().toUpperCase(java.util.Locale.ROOT).replace('-', '_').replace(' ', '_');
        for (UpdateStatus s : values()) if (s.name().equals(n)) return s;
        return null;
    }
}
