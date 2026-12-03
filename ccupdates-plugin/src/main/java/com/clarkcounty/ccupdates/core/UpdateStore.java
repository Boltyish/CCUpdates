package com.clarkcounty.ccupdates.core;

import com.clarkcounty.ccupdates.api.*;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Clock;
import java.time.LocalDate;
import java.util.*;
import java.util.regex.Pattern;

/**
 * Central, Bukkit-free store backed by one human-editable {@code updates.yml}.
 * Thread-safe; a failed reload never discards the current in-memory state.
 */
public final class UpdateStore {
    public static final Pattern ID = Pattern.compile("[a-z0-9][a-z0-9_-]{0,47}");
    static final String HEADER = String.join("\n",
            "# CCUpdates - central changelog. Safe to edit while the server runs, then use /updates reload",
            "# (or wait for auto-reload). Each key under 'updates:' is a stable, unique update id.",
            "# status: RELEASED | IN_DEVELOPMENT | COMING_SOON. RELEASED is only kept when 'verified: true'",
            "# (verified live deployment); otherwise the entry is shown as IN_DEVELOPMENT.",
            "# published-at: 0 = historical entry (never announced); omit it to announce a new release.",
            "# 'removed' lists ids the owner deleted; plugins cannot re-register them.", "");

    private final Path file;
    private final Clock clock;
    private final Map<String, UpdateEntry> entries = new LinkedHashMap<>();
    private final Set<String> removed = new LinkedHashSet<>();
    private long revision;
    private long lastModified = -1;

    public UpdateStore(Path file, Clock clock) { this.file = file; this.clock = clock; }

    public Path file() { return file; }
    public synchronized long revision() { return revision; }

