package com.clarkcounty.ccupdates;

import com.clarkcounty.ccupdates.core.Access;
import com.clarkcounty.ccupdates.core.UpdateEntry;
import net.md_5.bungee.api.chat.*;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.List;

/** Chat announcements for newly published updates and join notifications. */
public final class Announcer {
    private final CCUpdatesPlugin plugin;
    private long lastAnnounced;

    public Announcer(CCUpdatesPlugin plugin, long startMillis) {
        this.plugin = plugin;
        this.lastAnnounced = plugin.store().sorted(true).stream()
                .filter(u -> u.isLive() && u.publishedAt <= startMillis).mapToLong(u -> u.publishedAt).max().orElse(0L);
    }

    /** Announce every live, visible entry published since the last call (oldest first). */
    public void checkNew() {
        List<UpdateEntry> fresh = plugin.store().sorted(false).stream()
                .filter(u -> u.isLive() && u.publishedAt > lastAnnounced).sorted(java.util.Comparator.comparingLong(u -> u.publishedAt)).toList();
        for (UpdateEntry u : fresh) { lastAnnounced = Math.max(lastAnnounced, u.publishedAt); announce(u); }
    }

    private void announce(UpdateEntry u) {
        FileConfiguration c = plugin.getConfig();
        if (!c.getBoolean("announcement.enabled", true)) return;
        List<String> lines = c.getStringList("announcement.lines");
        String button = Text.color(c.getString("announcement.button", "&6&l[CLICK TO READ]"));
        Sound sound = null;
        try { String s = c.getString("announcement.sound", ""); if (s != null && !s.isBlank()) sound = Sound.valueOf(s.trim().toUpperCase()); }
        catch (IllegalArgumentException e) { plugin.getLogger().warning("announcement.sound is not a valid Sound; silent"); }
        float vol = (float) c.getDouble("announcement.sound-volume", 0.7);
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.hasPermission(Access.USE)) continue;
            for (String l : lines) p.sendMessage(fill(l, u));
            p.spigot().sendMessage(Text.clickable(button, "/updates", "&7Open the updates book"));
            if (sound != null) p.playSound(p.getLocation(), sound, vol, 1f);
        }
        plugin.getLogger().info("Announced update: " + u.id);
    }

    /** Join notification for players who have unread published updates. */
    public void notifyOnJoin(Player p) {
        FileConfiguration c = plugin.getConfig();
        if (!c.getBoolean("join-notification.enabled", true) || !p.isOnline() || !p.hasPermission(Access.USE)) return;
        long n = plugin.store().countPublishedAfter(plugin.seen().seen(p.getUniqueId()));
        if (n <= 0) return;
        String msg = Text.color(c.getString("join-notification.message", "")).replace("{count}", String.valueOf(n));
        BaseComponent[] head = TextComponent.fromLegacyText(msg);
        BaseComponent[] btn = Text.clickable(c.getString("join-notification.button", "&5&l[READ NOW]"), "/updates", "&7Open the updates book");
        BaseComponent[] all = new BaseComponent[head.length + btn.length];
        System.arraycopy(head, 0, all, 0, head.length);
        System.arraycopy(btn, 0, all, head.length, btn.length);
        p.spigot().sendMessage(all);
    }

    static String fill(String line, UpdateEntry u) {
        String summary = u.description.isEmpty() ? "" : Text.strip(u.description.get(0));
        if (summary.length() > 90) summary = summary.substring(0, 87) + "...";
        return Text.color(line.replace("{title}", Text.strip(u.title)).replace("{version}", u.version == null ? "" : u.version)
                .replace("{summary}", summary).replace("{date}", String.valueOf(u.date == null ? "" : u.date)));
    }
}
