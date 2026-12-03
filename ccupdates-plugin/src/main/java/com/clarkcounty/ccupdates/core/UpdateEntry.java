package com.clarkcounty.ccupdates.core;

import com.clarkcounty.ccupdates.api.UpdateStatus;
import com.clarkcounty.ccupdates.api.UpdateView;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Mutable stored entry. Only {@link UpdateStore} mutates entries (under its lock). */
public final class UpdateEntry {
    public final String id;
    public String title = "";
    public String version;
    public LocalDate date;
    public LocalDate endDate;
    /** Stored status. A RELEASED status without {@link #verified} is never kept. */
    public UpdateStatus status = UpdateStatus.IN_DEVELOPMENT;
    public boolean verified;
    public String verifiedBy;
    public long verifiedAt;
    public String verificationNote;
    public boolean hidden;
    public boolean ownerEdited;
    /** Plugin allowed to update/release this entry through the API (null = owner only). */
    public String plugin;
    /** Epoch millis when it went live; 0 = historical (never announced); -1 = not yet published. */
    public long publishedAt = -1;
    public List<String> description = new ArrayList<>();

    public UpdateEntry(String id) { this.id = Objects.requireNonNull(id); }

    public boolean isLive() { return status == UpdateStatus.RELEASED && verified; }

    /** Hash of the plugin-controlled content, used for idempotent registration. */
    String contentKey(boolean includeStatus) {
        return String.join("\u0001", title, String.valueOf(version), String.valueOf(date), String.valueOf(endDate),
                includeStatus ? status.name() : "", String.join("\u0002", description));
    }

    public UpdateView view() {
        return new UpdateView(id, title, version, date, endDate, status, verified, hidden, ownerEdited,
                plugin, List.copyOf(description));
    }
}
