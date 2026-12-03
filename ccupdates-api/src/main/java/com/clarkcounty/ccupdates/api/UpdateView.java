package com.clarkcounty.ccupdates.api;

import java.time.LocalDate;
import java.util.List;

/** Read-only snapshot of a stored entry. */
public record UpdateView(String id, String title, String version, LocalDate date, LocalDate endDate,
                         UpdateStatus status, boolean verified, boolean hidden, boolean ownerEdited,
                         String source, List<String> description) { }
