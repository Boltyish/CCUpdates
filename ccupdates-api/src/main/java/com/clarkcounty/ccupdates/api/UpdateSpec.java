package com.clarkcounty.ccupdates.api;

import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

/**
 * Immutable description of a changelog entry, supplied by a plugin.
 *
 * <p>{@code id} is the stable identity: lowercase letters, digits, '-' and '_' (max 48).
 * Registering the same spec twice is a no-op. {@code status} is a request: asking for
 * {@link UpdateStatus#RELEASED} never releases by itself - call
 * {@link UpdatesService#release} once the plugin is live.
 *
 * @param id          stable entry id
 * @param title       short title (max 60 chars)
 * @param version     version label, may be null
 * @param date        entry date, may be null for undated (coming soon) entries
 * @param endDate     optional end date for multi-day entries
 * @param status      requested status (RELEASED is downgraded until proven)
 * @param description plain text lines; '&' colour codes allowed
 */
public record UpdateSpec(String id, String title, String version, LocalDate date, LocalDate endDate,
                         UpdateStatus status, List<String> description) {

    public UpdateSpec {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(status, "status");
        description = description == null ? List.of() : List.copyOf(description);
    }

    public static UpdateSpec inDevelopment(String id, String title, String version, List<String> description) {
        return new UpdateSpec(id, title, version, null, null, UpdateStatus.IN_DEVELOPMENT, description);
    }
}
