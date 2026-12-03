package com.clarkcounty.ccupdates.npc;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;

/** Persisted NPC placement and provider. */
public record NpcLocation(String world, double x, double y, double z, float yaw, float pitch, String provider) {
    public Location toLocation() {
        World w = Bukkit.getWorld(world);
        return w == null ? null : new Location(w, x, y, z, yaw, pitch);
    }
    public static NpcLocation of(Location l, String provider) {
        return new NpcLocation(l.getWorld().getName(), l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch(), provider);
    }
}
