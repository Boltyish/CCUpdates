package com.clarkcounty.ccupdates.book;

/** One rendered book line (legacy § colours). {@code changePage} &gt; 0 makes the line a page-jump link. */
public record Line(String text, int changePage, String hover) {
    public static Line of(String text) { return new Line(text, 0, null); }
    public static Line link(String text, int page, String hover) { return new Line(text, page, hover); }
    public static final Line BLANK = new Line("", 0, null);
}
