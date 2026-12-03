package com.clarkcounty.ccupdates.api;

/** Outcome of {@link UpdatesService#register(UpdateSpec)}. */
public enum RegisterResult {
    /** New entry stored. */
    CREATED,
    /** Existing entry changed. */
    UPDATED,
    /** Identical content already stored - nothing done (idempotent). */
    UNCHANGED,
    /** Owner edited this entry by hand; plugin content was not applied. */
    PROTECTED_OWNER_EDITED,
    /** The owner deleted this id; it cannot be re-registered. */
    REJECTED_REMOVED,
    /** Spec failed validation (bad id, empty title...). */
    REJECTED_INVALID,
    /** Entry already belongs to a different plugin. */
    REJECTED_FOREIGN
}
