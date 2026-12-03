package com.clarkcounty.ccupdates.npc;

import com.clarkcounty.ccupdates.CCUpdatesPlugin;
import com.clarkcounty.ccupdates.Text;
import com.clarkcounty.ccupdates.api.UpdateStatus;
import com.clarkcounty.ccupdates.core.UpdateEntry;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.persistence.PersistentDataType;

import java.io.File;
import java.io.IOException;
import java.util.*;

/**
 * Places the right-clickable updates NPC (ZNPCsPlus when it demonstrably works, otherwise a native,
 * non-persistent villager) and maintains the "new update" hologram above it.
 */
public final class NpcManager {
    private final CCUpdatesPlugin plugin;
    private final File file;
    private final NamespacedKey tag;
    private NpcLocation placed;
    private UUID villager;
    private final List<UUID> holoStands = new ArrayList<>();

    public NpcManager(CCUpdatesPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "npc.yml");
        this.tag = new NamespacedKey(plugin, "npc");
        load();
    }

    public NamespacedKey tagKey() { return tag; }
    public NpcLocation placed() { return placed; }

    private void load() {
        if (!file.exists()) return;
        ConfigurationSection s = YamlConfiguration.loadConfiguration(file);
        if (!s.contains("world")) return;
        placed = new NpcLocation(s.getString("world"), s.getDouble("x"), s.getDouble("y"), s.getDouble("z"),
                (float) s.getDouble("yaw"), (float) s.getDouble("pitch"), s.getString("provider", "native"));
    }

    private void persist() {
        YamlConfiguration y = new YamlConfiguration();
        if (placed != null) {
            y.set("world", placed.world()); y.set("x", placed.x()); y.set("y", placed.y()); y.set("z", placed.z());
            y.set("yaw", placed.yaw()); y.set("pitch", placed.pitch()); y.set("provider", placed.provider());
        }
        try { plugin.getDataFolder().mkdirs(); y.save(file); } catch (IOException e) { plugin.getLogger().warning("Cannot save npc.yml: " + e.getMessage()); }
    }

    // ------------------------------------------------------------------ setup

    private boolean znpcsUsable() {
        org.bukkit.plugin.Plugin z = Bukkit.getPluginManager().getPlugin("ZNPCsPlus");
        return z != null && z.isEnabled();
    }

    /** Owner command: place the NPC at the player's location. Reports progress to the player. */
    public void place(Player owner) {
        remove(false);
        Location loc = owner.getLocation().clone();
        String configured = plugin.getConfig().getString("npc.provider", "auto");
        NpcProviderPolicy.Choice first = NpcProviderPolicy.initialChoice(configured, znpcsUsable());
        if (first == NpcProviderPolicy.Choice.NATIVE) {
            if (configured.equalsIgnoreCase("znpcsplus")) owner.sendMessage(Text.color("&cZNPCsPlus is not enabled; using a native villager instead."));
            placeNative(owner, loc);
            return;
        }
        String id = plugin.getConfig().getString("npc.id", "ccupdates");
        ConfigurationSection z = plugin.getConfig().getConfigurationSection("npc.znpcsplus");
        String create = NpcProviderPolicy.render(z == null ? "npc create {id} villager" : z.getString("create", "npc create {id} villager"), id);
        List<String> configure = NpcProviderPolicy.render(z == null ? List.of() : z.getStringList("configure"), id);
        String delete = NpcProviderPolicy.render(z == null ? "npc delete {id}" : z.getString("delete", "npc delete {id}"), id);
        int delay = z == null ? 40 : Math.max(10, z.getInt("verify-delay-ticks", 40));
        owner.sendMessage(Text.color("&7Placing the ZNPCsPlus NPC at your location..."));
        // best effort: remove a stale NPC with the same id before creating
        owner.performCommand(delete);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            boolean ok = owner.performCommand(create);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (ok) for (String cmd : configure) owner.performCommand(cmd);
                Bukkit.getScheduler().runTaskLater(plugin, () -> finishZnpcs(owner, loc, id, delete, ok), delay);
            }, 10L);
        }, 10L);
    }

    private void finishZnpcs(Player owner, Location loc, String id, String delete, boolean commandAccepted) {
        NpcProviderPolicy.Verification v = commandAccepted ? ZnpcsProbe.verify(id) : NpcProviderPolicy.Verification.ABSENT;
        if (NpcProviderPolicy.afterVerification(v) == NpcProviderPolicy.Choice.ZNPCSPLUS) {
            placed = NpcLocation.of(loc, "znpcsplus");
            persist();
            refresh();
            owner.sendMessage(Text.color("&aUpdates NPC placed via ZNPCsPlus (id '" + id + "'). Right-click it to test."));
        } else {
            plugin.getLogger().warning("ZNPCsPlus NPC '" + id + "' could not be verified (" + v + "); falling back to native villager.");
            owner.performCommand(delete);
            owner.sendMessage(Text.color("&eZNPCsPlus did not confirm the NPC (" + v + "). Using a native villager instead."));
            placeNative(owner, loc);
        }
    }

    private void placeNative(Player owner, Location loc) {
        placed = NpcLocation.of(loc, "native");
        persist();
        refresh();
        owner.sendMessage(Text.color("&aUpdates NPC placed (native villager). Right-click it to read the updates."));
    }

    public void remove(boolean forget) {
        clearEntities();
        if (placed != null && placed.provider().equals("znpcsplus")) {
            ConfigurationSection z = plugin.getConfig().getConfigurationSection("npc.znpcsplus");
            String id = plugin.getConfig().getString("npc.id", "ccupdates");
            String del = NpcProviderPolicy.render(z == null ? "npc delete {id}" : z.getString("delete", "npc delete {id}"), id);
            if (forget) Bukkit.dispatchCommand(Bukkit.getConsoleSender(), del);
        }
        if (forget) { placed = null; persist(); }
    }

    // ------------------------------------------------------------------ maintenance

    /** Ensure the villager (if native) and hologram exist; cheap, called periodically and on changes. */
    public void refresh() {
        if (placed == null) { clearEntities(); return; }
        Location loc = placed.toLocation();
        if (loc == null || !loc.getWorld().isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) return;
        if (placed.provider().equals("native")) ensureVillager(loc);
        ensureHologram(loc);
    }

    private void ensureVillager(Location loc) {
        Entity e = villager == null ? null : Bukkit.getEntity(villager);
        if (e != null && e.isValid()) return;
        Villager v = loc.getWorld().spawn(loc, Villager.class, vv -> {
            vv.setAI(false);
            vv.setProfession(Villager.Profession.LIBRARIAN);
            vv.setInvulnerable(true);
            vv.setSilent(true);
            vv.setCollidable(false);
            vv.setPersistent(false);
            vv.setRemoveWhenFarAway(false);
            vv.setCustomName(Text.color(plugin.getConfig().getString("npc.display-name", "&5&lServer Updates")));
            vv.setCustomNameVisible(true);
            vv.getPersistentDataContainer().set(tag, PersistentDataType.BYTE, (byte) 1);
        });
        villager = v.getUniqueId();
    }

    public boolean isUpdatesNpc(Entity e) {
        return e instanceof Villager && e.getPersistentDataContainer().has(tag, PersistentDataType.BYTE);
    }

    List<String> hologramLines() {
        if (!plugin.getConfig().getBoolean("hologram.enabled", true)) return List.of();
        long hours = plugin.getConfig().getLong("hologram.new-update-hours", 48);
        Optional<UpdateEntry> latest = plugin.store().latestPublished();
        boolean fresh = latest.isPresent() && System.currentTimeMillis() - latest.get().publishedAt < hours * 3_600_000L;
        List<String> lines = new ArrayList<>();
        for (String l : plugin.getConfig().getStringList(fresh ? "hologram.new-lines" : "hologram.idle-lines")) {
            UpdateEntry u = latest.orElse(null);
            lines.add(Text.color(l.replace("{title}", u == null ? "" : Text.strip(u.title))
                    .replace("{version}", u == null || u.version == null ? "" : u.version)));
        }
        return lines;
    }

    private void ensureHologram(Location base) {
        List<String> lines = hologramLines();
        boolean intact = holoStands.size() == lines.size();
        for (UUID id : holoStands) { Entity e = Bukkit.getEntity(id); if (e == null || !e.isValid()) intact = false; }
        if (!intact) {
            removeHolo();
            double y = base.getY() + 2.05 + 0.27 * (lines.size() - 1);
            for (String line : lines) {
                Location l = new Location(base.getWorld(), base.getX(), y, base.getZ());
                ArmorStand a = base.getWorld().spawn(l, ArmorStand.class, s -> {
                    s.setVisible(false); s.setGravity(false); s.setMarker(true); s.setInvulnerable(true);
                    s.setPersistent(false); s.setCustomNameVisible(true); s.setCustomName(line);
                    s.getPersistentDataContainer().set(tag, PersistentDataType.BYTE, (byte) 1);
                });
                holoStands.add(a.getUniqueId());
                y -= 0.27;
            }
            return;
        }
        for (int i = 0; i < lines.size(); i++) {
            Entity e = Bukkit.getEntity(holoStands.get(i));
            if (e != null && !lines.get(i).equals(e.getCustomName())) e.setCustomName(lines.get(i));
        }
    }

    private void removeHolo() {
        for (UUID id : holoStands) { Entity e = Bukkit.getEntity(id); if (e != null) e.remove(); }
        holoStands.clear();
    }

    private void clearEntities() {
        removeHolo();
        if (villager != null) { Entity e = Bukkit.getEntity(villager); if (e != null) e.remove(); villager = null; }
    }

    public void shutdown() { clearEntities(); }
}
