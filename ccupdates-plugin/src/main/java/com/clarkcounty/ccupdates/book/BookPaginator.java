package com.clarkcounty.ccupdates.book;

import java.util.ArrayList;
import java.util.List;

/**
 * Pure layout engine: wraps legacy-coloured paragraphs to the book width and splits them into pages.
 * Page 1..contentsPages hold the clickable contents; every entry then starts on a fresh page.
 */
public final class BookPaginator {
    public static final int LINES_PER_PAGE = 14;
    public static final int MAX_PAGES = 100;

    /** Display data for one entry; all strings already carry § colours. */
    public record Item(String contentsLabel, String group, List<String> header, List<String> body) { }

    private final String gold, purple, body;

    public BookPaginator(String gold, String purple, String body) { this.gold = gold; this.purple = purple; this.body = body; }

    public static List<String> wrap(String text, int px) {
        List<String> out = new ArrayList<>();
        String active = "";
        StringBuilder line = new StringBuilder();
        boolean has = false;
        for (String word : text.split(" ", -1)) {
            String w = word;
            while (true) {
                String cand = has ? line + " " + w : line + w;
                if (TextMetrics.width(cand) <= px) { line = new StringBuilder(cand); has = true; break; }
                if (has) { out.add(line.toString()); line = new StringBuilder(active); has = false; continue; }
                // a single word wider than a whole line: hard split it
                int cut = 1;
                for (int k = 1; k <= w.length(); k++) {
                    if (w.charAt(k - 1) == '\u00a7') continue;
                    if (TextMetrics.width(active + w.substring(0, k)) <= px) cut = k; else break;
                }
                if (cut >= w.length()) { line = new StringBuilder(active + w); has = true; break; }
                out.add(active + w.substring(0, cut));
                active = trackColors(active, w.substring(0, cut));
                line = new StringBuilder(active);
                w = w.substring(cut);
            }
            active = trackColors(active, w);
        }
        out.add(line.toString());
        return out;
    }

    /** Carries the colour/format state of {@code text} on top of {@code active} (colour resets formats). */
    static String trackColors(String active, String text) {
        String color = "", fmt = "";
        for (int i = 0; i + 1 < active.length(); i += 2) {
            char k = active.charAt(i + 1);
            if (k == 'l' || k == 'o' || k == 'n' || k == 'm') fmt += "§" + k; else color = "§" + k;
        }
        for (int i = 0; i + 1 < text.length(); i++) {
            if (text.charAt(i) != '§') continue;
            char k = Character.toLowerCase(text.charAt(++i));
            if (k == 'r') { color = ""; fmt = ""; }
            else if (k == 'l' || k == 'o' || k == 'n' || k == 'm') fmt += "§" + k;
            else if ((k >= '0' && k <= '9') || (k >= 'a' && k <= 'f')) { color = "§" + k; fmt = ""; }
        }
        return color + fmt;
    }

    public List<List<Line>> paginate(String bookTitle, List<Item> items, String footerLabel, int maxPages) {
        int bodyLines = LINES_PER_PAGE - 1; // last line = footer
        // ---- contents lines (group headings + one link line per entry)
        int cap = LINES_PER_PAGE - 3; // header (2 lines) + footer
        List<Object[]> cl = new ArrayList<>(); // {text, itemIndex or -1}
        String group = null;
        for (int i = 0; i < items.size(); i++) {
            if (!items.get(i).group().equals(group)) { group = items.get(i).group(); cl.add(new Object[]{group, -1}); }
            cl.add(new Object[]{null, i});
        }
        int contentsPages = Math.max(1, (cl.size() + cap - 1) / cap);
        // ---- entry pages
        List<List<List<Line>>> entryPages = new ArrayList<>();
        for (Item it : items) {
            List<List<Line>> pages = new ArrayList<>();
            List<String> flow = new ArrayList<>();
            for (String h : it.header()) flow.addAll(wrap(h, TextMetrics.LINE_PX));
            int headerLines = flow.size();
            List<String> descr = new ArrayList<>();
            for (String p : it.body()) { if (p.isEmpty()) descr.add(""); else descr.addAll(wrap(body + p, TextMetrics.LINE_PX)); }
            List<Line> cur = new ArrayList<>();
            for (String l : flow) cur.add(Line.of(l));
            for (String l : descr) {
                if (cur.size() >= bodyLines) { pages.add(cur); cur = new ArrayList<>(); cur.add(Line.of(purple + "(continued)")); }
                if (cur.size() == 1 && l.isEmpty() && pages.size() > 0) continue;
                cur.add(Line.of(l));
            }
            pages.add(cur);
            entryPages.add(pages);
        }
        // ---- page budget: drop oldest entries that would not fit
        int total = contentsPages;
        int keep = 0;
        for (List<List<Line>> ep : entryPages) { if (total + ep.size() > maxPages) break; total += ep.size(); keep++; }
        List<List<Line>> book = new ArrayList<>();
        int[] startPage = new int[items.size()];
        int p = contentsPages + 1;
        for (int i = 0; i < keep; i++) { startPage[i] = p; p += entryPages.get(i).size(); }
        // contents pages
        int idx = 0;
        for (int cp = 0; cp < contentsPages; cp++) {
            List<Line> page = new ArrayList<>();
            page.add(Line.of(gold + "§l" + bookTitle + (contentsPages > 1 ? " " + purple + "(" + (cp + 1) + "/" + contentsPages + ")" : "")));
            page.add(Line.of(purple + "Tap an update to read it"));
            for (int n = 0; n < cap && idx < cl.size(); n++, idx++) {
                Object[] o = cl.get(idx);
                int ii = (Integer) o[1];
                if (ii < 0) page.add(Line.of(gold + "§l" + o[0]));
                else if (ii < keep) page.add(Line.link(items.get(ii).contentsLabel(), startPage[ii], "Page " + startPage[ii]));
                else page.add(Line.of(items.get(ii).contentsLabel()));
            }
            book.add(page);
        }
        for (int i = 0; i < keep; i++) book.addAll(entryPages.get(i));
        // footers: entry pages get a Contents link, padded so it sits on the last line
        for (int pi = contentsPages; pi < book.size(); pi++) {
            List<Line> page = book.get(pi);
            while (page.size() < LINES_PER_PAGE - 1) page.add(Line.BLANK);
            page.add(Line.link(gold + "« " + footerLabel, 1, "Back to contents"));
        }
        return book;
    }
}
