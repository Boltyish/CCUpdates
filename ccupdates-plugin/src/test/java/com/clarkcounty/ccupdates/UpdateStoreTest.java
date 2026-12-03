package com.clarkcounty.ccupdates;

import com.clarkcounty.ccupdates.api.*;
import com.clarkcounty.ccupdates.core.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.InputStream;
import java.nio.file.*;
import java.time.*;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class UpdateStoreTest {
    @TempDir Path dir;
    Path file;
    UpdateStore store;
    final Clock clock = Clock.fixed(Instant.parse("2026-12-03T12:00:00Z"), ZoneOffset.UTC);

    @BeforeEach void setUp() throws Exception {
        file = dir.resolve("updates.yml");
        try (InputStream in = getClass().getResourceAsStream("/updates.yml")) { Files.copy(in, file); }
        store = new UpdateStore(file, clock);
        assertTrue(store.load().ok());
    }

    private static UpdateSpec spec(String id, String title, UpdateStatus st) {
        return new UpdateSpec(id, title, "1.0.0", LocalDate.of(2026, 12, 3), null, st, List.of("Line one"));
    }

    // ---- baseline / persistence
    @Test void seedBaselineIsPreservedWithQualifications() {
        assertEquals(19, store.sorted(true).size());
        assertTrue(store.wasRemoved("building-schematics-nov-09"), "owner-removed Nov 9 entry stays removed");
        assertTrue(store.get("building-schematics-nov-09").isEmpty());
        UpdateEntry crates = store.get("cccrates-1-0-0").orElseThrow();
        assertEquals(UpdateStatus.IN_DEVELOPMENT, crates.status);
        assertFalse(crates.verified);
        assertTrue(store.get("county-halloween").orElseThrow().description.stream().anyMatch(l -> l.contains("unverified")));
        assertTrue(store.get("lobbyguard-1-1-0").orElseThrow().description.stream().anyMatch(l -> l.contains("void bug")));
        assertEquals(UpdateStatus.COMING_SOON, store.get("oneblock").orElseThrow().status);
    }

    @Test void historicalEntriesAreNeverTreatedAsNewlyPublished() {
        assertTrue(store.load().newlyPublished().isEmpty());
        assertTrue(store.latestPublished().isEmpty());
    }

    @Test void newestFirstOrdering() {
        List<UpdateEntry> l = store.sorted(false);
        assertEquals("cccrates-1-0-0", l.get(0).id);
        LocalDate prev = null;
        for (UpdateEntry u : l) {
            if (u.date == null) break;
            if (prev != null) assertFalse(u.date.isAfter(prev), u.id);
            prev = u.date;
        }
        assertNull(l.get(l.size() - 1).date, "undated coming-soon entries last");
    }

    @Test void saveAndReloadRoundTripKeepsEverything() throws Exception {
        store.register("CCRewards", spec("ccrewards-x", "Rewards X", UpdateStatus.IN_DEVELOPMENT));
        store.save();
        UpdateStore again = new UpdateStore(file, clock);
        LoadResult r = again.load();
        assertTrue(r.ok(), r.summary());
        assertEquals(store.sorted(true).size(), again.sorted(true).size());
        assertEquals("Rewards X", again.get("ccrewards-x").orElseThrow().title);
        assertTrue(again.wasRemoved("building-schematics-nov-09"));
        assertTrue(Files.exists(file.resolveSibling("updates.yml.bak")));
        assertFalse(Files.exists(file.resolveSibling("updates.yml.tmp")));
    }

    // ---- reload
    @Test void manualEditIsPickedUpOnReloadWithoutRestart() throws Exception {
        String text = Files.readString(file).replace("title: OneBlock", "title: OneBlock Reborn");
        Files.writeString(file, text);
        assertTrue(store.load().ok());
        assertEquals("OneBlock Reborn", store.get("oneblock").orElseThrow().title);
    }

    @Test void brokenYamlKeepsPreviousStateAndReportsError() throws Exception {
        int before = store.sorted(true).size();
        Files.writeString(file, "updates: [this is : not valid\n  - oops");
        LoadResult r = store.load();
        assertFalse(r.ok());
        assertEquals(before, store.sorted(true).size());
        assertTrue(store.get("oneblock").isPresent());
    }

    @Test void releasedButUnverifiedIsNeverShownAsReleased() throws Exception {
        Files.writeString(file, Files.readString(file).replace("status: IN_DEVELOPMENT\n    verified: false\n    owner-edited: true\n    published-at: -1\n    plugin: CCCrates",
                "status: RELEASED\n    verified: false\n    owner-edited: true\n    published-at: -1\n    plugin: CCCrates"));
        LoadResult r = store.load();
        assertTrue(r.ok());
        assertEquals(UpdateStatus.IN_DEVELOPMENT, store.get("cccrates-1-0-0").orElseThrow().status);
        assertTrue(r.warnings().stream().anyMatch(w -> w.contains("not verified")));
    }

    @Test void newVerifiedReleaseWithoutPublishedAtIsAnnounced() throws Exception {
        Files.writeString(file, Files.readString(file) .replace("removed:", "  fresh:\n    title: Fresh\n    status: RELEASED\n    verified: true\n    description: [Hi]\nremoved:"));
        LoadResult r = store.load();
        assertEquals(List.of("fresh"), r.newlyPublished());
        assertEquals(clock.millis(), store.get("fresh").orElseThrow().publishedAt);
    }

    @Test void duplicateIdsAndDuplicateTitlesAreFlagged() throws Exception {
        String dup = "\n  Oneblock:\n    title: Another\n    status: COMING_SOON\n";
        Files.writeString(file, Files.readString(file).replace("removed:", dup.substring(1) + "removed:"));
        LoadResult r = store.load();
        assertTrue(r.warnings().stream().anyMatch(w -> w.contains("duplicate id")), r.warnings().toString());
        assertEquals("OneBlock", store.get("oneblock").orElseThrow().title);
    }

    // ---- API registration
    @Test void registerIsIdempotent() {
        assertEquals(RegisterResult.CREATED, store.register("CCRewards", spec("ccrewards-2", "Rewards", UpdateStatus.IN_DEVELOPMENT)));
        long rev = store.revision();
        for (int i = 0; i < 3; i++) assertEquals(RegisterResult.UNCHANGED, store.register("CCRewards", spec("ccrewards-2", "Rewards", UpdateStatus.IN_DEVELOPMENT)));
        assertEquals(rev, store.revision(), "no churn on repeated registration");
        assertEquals(1, store.sorted(true).stream().filter(u -> u.id.equals("ccrewards-2")).count());
        assertEquals(RegisterResult.UPDATED, store.register("CCRewards", spec("ccrewards-2", "Rewards v2", UpdateStatus.IN_DEVELOPMENT)));
    }

    @Test void registerNeverReleasesAndReleaseNeedsProof() {
        store.register("CCRewards", spec("ccrewards-3", "R3", UpdateStatus.RELEASED));
        UpdateEntry e = store.get("ccrewards-3").orElseThrow();
        assertEquals(UpdateStatus.IN_DEVELOPMENT, e.status);
        assertEquals(ReleaseResult.NOT_VERIFIED, store.release("ccrewards-3", "CCRewards", false, "n/a"));
        assertEquals(ReleaseResult.NOT_VERIFIED, store.release("ccrewards-3", "SomeOtherPlugin", true, "n/a"), "only the owning plugin can release");
        assertEquals(ReleaseResult.RELEASED, store.release("ccrewards-3", "CCRewards", true, "enabled"));
        assertTrue(e.isLive());
        assertTrue(e.publishedAt > 0);
        assertEquals(ReleaseResult.ALREADY_RELEASED, store.release("ccrewards-3", "CCRewards", true, "enabled"));
        // a restart-time re-registration must not downgrade a released entry
        assertEquals(RegisterResult.UNCHANGED, store.register("CCRewards", spec("ccrewards-3", "R3", UpdateStatus.IN_DEVELOPMENT)));
        assertTrue(store.get("ccrewards-3").orElseThrow().isLive());
    }

    @Test void ownerEditedSeedEntriesAreProtectedAndForeignPluginsRejected() {
        assertEquals(RegisterResult.PROTECTED_OWNER_EDITED, store.register("CCCrates", spec("cccrates-1-0-0", "Overwrite attempt", UpdateStatus.IN_DEVELOPMENT)));
        assertEquals("CCCrates v1.0.0", store.get("cccrates-1-0-0").orElseThrow().title);
        assertEquals(RegisterResult.REJECTED_FOREIGN, store.register("Evil", spec("cccrates-1-0-0", "x", UpdateStatus.IN_DEVELOPMENT)));
    }

    @Test void ownerReleaseOfSeedEntryAfterPluginProof() {
        assertEquals(ReleaseResult.RELEASED, store.release("cccrates-1-0-0", "CCCrates", true, "enabled on live server"));
        assertEquals(UpdateStatus.RELEASED, store.get("cccrates-1-0-0").orElseThrow().status);
    }

    @Test void removedIdsCannotBeReRegisteredAndInvalidSpecsRejected() {
        assertEquals(RegisterResult.REJECTED_REMOVED, store.register("CCBuild", spec("building-schematics-nov-09", "Building", UpdateStatus.IN_DEVELOPMENT)));
        assertEquals(RegisterResult.REJECTED_INVALID, store.register("X", spec("Bad Id!", "t", UpdateStatus.IN_DEVELOPMENT)));
        assertEquals(RegisterResult.REJECTED_INVALID, store.register("X", spec("ok-id", "  ", UpdateStatus.IN_DEVELOPMENT)));
    }

    // ---- owner operations
    @Test void publishRequiresVerificationAndHidingExcludesFromBook() {
        assertEquals(ReleaseResult.NOT_VERIFIED, store.publish("ccrewards"));
        assertTrue(store.verify("ccrewards", "owner:Test", "ok"));
        assertEquals(ReleaseResult.RELEASED, store.publish("ccrewards"));
        assertTrue(store.get("ccrewards").orElseThrow().publishedAt > 0);
        store.setHidden("ccrewards", true);
        assertTrue(store.sorted(false).stream().noneMatch(u -> u.id.equals("ccrewards")));
        assertTrue(store.sorted(true).stream().anyMatch(u -> u.id.equals("ccrewards")));
    }

    @Test void ownerCannotSneakUnverifiedReleaseThroughEdit() {
        store.ownerEdit("oneblock", u -> u.status = UpdateStatus.RELEASED);
        assertEquals(UpdateStatus.COMING_SOON, store.get("oneblock").orElseThrow().status);
        assertFalse(store.ownerUpsert("x y", "T", null, null, null, UpdateStatus.COMING_SOON, List.of()));
        assertTrue(store.ownerUpsert("new-one", "New One", "1", LocalDate.of(2026, 12, 4), null, UpdateStatus.RELEASED, List.of("a")));
        assertEquals(UpdateStatus.IN_DEVELOPMENT, store.get("new-one").orElseThrow().status);
    }

    @Test void removeCreatesTombstonePersistedAcrossReload() throws Exception {
        store.remove("duels");
        store.save();
        UpdateStore again = new UpdateStore(file, clock);
        again.load();
        assertTrue(again.get("duels").isEmpty());
        assertEquals(RegisterResult.REJECTED_REMOVED, again.register("CCDuels", spec("duels", "Duels", UpdateStatus.COMING_SOON)));
    }
}
