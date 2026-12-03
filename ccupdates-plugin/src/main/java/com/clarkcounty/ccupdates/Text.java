package com.clarkcounty.ccupdates;

import net.md_5.bungee.api.ChatColor;
import net.md_5.bungee.api.chat.*;

import java.util.regex.Pattern;

/** Small text helpers (colour codes, components). */
public final class Text {
    private static final Pattern STRIP = Pattern.compile("(?i)[&§][0-9a-fk-or]");
    private Text() { }

    public static String color(String s) { return s == null ? "" : ChatColor.translateAlternateColorCodes('&', s); }
    public static String strip(String s) { return s == null ? "" : STRIP.matcher(s).replaceAll(""); }

    public static BaseComponent[] clickable(String text, String command, String hover) {
        BaseComponent[] c = TextComponent.fromLegacyText(color(text));
        for (BaseComponent b : c) {
            b.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command));
            if (hover != null) b.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, TextComponent.fromLegacyText(color(hover))));
        }
        return c;
    }
}
