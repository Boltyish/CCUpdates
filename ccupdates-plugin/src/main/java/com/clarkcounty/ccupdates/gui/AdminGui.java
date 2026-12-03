package com.clarkcounty.ccupdates.gui;

import com.clarkcounty.ccupdates.CCUpdatesPlugin;
import com.clarkcounty.ccupdates.Text;
import com.clarkcounty.ccupdates.api.ReleaseResult;
import com.clarkcounty.ccupdates.api.UpdateStatus;
import com.clarkcounty.ccupdates.core.UpdateEntry;
import com.clarkcounty.ccupdates.core.UpdateStore;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/** Owner-only inventory GUI: list, add, edit, hide and publish entries. Re-checks ownership on every click. */
public final class AdminGui implements Listener {
    private static final int PAGE = 45;
    private final CCUpdatesPlugin plugin;
    private final PromptManager prompts;

    public AdminGui(CCUpdatesPlugin plugin, PromptManager prompts) { this.plugin = plugin; this.prompts = prompts; }

    private static final class Holder implements InventoryHolder {
        final String view; final int page; final String id; Inventory inv;
        Holder(String view, int page, String id) { this.view = view; this.page = page; this.id = id; }
        @Override public Inventory getInventory() { return inv; }
    }

    private static ItemStack item(Material m, String name, String... lore) {
        ItemStack i = new ItemStack(m);
        ItemMeta meta = i.getItemMeta();
        meta.setDisplayName(Text.color(name));
        List<String> l = new ArrayList<>();
        for (String s : lore) l.add(Text.color(s));
        meta.setLore(l);
        i.setItemMeta(meta);
        return i;
    }

    public void openList(Player p, int page) {
        if (!plugin.isOwner(p)) return;
        List<UpdateEntry> all = plugin.store().sorted(true);
        int pages = Math.max(1, (all.size() + PAGE - 1) / PAGE);
        page = Math.max(0, Math.min(page, pages - 1));
        Holder h = new Holder("list", page, null);
        Inventory inv = Bukkit.createInventory(h, 54, Text.color("&5&lCCUpdates &6Admin &8(" + (page + 1) + "/" + pages + ")"));
        h.inv = inv;
        for (int i = 0; i < PAGE && page * PAGE + i < all.size(); i++) {
            UpdateEntry u = all.get(page * PAGE + i);
            Material m = u.hidden ? Material.LIGHT_GRAY_DYE : switch (u.status) {
                case RELEASED -> Material.GOLD_INGOT; case IN_DEVELOPMENT -> Material.PURPLE_DYE; case COMING_SOON -> Material.PAPER; };
            inv.setItem(i, item(m, (u.hidden ? "&7[hidden] " : "&6") + Text.strip(u.title),
                    "&5" + u.status.display() + (u.verified ? " &a(verified)" : " &c(unverified)"),
                    "&7id: " + u.id, "&7date: " + (u.date == null ? "none" : u.date), "", "&eClick to edit"));
        }
        inv.setItem(45, item(Material.ARROW, "&7Previous page"));
        inv.setItem(47, item(Material.REDSTONE, "&6Reload from disk"));
        inv.setItem(49, item(Material.NETHER_STAR, "&6&lAdd update", "&7Create a new entry (In Development)"));
        inv.setItem(51, item(Material.BARRIER, "&cClose"));
        inv.setItem(53, item(Material.ARROW, "&7Next page"));
        p.openInventory(inv);
    }

