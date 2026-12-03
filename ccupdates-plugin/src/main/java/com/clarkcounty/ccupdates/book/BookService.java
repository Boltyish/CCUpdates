package com.clarkcounty.ccupdates.book;

import com.clarkcounty.ccupdates.CCUpdatesPlugin;
import com.clarkcounty.ccupdates.Text;
import com.clarkcounty.ccupdates.api.UpdateStatus;
import com.clarkcounty.ccupdates.core.UpdateEntry;
import net.md_5.bungee.api.chat.*;
import org.bukkit.Material;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BookMeta;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Builds and opens the virtual updates book. No item is ever placed in a player's inventory. */
public final class BookService {
    private static final String GOLD = "§6", PURPLE = "§5";
    private static final DateTimeFormatter SHORT = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH);
    private static final DateTimeFormatter LONG = DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH);

    private final CCUpdatesPlugin plugin;
    private List<BaseComponent[]> cache;
    private long cacheRevision = -1;

    public BookService(CCUpdatesPlugin plugin) { this.plugin = plugin; }

    public synchronized void invalidate() { cache = null; }

    /** Pure layout of the current visible entries (testable without a server). */
    public List<List<Line>> layout() {
        FileConfiguration c = plugin.getConfig();
        boolean dev = c.getBoolean("book.show-in-development", true), soon = c.getBoolean("book.show-coming-soon", true);
        String bodyColor = Text.color(c.getString("book.body-color", "&8"));
        List<BookPaginator.Item> items = new ArrayList<>();
        for (UpdateEntry u : plugin.store().sorted(false)) {
            UpdateStatus st = u.status;
            if ((st == UpdateStatus.IN_DEVELOPMENT && !dev) || (st == UpdateStatus.COMING_SOON && !soon)) continue;
            items.add(toItem(u, st));
        }
        // group order: Released first, then In Development, then Coming Soon (each newest-first)
        items.sort(java.util.Comparator.comparingInt(i -> groupRank(i.group())));
        String title = Text.color(c.getString("book.heading", "&6&lClark County SMP"));
        String sub = Text.color(c.getString("book.subheading", "&5&lNew Horizons"));
        BookPaginator pag = new BookPaginator(GOLD, PURPLE, bodyColor);
        List<List<Line>> pages = pag.paginate(title, items, "Contents", Math.min(100, c.getInt("book.max-pages", 100)));
        if (!pages.isEmpty() && !sub.isEmpty()) {
            List<Line> first = new ArrayList<>(pages.get(0));
            first.set(1, Line.of(sub));
            pages.set(0, first);
        }
        if (items.isEmpty()) {
            List<Line> only = new ArrayList<>();
            only.add(Line.of(title)); only.add(Line.of(sub)); only.add(Line.BLANK);
            only.add(Line.of(Text.color(c.getString("messages.empty", "&7No updates have been published yet."))));
            pages = new ArrayList<>(); pages.add(only);
        }
        return pages;
    }

    private static int groupRank(String g) { return g.contains("Released") ? 0 : g.contains("Development") ? 1 : 2; }

    private BookPaginator.Item toItem(UpdateEntry u, UpdateStatus st) {
        LocalDate now = LocalDate.now();
        String d = u.date == null ? "" : (u.date.getYear() == now.getYear() ? SHORT : LONG).format(u.date);
        String raw = (d.isEmpty() ? "" : GOLD + d + " ") + PURPLE + "» §0" + Text.strip(u.title);
        String label = ellipsize(raw);
        String group = st == UpdateStatus.RELEASED ? "Released" : st == UpdateStatus.IN_DEVELOPMENT ? "In Development" : "Coming Soon";
        List<String> header = new ArrayList<>();
        header.add(GOLD + "§l" + Text.strip(u.title));
        StringBuilder meta = new StringBuilder(PURPLE);
        if (u.date != null) {
            meta.append(LONG.format(u.date));
            if (u.endDate != null && !u.endDate.equals(u.date)) meta.append(" - ").append(u.endDate.getYear() == u.date.getYear() ? SHORT.format(u.endDate) : LONG.format(u.endDate));
        }
        if (u.version != null) meta.append(u.date != null ? "  • " : "").append(u.version.matches("(?i)v?\\d.*") && !u.version.toLowerCase(Locale.ROOT).startsWith("v") ? "v" : "").append(u.version);
        if (meta.length() > PURPLE.length()) header.add(meta.toString());
        header.add(statusBadge(u, st));
        header.add("");
        List<String> body = new ArrayList<>();
        for (String l : u.description) body.add(Text.color(l));
        return new BookPaginator.Item(label, group, header, body);
    }

    private static String statusBadge(UpdateEntry u, UpdateStatus st) {
        return switch (st) {
            case RELEASED -> GOLD + "§lReleased";
            case IN_DEVELOPMENT -> PURPLE + "§lIn Development";
            case COMING_SOON -> "§d§lComing Soon";
        };
    }

    private static String ellipsize(String s) {
        if (TextMetrics.width(s) <= TextMetrics.LINE_PX) return s;
        String cut = s;
        while (cut.length() > 4 && TextMetrics.width(cut + "..") > TextMetrics.LINE_PX) cut = cut.substring(0, cut.length() - 1);
        return cut + "..";
    }

    public synchronized List<BaseComponent[]> pages() {
        long rev = plugin.store().revision();
        if (cache != null && cacheRevision == rev) return cache;
        List<BaseComponent[]> out = new ArrayList<>();
        for (List<Line> page : layout()) out.add(render(page));
        cache = out; cacheRevision = rev;
        return out;
    }

    static BaseComponent[] render(List<Line> page) {
        List<BaseComponent> all = new ArrayList<>();
        for (int i = 0; i < page.size(); i++) {
            Line l = page.get(i);
            for (BaseComponent b : TextComponent.fromLegacyText(l.text())) {
                if (l.changePage() > 0) {
                    b.setClickEvent(new ClickEvent(ClickEvent.Action.CHANGE_PAGE, String.valueOf(l.changePage())));
                    if (l.hover() != null) b.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, TextComponent.fromLegacyText(l.hover())));
                }
                all.add(b);
            }
            if (i < page.size() - 1) all.add(new TextComponent("\n"));
        }
        return all.toArray(new BaseComponent[0]);
    }

    public void open(Player p) {
        ItemStack book = new ItemStack(Material.WRITTEN_BOOK);
        BookMeta meta = (BookMeta) book.getItemMeta();
        meta.setTitle(Text.strip(plugin.getConfig().getString("book.title", "Clark County Updates")));
        meta.setAuthor(Text.strip(plugin.getConfig().getString("book.author", "Clark County SMP")));
        for (BaseComponent[] page : pages()) meta.spigot().addPage(page);
        book.setItemMeta(meta);
        p.openBook(book); // virtual: nothing is added to the inventory
        plugin.seen().markSeen(p.getUniqueId(), Math.max(plugin.store().latestPublished().map(e -> e.publishedAt).orElse(0L), System.currentTimeMillis()));
    }
}
