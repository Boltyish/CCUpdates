package com.clarkcounty.ccupdates.book;

/** Approximation of Minecraft's default-font advance widths (pixels) for line wrapping. */
public final class TextMetrics {
    /** Book line width is 114px; keep a safety margin for fonts/resource packs. */
    public static final int LINE_PX = 110;

    private TextMetrics() { }

    public static int advance(char c, boolean bold) {
        int w;
        switch (c) {
            case 'i': case '.': case ',': case ':': case ';': case '!': case '|': case '\'': case '`': w = 2; break;
            case 'l': w = 3; break;
            case 'I': case 't': case ' ': case '[': case ']': case '(': case ')': case '{': case '}': case '*': case '"': case '<': case '>': w = 4; break;
            case 'f': case 'k': w = 5; break;
            case '@': case '~': w = 7; break;
            default: w = c > 255 ? 7 : 6;
        }
        return bold && c != ' ' ? w + 1 : w;
    }

    /** Pixel width of text that may contain section-sign colour codes (§x). */
    public static int width(String legacy) {
        int px = 0; boolean bold = false;
        for (int i = 0; i < legacy.length(); i++) {
            char c = legacy.charAt(i);
            if (c == '§' && i + 1 < legacy.length()) {
                char k = Character.toLowerCase(legacy.charAt(++i));
                if (k == 'l') bold = true; else if (k == 'r' || (k >= '0' && k <= 'f' && k != 'k' && k != 'l')) bold = false;
                continue;
            }
            px += advance(c, bold);
        }
        return px;
    }
}
