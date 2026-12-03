package com.clarkcounty.ccupdates.cmd;

import com.clarkcounty.ccupdates.CCUpdatesPlugin;
import com.clarkcounty.ccupdates.Text;
import com.clarkcounty.ccupdates.api.ReleaseResult;
import com.clarkcounty.ccupdates.core.Access;
import com.clarkcounty.ccupdates.core.UpdateEntry;
import org.bukkit.command.*;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.stream.Collectors;

/** /updates and /changelog. */
public final class UpdatesCommand implements CommandExecutor, TabCompleter {
    private static final List<String> OWNER_SUBS = List.of("admin", "setup", "list", "verify", "publish", "hide", "show", "remove", "reload", "help");
    private final CCUpdatesPlugin plugin;

    public UpdatesCommand(CCUpdatesPlugin plugin) { this.plugin = plugin; }

    private void msg(CommandSender s, String text) { s.sendMessage(Text.color(plugin.getConfig().getString("messages.prefix", "") + text)); }
    private void deny(CommandSender s) { s.sendMessage(Text.color(plugin.getConfig().getString("messages.no-permission", "&cNo permission."))); }

    @Override
    public boolean onCommand(CommandSender s, Command cmd, String label, String[] a) {
        boolean console = !(s instanceof Player);
        if (cmd.getName().equalsIgnoreCase("changelog") || a.length == 0) { read(s); return true; }
        String sub = a[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "reload" -> {
                if (!plugin.canReload(s)) { deny(s); return true; }
                msg(s, plugin.getConfig().getString("messages.reloaded", "&aReloaded: {result}").replace("{result}", plugin.reloadAll()));
            }
            case "admin" -> {
                if (console) { msg(s, "&cThe admin GUI is in-game only. Use /updates list from console."); return true; }
                if (!plugin.isOwner(s)) { deny(s); return true; }
                plugin.gui().openList((Player) s, 0);
            }
            case "setup" -> {
                if (console) { msg(s, plugin.getConfig().getString("messages.players-only", "&cPlayers only.")); return true; }
                if (!plugin.isOwner(s)) { deny(s); return true; }
                if (a.length > 1 && a[1].equalsIgnoreCase("remove")) { plugin.npc().remove(true); msg(s, "&7Updates NPC removed."); }
                else plugin.npc().place((Player) s);
            }
            case "list" -> {
                if (!plugin.isOwner(s)) { deny(s); return true; }
                for (UpdateEntry u : plugin.store().sorted(true))
                    s.sendMessage(Text.color("&6" + u.id + " &8| &5" + u.status + (u.verified ? " &a✔" : " &c✘") + (u.hidden ? " &7(hidden)" : "") + " &8| &7" + Text.strip(u.title)));
            }
            case "verify", "publish", "hide", "show", "remove" -> ownerAction(s, sub, a);
            case "help" -> help(s);
            default -> help(s);
        }
        return true;
    }

    private void read(CommandSender s) {
        if (!(s instanceof Player p)) {
            msg(s, "&7Updates (newest first):");
            for (UpdateEntry u : plugin.store().sorted(false))
                s.sendMessage(Text.color("&6" + (u.date == null ? "TBA" : u.date.toString()) + " &8» &5" + Text.strip(u.title) + " &7[" + u.status.display() + "]"));
            return;
        }
        if (!Access.canUse(p::hasPermission)) { deny(s); return; }
        plugin.book().open(p);
    }

    private void ownerAction(CommandSender s, String sub, String[] a) {
        if (!plugin.isOwner(s)) { deny(s); return; }
        if (a.length < 2) { msg(s, "&cUsage: /updates " + sub + " <id>"); return; }
        String id = a[1];
        boolean ok = true;
        switch (sub) {
            case "verify" -> {
                String note = a.length > 2 ? String.join(" ", Arrays.copyOfRange(a, 2, a.length)) : "verified live by owner";
                ok = plugin.store().verify(id, s instanceof Player p ? "owner:" + p.getName() : "console", note);
            }
            case "publish" -> {
                ReleaseResult r = plugin.store().publish(id);
                if (r == ReleaseResult.NOT_VERIFIED) { msg(s, "&cNot verified live. Run /updates verify " + id + " after confirming deployment."); return; }
                ok = r != ReleaseResult.NOT_FOUND;
            }
            case "hide" -> ok = plugin.store().setHidden(id, true);
            case "show" -> ok = plugin.store().setHidden(id, false);
            case "remove" -> { plugin.store().remove(id); }
            default -> { }
        }
        if (!ok) { msg(s, "&cNo such update: " + id); return; }
        plugin.changed();
        msg(s, "&a" + sub + " done for " + id + ".");
    }

    private void help(CommandSender s) {
        msg(s, "&6/updates &7- read the updates book (also /changelog)");
        if (plugin.canReload(s)) msg(s, "&6/updates reload &7- reload text and config, no restart");
        if (plugin.isOwner(s)) {
            msg(s, "&6/updates admin &7- admin GUI   &6/updates setup [remove] &7- place the NPC at your location");
            msg(s, "&6/updates list|verify|publish|hide|show|remove <id>");
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command c, String alias, String[] a) {
        if (c.getName().equalsIgnoreCase("changelog")) return List.of();
        if (a.length == 1) {
            List<String> subs = new ArrayList<>();
            for (String x : OWNER_SUBS) {
                boolean allowed = x.equals("reload") ? plugin.canReload(s) : x.equals("help") || plugin.isOwner(s);
                if (allowed) subs.add(x);
            }
            return subs.stream().filter(x -> x.startsWith(a[0].toLowerCase(Locale.ROOT))).collect(Collectors.toList());
        }
        if (a.length == 2 && plugin.isOwner(s)) {
            if (a[0].equalsIgnoreCase("setup")) return List.of("remove");
            if (List.of("verify", "publish", "hide", "show", "remove").contains(a[0].toLowerCase(Locale.ROOT)))
                return plugin.store().sorted(true).stream().map(u -> u.id).filter(x -> x.startsWith(a[1].toLowerCase(Locale.ROOT))).collect(Collectors.toList());
        }
        return List.of();
    }
}