    public static String normalizeId(String raw) { return raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT); }
    public static boolean validId(String id) { return ID.matcher(id).matches(); }

    // ---------------------------------------------------------------- load / save

    /** True when the file changed on disk since the last load/save by this store. */
    public synchronized boolean changedOnDisk() {
        try { return Files.exists(file) && Files.getLastModifiedTime(file).toMillis() != lastModified; }
        catch (IOException e) { return false; }
    }

    @SuppressWarnings("unchecked")
    public synchronized LoadResult load() {
        List<String> errors = new ArrayList<>(), warnings = new ArrayList<>(), published = new ArrayList<>();
        Object root;
        try {
            byte[] bytes = Files.readAllBytes(file);
            lastModified = Files.getLastModifiedTime(file).toMillis();
            root = new Yaml().load(new String(bytes, StandardCharsets.UTF_8));
        } catch (Exception e) {
            errors.add("cannot read " + file.getFileName() + ": " + firstLine(e.getMessage()));
            return new LoadResult(false, entries.size(), errors, warnings, published);
        }
        if (!(root instanceof Map)) {
            errors.add(file.getFileName() + " must be a YAML map with an 'updates:' section");
            return new LoadResult(false, entries.size(), errors, warnings, published);
        }
        Map<String, Object> top = (Map<String, Object>) root;
        Map<String, UpdateEntry> parsed = new LinkedHashMap<>();
        Object ups = top.get("updates");
        if (ups != null && !(ups instanceof Map)) {
            errors.add("'updates' must be a map of id -> entry");
            return new LoadResult(false, entries.size(), errors, warnings, published);
        }
        long now = clock.millis();
        if (ups != null) for (Map.Entry<Object, Object> e : ((Map<Object, Object>) ups).entrySet()) {
            String id = normalizeId(String.valueOf(e.getKey()));
            if (!validId(id)) { warnings.add("skipped invalid id '" + e.getKey() + "'"); continue; }
            if (parsed.containsKey(id)) { warnings.add("duplicate id '" + id + "' ignored"); continue; }
            if (!(e.getValue() instanceof Map)) { warnings.add("entry '" + id + "' is not a map; skipped"); continue; }
            UpdateEntry u = parseEntry(id, (Map<String, Object>) e.getValue(), warnings);
            if (u != null) parsed.put(id, u);
        }
        Set<String> rem = new LinkedHashSet<>();
        if (top.get("removed") instanceof Collection<?> c) for (Object o : c) rem.add(normalizeId(String.valueOf(o)));
        for (String r : rem) if (parsed.remove(r) != null) warnings.add("'" + r + "' is listed under removed; dropped");
        Map<String, String> seen = new HashMap<>();
        for (UpdateEntry u : parsed.values()) {
            String k = u.title.toLowerCase(Locale.ROOT) + "|" + u.date;
            String prev = seen.put(k, u.id);
            if (prev != null) warnings.add("'" + u.id + "' has the same title and date as '" + prev + "'");
            if (u.status == UpdateStatus.RELEASED && !u.verified) {
                u.status = UpdateStatus.IN_DEVELOPMENT;
                warnings.add("'" + u.id + "' is RELEASED but not verified; shown as IN_DEVELOPMENT");
            }
            if (u.publishedAt < 0 && u.isLive() && !u.hidden) { u.publishedAt = now; published.add(u.id); }
        }
        entries.clear(); entries.putAll(parsed);
        removed.clear(); removed.addAll(rem);
        revision++;
        return new LoadResult(true, entries.size(), errors, warnings, published);
    }

    private static UpdateEntry parseEntry(String id, Map<String, Object> m, List<String> warnings) {
        UpdateEntry u = new UpdateEntry(id);
        u.title = str(m.get("title"));
        if (u.title.isBlank()) { warnings.add("entry '" + id + "' has no title; skipped"); return null; }
        u.version = emptyToNull(str(m.get("version")));
        u.date = date(m.get("date"), id, "date", warnings);
        u.endDate = date(m.get("end-date"), id, "end-date", warnings);
        UpdateStatus st = UpdateStatus.parse(str(m.get("status")));
        if (st == null) { warnings.add("entry '" + id + "' has unknown status '" + m.get("status") + "'; using IN_DEVELOPMENT"); st = UpdateStatus.IN_DEVELOPMENT; }
        u.status = st;
        u.verified = bool(m.get("verified"));
        u.verifiedBy = emptyToNull(str(m.get("verified-by")));
        u.verifiedAt = lng(m.get("verified-at"), 0);
        u.verificationNote = emptyToNull(str(m.get("verification-note")));
        u.hidden = bool(m.get("hidden"));
        u.ownerEdited = bool(m.get("owner-edited"));
        u.plugin = emptyToNull(str(m.get("plugin")));
        u.publishedAt = lng(m.get("published-at"), -1);
        Object d = m.get("description");
        if (d instanceof Collection<?> c) for (Object o : c) u.description.add(str(o));
        else if (d != null) for (String s : str(d).split("\n")) u.description.add(s);
        return u;
    }

    private static String str(Object o) { return o == null ? "" : String.valueOf(o).trim(); }
    private static String emptyToNull(String s) { return s.isEmpty() || s.equals("null") ? null : s; }
    private static boolean bool(Object o) { return o instanceof Boolean b ? b : "true".equalsIgnoreCase(str(o)); }
    private static long lng(Object o, long def) {
        if (o instanceof Number n) return n.longValue();
        try { return o == null ? def : Long.parseLong(str(o)); } catch (NumberFormatException e) { return def; }
    }
    private static LocalDate date(Object o, String id, String key, List<String> warnings) {
        if (o == null || str(o).isEmpty() || str(o).equals("null")) return null;
        if (o instanceof java.util.Date d) return d.toInstant().atZone(java.time.ZoneOffset.UTC).toLocalDate();
        try { return LocalDate.parse(str(o)); }
        catch (Exception e) { warnings.add("entry '" + id + "' has invalid " + key + " '" + o + "' (use YYYY-MM-DD)"); return null; }
    }
    private static String firstLine(String s) { return s == null ? "unknown error" : s.split("\n")[0]; }

    /** Atomic write (temp file + move) with a one-generation .bak of the previous file. */
    public synchronized void save() throws IOException {
        Map<String, Object> ups = new LinkedHashMap<>();
        for (UpdateEntry u : entries.values()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("title", u.title);
            if (u.date != null) m.put("date", u.date.toString());
            if (u.endDate != null) m.put("end-date", u.endDate.toString());
            if (u.version != null) m.put("version", u.version);
            m.put("status", u.status.name());
            m.put("verified", u.verified);
            if (u.verifiedBy != null) m.put("verified-by", u.verifiedBy);
            if (u.verifiedAt > 0) m.put("verified-at", u.verifiedAt);
            if (u.verificationNote != null) m.put("verification-note", u.verificationNote);
            if (u.hidden) m.put("hidden", true);
            if (u.ownerEdited) m.put("owner-edited", true);
            if (u.plugin != null) m.put("plugin", u.plugin);
            m.put("published-at", u.publishedAt);
            m.put("description", new ArrayList<>(u.description));
            ups.put(u.id, m);
        }
        Map<String, Object> top = new LinkedHashMap<>();
        top.put("schema", 1);
        top.put("updates", ups);
        top.put("removed", new ArrayList<>(removed));
        DumperOptions o = new DumperOptions();
        o.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        o.setWidth(4096);
        o.setAllowUnicode(true);
        o.setIndent(2);
        o.setIndicatorIndent(2);
        o.setIndentWithIndicator(true);
        String text = HEADER + new Yaml(o).dump(top);
        Files.createDirectories(file.toAbsolutePath().getParent());
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(tmp, text, StandardCharsets.UTF_8);
        if (Files.exists(file)) Files.copy(file, file.resolveSibling(file.getFileName() + ".bak"), StandardCopyOption.REPLACE_EXISTING);
        try { Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
        catch (AtomicMoveNotSupportedException e) { Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING); }
        lastModified = Files.getLastModifiedTime(file).toMillis();
    }

    // ---------------------------------------------------------------- queries

    public synchronized Optional<UpdateEntry> get(String id) { return Optional.ofNullable(entries.get(normalizeId(id))); }
    public synchronized boolean wasRemoved(String id) { return removed.contains(normalizeId(id)); }

    /** Newest first: dated entries by date desc, then undated; ties by publish time then id. */
    public synchronized List<UpdateEntry> sorted(boolean includeHidden) {
        List<UpdateEntry> l = new ArrayList<>();
        for (UpdateEntry u : entries.values()) if (includeHidden || !u.hidden) l.add(u);
        l.sort(Comparator
                .comparing((UpdateEntry u) -> u.date, Comparator.nullsLast(Comparator.<LocalDate>reverseOrder()))
                .thenComparing((UpdateEntry u) -> u.endDate, Comparator.nullsLast(Comparator.<LocalDate>reverseOrder()))
                .thenComparing(u -> -u.publishedAt)
                .thenComparing(u -> u.id));
        return l;
    }

    /** Latest live, visible entry that was actually announced (publishedAt > 0), or empty. */
    public synchronized Optional<UpdateEntry> latestPublished() {
        return entries.values().stream().filter(u -> u.isLive() && !u.hidden && u.publishedAt > 0)
                .max(Comparator.comparingLong(u -> u.publishedAt));
    }

    public synchronized long countPublishedAfter(long millis) {
        return entries.values().stream().filter(u -> u.isLive() && !u.hidden && u.publishedAt > millis).count();
    }

    // ---------------------------------------------------------------- plugin API

    public synchronized RegisterResult register(String callerPlugin, UpdateSpec spec) {
        String id = normalizeId(spec.id());
        if (!validId(id) || spec.title().isBlank() || spec.title().length() > 60 || callerPlugin == null) return RegisterResult.REJECTED_INVALID;
        if (removed.contains(id)) return RegisterResult.REJECTED_REMOVED;
        UpdateStatus requested = spec.status() == UpdateStatus.RELEASED ? UpdateStatus.IN_DEVELOPMENT : spec.status();
        UpdateEntry u = entries.get(id);
        if (u == null) {
            u = new UpdateEntry(id);
            apply(u, spec, requested);
            u.plugin = callerPlugin;
            entries.put(id, u);
            revision++;
            return RegisterResult.CREATED;
        }
        if (u.plugin != null && !u.plugin.equalsIgnoreCase(callerPlugin)) return RegisterResult.REJECTED_FOREIGN;
        boolean claimed = u.plugin == null;
        if (claimed) u.plugin = callerPlugin;
        if (u.ownerEdited) { if (claimed) revision++; return RegisterResult.PROTECTED_OWNER_EDITED; }
        boolean released = u.status == UpdateStatus.RELEASED;
        String before = u.contentKey(!released);
        UpdateEntry probe = new UpdateEntry(id);
        apply(probe, spec, released ? u.status : requested);
        if (probe.contentKey(!released).equals(before) && !claimed) return RegisterResult.UNCHANGED;
        apply(u, spec, released ? u.status : requested);
        revision++;
        return RegisterResult.UPDATED;
    }

    private static void apply(UpdateEntry u, UpdateSpec s, UpdateStatus status) {
        u.title = s.title().trim();
        u.version = s.version();
        u.date = s.date();
        u.endDate = s.endDate();
        u.status = status;
        u.description = new ArrayList<>(s.description());
    }

    /** Releases after the caller has proven live deployment. {@code proven} is decided by the plugin layer. */
    public synchronized ReleaseResult release(String id, String provingPlugin, boolean proven, String note) {
        String nid = normalizeId(id);
        if (removed.contains(nid)) return ReleaseResult.REMOVED;
        UpdateEntry u = entries.get(nid);
        if (u == null) return ReleaseResult.NOT_FOUND;
        if (u.isLive()) return ReleaseResult.ALREADY_RELEASED;
        if (!proven || u.plugin == null || !u.plugin.equalsIgnoreCase(provingPlugin)) return ReleaseResult.NOT_VERIFIED;
        u.verified = true; u.verifiedBy = "plugin:" + provingPlugin; u.verifiedAt = clock.millis(); u.verificationNote = note;
        u.status = UpdateStatus.RELEASED;
        if (u.publishedAt < 0 && !u.hidden) u.publishedAt = clock.millis();
        revision++;
        return ReleaseResult.RELEASED;
    }

    // ---------------------------------------------------------------- owner operations

    /** Creates or edits an entry as the owner. Returns false when {@code id} is invalid or tombstoned. */
    public synchronized boolean ownerUpsert(String id, String title, String version, LocalDate date, LocalDate endDate,
                                            UpdateStatus status, List<String> description) {
        id = normalizeId(id);
        if (!validId(id) || title == null || title.isBlank()) return false;
        removed.remove(id);
        UpdateEntry u = entries.computeIfAbsent(id, UpdateEntry::new);
        u.title = title.trim(); u.version = version; u.date = date; u.endDate = endDate; u.description = new ArrayList<>(description);
        if (status != UpdateStatus.RELEASED || u.verified) u.status = status;
        u.ownerEdited = true;
        revision++;
        return true;
    }

    public synchronized boolean ownerEdit(String id, java.util.function.Consumer<UpdateEntry> edit) {
        UpdateEntry u = entries.get(normalizeId(id));
        if (u == null) return false;
        UpdateStatus st = u.status;
        edit.accept(u);
        u.ownerEdited = true;
        if (u.status == UpdateStatus.RELEASED && !u.verified) u.status = st == UpdateStatus.RELEASED ? UpdateStatus.IN_DEVELOPMENT : st;
        revision++;
        return true;
    }

    public synchronized boolean setHidden(String id, boolean hidden) {
        UpdateEntry u = entries.get(normalizeId(id));
        if (u == null) return false;
        u.hidden = hidden; u.ownerEdited = true;
        if (!hidden && u.isLive() && u.publishedAt < 0) u.publishedAt = clock.millis();
        revision++;
        return true;
    }

    /** Owner attests that the update is live. */
    public synchronized boolean verify(String id, String by, String note) {
        UpdateEntry u = entries.get(normalizeId(id));
        if (u == null) return false;
        u.verified = true; u.verifiedBy = by; u.verifiedAt = clock.millis(); u.verificationNote = note;
        u.ownerEdited = true;
        revision++;
        return true;
    }

    /** Publish = set RELEASED. Refused (NOT_VERIFIED) until verified. Stamps publishedAt for announcements. */
    public synchronized ReleaseResult publish(String id) {
        UpdateEntry u = entries.get(normalizeId(id));
        if (u == null) return ReleaseResult.NOT_FOUND;
        if (!u.verified) return ReleaseResult.NOT_VERIFIED;
        boolean was = u.isLive();
        u.status = UpdateStatus.RELEASED; u.ownerEdited = true;
        if (u.publishedAt < 0 || (!was && u.publishedAt == 0)) u.publishedAt = clock.millis();
        revision++;
        return was ? ReleaseResult.ALREADY_RELEASED : ReleaseResult.RELEASED;
    }

    public synchronized boolean remove(String id) {
        String n = normalizeId(id);
        boolean had = entries.remove(n) != null;
        removed.add(n);
        revision++;
        return had;
    }

    public synchronized List<UpdateView> views() {
        List<UpdateView> l = new ArrayList<>();
        for (UpdateEntry u : sorted(true)) l.add(u.view());
        return l;
    }
}
