package com.jadescriptz.tpm.client.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/** Short notifications in the bottom-right corner that slide in and fade out. */
public final class Toasts {
    private record Toast(String text, boolean error, long at) {}

    private static final List<Toast> ACTIVE = new ArrayList<>();
    private static final long LIFE = 3800;

    public static void add(String text, boolean error) {
        long now = System.currentTimeMillis();
        if (!ACTIVE.isEmpty() && ACTIVE.getLast().text.equals(text) && now - ACTIVE.getLast().at < 800) return;
        ACTIVE.add(new Toast(text, error, now));
        while (ACTIVE.size() > 4) ACTIVE.removeFirst();
    }

    public static void clear() {
        ACTIVE.clear();
    }

    static void draw(GuiGraphicsExtractor g, Font font, int right, int bottom) {
        long now = System.currentTimeMillis();
        ACTIVE.removeIf(t -> now - t.at > LIFE);
        int y = bottom;
        for (Toast t : ACTIVE.reversed()) {
            long age = now - t.at;
            float in = Math.min(1f, age / 220f), out = age > LIFE - 450 ? (LIFE - age) / 450f : 1f;
            String text = font.width(t.text) > 230 ? font.plainSubstrByWidth(t.text, 224) + ".." : t.text;
            int w = font.width(text) + 22, h = 20;
            int x = right - w + Math.round((1 - in) * 14);
            y -= h + 3;
            int accent = t.error ? Theme.DANGER : Theme.ACCENT;
            Theme.rrect(g, x, y, w, h, Theme.withAlpha(Theme.PANEL2, out));
            Theme.rrect(g, x, y, 3, h, Theme.withAlpha(accent, out));
            g.text(font, text, x + 11, y + 6, Theme.withAlpha(Theme.TEXT, out), false);
        }
    }
}
