package com.clarkcounty.ccupdates.core;

import java.util.List;

/** Result of (re)loading updates.yml. When {@code ok} is false the previous state was kept. */
public record LoadResult(boolean ok, int entries, List<String> errors, List<String> warnings,
                         List<String> newlyPublished) {
    public String summary() {
        return ok ? entries + " entries loaded" + (warnings.isEmpty() ? "" : ", " + warnings.size() + " warning(s)")
                : "reload failed, previous data kept: " + (errors.isEmpty() ? "?" : errors.get(0));
    }
}
