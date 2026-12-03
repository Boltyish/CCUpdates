package com.clarkcounty.ccupdates.npc;

import java.util.List;

/**
 * Pure decision logic for NPC placement, separated from Bukkit so compatibility rules are testable.
 */
public final class NpcProviderPolicy {
    public enum Choice { ZNPCSPLUS, NATIVE }
    public enum Verification { PRESENT, ABSENT, UNKNOWN }

    private NpcProviderPolicy() { }

    /** What to try first. {@code configured}: auto | znpcsplus | native. */
    public static Choice initialChoice(String configured, boolean znpcsInstalledAndEnabled) {
        String c = configured == null ? "auto" : configured.trim().toLowerCase();
        if (c.equals("native")) return Choice.NATIVE;
        return znpcsInstalledAndEnabled ? Choice.ZNPCSPLUS : Choice.NATIVE;
    }

    /** After the ZNPCsPlus commands ran: keep only a verified NPC, otherwise roll back to the native villager. */
    public static Choice afterVerification(Verification v) {
        return v == Verification.PRESENT ? Choice.ZNPCSPLUS : Choice.NATIVE;
    }

    /** Replaces {id} in a command template; strips a leading slash. */
    public static String render(String template, String id) {
        String t = template.replace("{id}", id).trim();
        return t.startsWith("/") ? t.substring(1) : t;
    }

    public static List<String> render(List<String> templates, String id) {
        return templates.stream().map(t -> render(t, id)).filter(s -> !s.isBlank()).toList();
    }
}
