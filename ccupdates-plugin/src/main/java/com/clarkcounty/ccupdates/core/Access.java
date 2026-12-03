package com.clarkcounty.ccupdates.core;

import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * Permission policy, kept free of Bukkit types so it can be tested directly.
 * Owner = holds {@code ccupdates.owner}; if {@code ownerUuids} is non-empty, only those UUIDs qualify
 * regardless of permission (a hard lock for the real owner account).
 */
public final class Access {
    public static final String USE = "ccupdates.use";
    public static final String RELOAD = "ccupdates.reload";
    public static final String OWNER = "ccupdates.owner";

    private Access() { }

    public static boolean canUse(Predicate<String> has) { return has.test(USE); }

    public static boolean canReload(boolean console, Predicate<String> has, UUID id, Set<UUID> ownerUuids) {
        return console || isOwner(false, has, id, ownerUuids) || (has.test(RELOAD) && ownerLockOk(id, ownerUuids));
    }

    /** Console counts as owner for non-GUI/non-location actions. */
    public static boolean isOwner(boolean console, Predicate<String> has, UUID id, Set<UUID> ownerUuids) {
        if (console) return true;
        return has.test(OWNER) && ownerLockOk(id, ownerUuids);
    }

    private static boolean ownerLockOk(UUID id, Set<UUID> ownerUuids) {
        return ownerUuids.isEmpty() || (id != null && ownerUuids.contains(id));
    }
}
