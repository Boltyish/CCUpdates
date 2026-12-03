package com.clarkcounty.ccupdates.api;

/** Outcome of {@link UpdatesService#release}. */
public enum ReleaseResult {
    RELEASED, ALREADY_RELEASED, NOT_FOUND, REMOVED,
    /** The plugin is not enabled on the live server, does not own the entry, or its version differs. */
    NOT_VERIFIED
}
