package com.clarkcounty.ccupdates;

import com.clarkcounty.ccupdates.api.UpdatesApi;
import com.clarkcounty.ccupdates.core.Access;
import com.clarkcounty.ccupdates.npc.NpcProviderPolicy;
import com.clarkcounty.ccupdates.npc.NpcProviderPolicy.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.*;

class AccessAndNpcTest {
    private static Predicate<String> perms(String... p) { Set<String> s = Set.of(p); return s::contains; }
    final UUID owner = UUID.randomUUID(), other = UUID.randomUUID();

    @Test void everyoneWithUseCanRead_notRequiringOwner() {
        assertTrue(Access.canUse(perms("ccupdates.use")));
        assertFalse(Access.canUse(perms()));
    }

    @Test void ownerCommandsNeedOwnerPermission() {
        assertTrue(Access.isOwner(false, perms("ccupdates.owner"), owner, Set.of()));
        assertFalse(Access.isOwner(false, perms("ccupdates.use", "ccupdates.reload"), owner, Set.of()));
        assertTrue(Access.isOwner(true, perms(), null, Set.of()), "console");
    }

    @Test void uuidLockOverridesPermission() {
        assertTrue(Access.isOwner(false, perms("ccupdates.owner"), owner, Set.of(owner)));
        assertFalse(Access.isOwner(false, perms("ccupdates.owner"), other, Set.of(owner)));
        assertFalse(Access.canReload(false, perms("ccupdates.reload"), other, Set.of(owner)));
    }

    @Test void reloadPermissionOrOwnerOrConsole() {
        assertTrue(Access.canReload(false, perms("ccupdates.reload"), other, Set.of()));
        assertTrue(Access.canReload(true, perms(), null, Set.of()));
        assertFalse(Access.canReload(false, perms("ccupdates.use"), other, Set.of()));
    }

    @Test void npcPrefersZnpcsWhenInstalledElseNative() {
        assertEquals(Choice.ZNPCSPLUS, NpcProviderPolicy.initialChoice("auto", true));
        assertEquals(Choice.NATIVE, NpcProviderPolicy.initialChoice("auto", false), "missing ZNPCsPlus handled safely");
        assertEquals(Choice.NATIVE, NpcProviderPolicy.initialChoice("native", true));
        assertEquals(Choice.NATIVE, NpcProviderPolicy.initialChoice("znpcsplus", false));
        assertEquals(Choice.ZNPCSPLUS, NpcProviderPolicy.initialChoice(null, true));
    }

    @Test void onlyAVerifiedZnpcsNpcIsKept() {
        assertEquals(Choice.ZNPCSPLUS, NpcProviderPolicy.afterVerification(Verification.PRESENT));
        assertEquals(Choice.NATIVE, NpcProviderPolicy.afterVerification(Verification.ABSENT));
        assertEquals(Choice.NATIVE, NpcProviderPolicy.afterVerification(Verification.UNKNOWN), "API shape mismatch -> safe fallback");
    }

    @Test void commandTemplatesRenderIdAndStripSlash() {
        assertEquals("npc create ccupdates villager", NpcProviderPolicy.render("/npc create {id} villager", "ccupdates"));
        assertEquals(List.of("a ccupdates"), NpcProviderPolicy.render(List.of("a {id}", " "), "ccupdates"));
    }

    @Test void apiAccessorIsSafeWithoutAServer() {
        assertTrue(UpdatesApi.get().isEmpty(), "no Bukkit/CCUpdates present -> empty, never throws");
    }

    @Test void deploymentVersionProofRules() {
        assertTrue(UpdatesServiceImpl.versionMatches("1.0.0", "1.0.0"));
        assertTrue(UpdatesServiceImpl.versionMatches("v1.0.0", "1.0.0"));
        assertTrue(UpdatesServiceImpl.versionMatches(null, "9.9"));
        assertFalse(UpdatesServiceImpl.versionMatches("1.0.1", "1.0.0"));
    }
}