    public void openEdit(Player p, String id) {
        if (!plugin.isOwner(p)) return;
        UpdateEntry u = plugin.store().get(id).orElse(null);
        if (u == null) { openList(p, 0); return; }
        Holder h = new Holder("edit", 0, u.id);
        Inventory inv = Bukkit.createInventory(h, 27, Text.color("&5Edit &6" + Text.strip(u.title)));
        h.inv = inv;
        inv.setItem(4, item(Material.BOOK, "&6" + Text.strip(u.title), "&5" + u.status.display() + (u.verified ? " &a(verified)" : " &c(unverified)"),
                "&7id: " + u.id, "&7version: " + (u.version == null ? "none" : u.version), "&7date: " + (u.date == null ? "none" : u.date),
                "&7lines: " + u.description.size()));
        inv.setItem(10, item(Material.NAME_TAG, "&6Title", "&7Click, then type the new title"));
        inv.setItem(11, item(Material.WRITABLE_BOOK, "&6Description", "&7Click, then type lines (colour codes ok).", "&7Type &fdone&7 to finish, &fclear&7 to reset."));
        inv.setItem(12, item(Material.PAPER, "&6Version", "&7Click, then type a version or &fnone"));
        inv.setItem(13, item(Material.CLOCK, "&6Date", "&7Click, then type YYYY-MM-DD or &fnone"));
        inv.setItem(14, item(Material.COMPARATOR, "&6Status: &5" + u.status.display(), "&7Click to cycle", "&7In Development / Coming Soon.", "&7Use Publish to release."));
        inv.setItem(15, item(u.hidden ? Material.ENDER_EYE : Material.ENDER_PEARL, u.hidden ? "&aShow in book" : "&7Hide from book"));
        inv.setItem(16, item(Material.EMERALD, u.verified ? "&aVerified live" : "&aMark verified", u.verified ? "&7Already attested." : "&7Attest this update is live", "&7on the server (required to publish)."));
        inv.setItem(22, item(Material.GOLD_BLOCK, "&6&lPublish", u.isLive() ? "&7Already released." : "&7Release it (needs verification)", "&7and announce to players."));
        inv.setItem(18, item(Material.ARROW, "&7Back"));
        inv.setItem(26, item(Material.TNT, "&cRemove permanently", "&7Shift-click. Plugins cannot re-add it."));
        p.openInventory(inv);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof Holder h)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p) || e.getClickedInventory() != e.getInventory()) return;
        if (!plugin.isOwner(p)) { p.closeInventory(); return; }
        int slot = e.getRawSlot();
        if (h.view.equals("list")) listClick(p, h, slot);
        else editClick(p, h, slot, e.isShiftClick());
    }

    @EventHandler public void onDrag(InventoryDragEvent e) { if (e.getInventory().getHolder() instanceof Holder) e.setCancelled(true); }

    private void listClick(Player p, Holder h, int slot) {
        List<UpdateEntry> all = plugin.store().sorted(true);
        if (slot >= 0 && slot < PAGE) {
            int i = h.page * PAGE + slot;
            if (i < all.size()) openEdit(p, all.get(i).id);
        } else if (slot == 45) openList(p, h.page - 1);
        else if (slot == 53) openList(p, h.page + 1);
        else if (slot == 47) { p.sendMessage(Text.color("&aReloaded: " + plugin.reloadAll())); openList(p, h.page); }
        else if (slot == 51) p.closeInventory();
        else if (slot == 49) addFlow(p);
    }

    private void addFlow(Player p) {
        prompts.ask(p, "New update id (lowercase letters, digits, - or _, e.g. frostfall-launch):", rawId -> {
            String id = UpdateStore.normalizeId(rawId);
            if (!UpdateStore.validId(id)) { p.sendMessage(Text.color("&cInvalid id.")); return; }
            if (plugin.store().get(id).isPresent()) { p.sendMessage(Text.color("&cThat id already exists.")); return; }
            if (plugin.store().wasRemoved(id)) { p.sendMessage(Text.color("&cThat id was removed; pick another.")); return; }
            prompts.ask(p, "Title for '" + id + "' (max 60 chars):", title -> {
                if (title.isBlank() || title.length() > 60) { p.sendMessage(Text.color("&cTitle must be 1-60 characters.")); return; }
                if (plugin.store().sorted(true).stream().anyMatch(u -> u.title.equalsIgnoreCase(title.trim()) && LocalDate.now().equals(u.date))) {
                    p.sendMessage(Text.color("&cAn entry with this title and date already exists.")); return;
                }
                plugin.store().ownerUpsert(id, title, null, LocalDate.now(), null, UpdateStatus.IN_DEVELOPMENT, new ArrayList<>());
                plugin.changed();
                openEdit(p, id);
            });
        });
    }

    private void editClick(Player p, Holder h, int slot, boolean shift) {
        String id = h.id;
        UpdateStore st = plugin.store();
        UpdateEntry u = st.get(id).orElse(null);
        if (u == null) { openList(p, 0); return; }
        switch (slot) {
            case 18 -> openList(p, 0);
            case 10 -> prompts.ask(p, "New title:", t -> {
                if (t.isBlank() || t.length() > 60) { p.sendMessage(Text.color("&cTitle must be 1-60 characters.")); return; }
                st.ownerEdit(id, e -> e.title = t.trim()); plugin.changed(); openEdit(p, id); });
            case 11 -> descriptionPrompt(p, id, new ArrayList<>(), true);
            case 12 -> prompts.ask(p, "Version (or none):", t -> {
                st.ownerEdit(id, e -> e.version = t.equalsIgnoreCase("none") || t.isBlank() ? null : t.trim()); plugin.changed(); openEdit(p, id); });
            case 13 -> prompts.ask(p, "Date YYYY-MM-DD (or none):", t -> {
                try { LocalDate d = t.equalsIgnoreCase("none") ? null : LocalDate.parse(t.trim()); st.ownerEdit(id, e -> e.date = d); plugin.changed(); }
                catch (Exception ex) { p.sendMessage(Text.color("&cUse YYYY-MM-DD.")); }
                openEdit(p, id); });
            case 14 -> {
                if (u.status == UpdateStatus.RELEASED) { p.sendMessage(Text.color("&7Released entries keep their status. Hide or edit instead.")); return; }
                UpdateStatus next = u.status == UpdateStatus.IN_DEVELOPMENT ? UpdateStatus.COMING_SOON : UpdateStatus.IN_DEVELOPMENT;
                st.ownerEdit(id, e -> e.status = next); plugin.changed(); openEdit(p, id);
            }
            case 15 -> { st.setHidden(id, !u.hidden); plugin.changed(); openEdit(p, id); }
            case 16 -> { st.verify(id, "owner:" + p.getName(), "verified live in-game"); plugin.changed(); openEdit(p, id); }
            case 22 -> {
                ReleaseResult r = st.publish(id);
                switch (r) {
                    case NOT_VERIFIED -> p.sendMessage(Text.color("&cNot verified live yet. Click &aMark verified&c once it is deployed and working."));
                    case ALREADY_RELEASED -> p.sendMessage(Text.color("&7Already released."));
                    default -> { p.sendMessage(Text.color("&aPublished.")); plugin.changed(); }
                }
                openEdit(p, id);
            }
            case 26 -> {
                if (!shift) { p.sendMessage(Text.color("&cShift-click to confirm removal.")); return; }
                st.remove(id); plugin.changed(); openList(p, 0);
            }
            default -> { }
        }
    }

    private void descriptionPrompt(Player p, String id, List<String> lines, boolean first) {
        prompts.ask(p, first ? "Description: type a line (& colour codes ok). Repeat for more lines; 'done' to save, 'clear' to empty it."
                : "Line " + (lines.size() + 1) + ": (or 'done' / 'clear')", t -> {
            if (t.equalsIgnoreCase("done")) { plugin.store().ownerEdit(id, e -> e.description = new ArrayList<>(lines)); plugin.changed(); openEdit(p, id); return; }
            if (t.equalsIgnoreCase("clear")) { lines.clear(); plugin.store().ownerEdit(id, e -> e.description = new ArrayList<>()); plugin.changed(); openEdit(p, id); return; }
            lines.add(t);
            descriptionPrompt(p, id, lines, false);
        });
    }
}
