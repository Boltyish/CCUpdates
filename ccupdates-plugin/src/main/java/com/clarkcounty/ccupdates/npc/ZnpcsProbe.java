package com.clarkcounty.ccupdates.npc;

import java.lang.reflect.Method;

/**
 * Read-only reflective check that ZNPCsPlus really holds an NPC with a given id. Reflection keeps
 * CCUpdates loadable without ZNPCsPlus and tolerant of API differences: any surprise yields UNKNOWN.
 */
final class ZnpcsProbe {
    private ZnpcsProbe() { }

    static NpcProviderPolicy.Verification verify(String id) {
        try {
            Class<?> provider = Class.forName("lol.pyr.znpcsplus.api.NpcApiProvider");
            Object api = provider.getMethod("get").invoke(null);
            Method getRegistry = Class.forName("lol.pyr.znpcsplus.api.NpcApi").getMethod("getNpcRegistry");
            Object registry = getRegistry.invoke(api);
            Method byId = Class.forName("lol.pyr.znpcsplus.api.npc.NpcRegistry").getMethod("getById", String.class);
            return byId.invoke(registry, id) != null ? NpcProviderPolicy.Verification.PRESENT : NpcProviderPolicy.Verification.ABSENT;
        } catch (Throwable t) {
            return NpcProviderPolicy.Verification.UNKNOWN;
        }
    }
}
