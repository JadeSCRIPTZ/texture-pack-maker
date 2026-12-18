package com.jadescriptz.tpm.client.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

/**
 * Immediate-mode controls: drawing a control also registers where it can be clicked, so screens keep no widget lists.
 * Controls fade smoothly on hover and show a tooltip after a short pause.
 */
final class Ui {
    enum Style { DEFAULT, TOOL, PRIMARY, DANGER, GHOST }

    interface Drag {
        void at(double x, double y, boolean pressed);
    }

    private record Hit(Rect r, Drag action) {}

    Font font;
    int mouseX, mouseY;
    /** While true (a popup is open) the layer below ignores the mouse. */
    boolean blocked;
    float dt;
    TextField focused;

    private final List<Hit> hits = new ArrayList<>();
    private Drag active;
    private final Map<Long, Float> fades = new HashMap<>();
    private long lastNanos = System.nanoTime();
    private long hotId, hotSince;
    private boolean hotSeen;
    private String tipText;
    private final List<Consumer<GuiGraphicsExtractor>> overlays = new ArrayList<>();

    void begin(Font font, int mouseX, int mouseY) {
        this.font = font;
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        long now = System.nanoTime();
        dt = Math.min(0.1f, (now - lastNanos) / 1e9f);
        lastNanos = now;
        hits.clear();
        overlays.clear();
        tipText = null;
        hotSeen = false;
        blocked = false;
    }

    /** Draws tooltips and hover cards on top of everything else. */
    void end(GuiGraphicsExtractor g, int screenW, int screenH) {
        for (Consumer<GuiGraphicsExtractor> overlay : overlays) overlay.accept(g);
        if (tipText != null && !blocked) drawTip(g, screenW, screenH);
        if (!hotSeen) hotId = 0;
    }

    void later(Consumer<GuiGraphicsExtractor> overlay) {
        if (!blocked) overlays.add(overlay);
    }

    boolean hovered(int x, int y, int w, int h) {
        return !blocked && mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h;
    }

    float fade(long id, boolean on) {
        float v = fades.getOrDefault(id, 0f);
        v += ((on ? 1f : 0f) - v) * Math.min(1f, dt * 16f);
        if (Math.abs(v - (on ? 1f : 0f)) < 0.01f) v = on ? 1f : 0f;
        fades.put(id, v);
        return v;
    }

    private static long key(int x, int y, String label) {
        return ((long) x << 42) ^ ((long) y << 21) ^ (label == null ? 7 : label.hashCode());
    }

    void area(int x, int y, int w, int h, Drag action) {
        if (!blocked) hits.add(new Hit(new Rect(x, y, w, h), action));
    }

    void click(int x, int y, int w, int h, Runnable action) {
        area(x, y, w, h, (mx, my, pressed) -> {
            if (pressed) action.run();
        });
    }

    int textWidth(String s) {
        return font.width(s);
    }

    int buttonWidth(String label, Icon icon) {
        return (label == null ? 0 : font.width(label)) + (icon != null ? 9 : 0) + (icon != null && label != null ? 4 : 0) + 12;
    }

    String fit(String text, int width) {
        if (font.width(text) <= width) return text;
        return font.plainSubstrByWidth(text, Math.max(0, width - font.width(".."))) + "..";
    }

    void text(GuiGraphicsExtractor g, String s, int x, int y, int color) {
        g.text(font, s, x, y, color, false);
    }

    void iconButton(GuiGraphicsExtractor g, int x, int y, int size, Icon icon, Style style, boolean on, String tip, Runnable action) {
        button(g, x, y, size, size, null, icon, style, on, tip, action);
    }

    void button(GuiGraphicsExtractor g, int x, int y, int w, int h, String label, Icon icon, Style style, boolean on,
                String tip, Runnable action) {
        long id = key(x, y, label);
        boolean hov = hovered(x, y, w, h);
        float f = fade(id, hov);
        int bg, fg;
        switch (style) {
            case PRIMARY -> {
                bg = Theme.lerp(Theme.ACCENT, Theme.ACCENT_HI, f);
                fg = Theme.ON_ACCENT;
            }
            case DANGER -> {
                bg = Theme.lerp(Theme.DANGER_BG, Theme.DANGER_HI, f);
                fg = Theme.DANGER_TEXT;
            }
            case GHOST -> {
                bg = Theme.lerp(0x00000000, Theme.HOVER, f);
                fg = on ? Theme.ACCENT_HI : Theme.lerp(Theme.MUTED, Theme.TEXT, f);
            }
            case TOOL -> {
                bg = on ? Theme.lerp(Theme.ACCENT, Theme.ACCENT_HI, f) : Theme.lerp(Theme.CONTROL, Theme.HOVER, f);
                fg = on ? Theme.ON_ACCENT : Theme.TEXT;
            }
            default -> {
                bg = on ? Theme.lerp(Theme.ACCENT_DIM, 0xFF245E43, f) : Theme.lerp(Theme.CONTROL, Theme.HOVER, f);
                fg = on ? Theme.ACCENT_HI : Theme.TEXT;
            }
        }
        Theme.rrect(g, x, y, w, h, bg);
        int textW = label == null ? 0 : font.width(label);
        int total = textW + (icon != null ? 9 : 0) + (icon != null && label != null ? 4 : 0);
        int cx = x + (w - total) / 2;
        if (icon != null) {
            icon.draw(g, cx, y + (h - 9) / 2, fg);
            cx += 13;
        }
        if (label != null) g.text(font, label, cx, y + (h - 8) / 2, fg, false);
        if (hov && tip != null) hot(id, tip);
        click(x, y, w, h, action);
    }

    private void hot(long id, String tip) {
        long now = System.currentTimeMillis();
        if (hotId != id) {
            hotId = id;
            hotSince = now;
        }
        hotSeen = true;
        if (now - hotSince > 350) tipText = tip;
    }

    /** Horizontal value slider with the name on the left and the value on the right. */
    void slider(GuiGraphicsExtractor g, int x, int y, int w, int h, String name, String value, float t, Consumer<Float> set) {
        boolean hov = hovered(x, y, w, h);
        float f = fade(key(x, y, name), hov);
        Theme.rrect(g, x, y, w, h, Theme.lerp(Theme.CONTROL, Theme.HOVER, f * 0.6f));
        int filled = Math.round((w - 2) * Math.max(0, Math.min(1, t)));
        if (filled > 0) Theme.rrect(g, x + 1, y + 1, filled, h - 2, Theme.lerp(Theme.ACCENT_DIM, 0xFF245E43, f));
        g.text(font, name, x + 5, y + (h - 8) / 2, Theme.TEXT, false);
        g.text(font, value, x + w - 5 - font.width(value), y + (h - 8) / 2, Theme.TEXT, false);
        area(x, y, w, h, (mx, my, pressed) -> set.accept((float) Math.max(0, Math.min(1, (mx - x - 1) / (w - 2)))));
    }

    void rule(GuiGraphicsExtractor g, int x, int y, int w) {
        g.fill(x, y, x + w, y + 1, Theme.BORDER);
    }

    void label(GuiGraphicsExtractor g, String s, int x, int y) {
        g.text(font, s, x, y, Theme.MUTED, false);
    }

    /** Word-wrapped text; returns the y below the last line. */
    int wrapped(GuiGraphicsExtractor g, String s, int x, int y, int width, int color) {
        StringBuilder line = new StringBuilder();
        for (String word : s.split(" ")) {
            if (line.length() > 0 && font.width(line + " " + word) > width) {
                g.text(font, line.toString(), x, y, color, false);
                y += 11;
                line.setLength(0);
            }
            if (line.length() > 0) line.append(' ');
            line.append(word);
        }
        if (line.length() > 0) {
            g.text(font, line.toString(), x, y, color, false);
            y += 11;
        }
        return y;
    }

    boolean press(double mx, double my) {
        focused = null;
        for (int i = hits.size() - 1; i >= 0; i--) {
            Hit hit = hits.get(i);
            if (hit.r.has(mx, my)) {
                active = hit.action;
                active.at(mx, my, true);
                return true;
            }
        }
        return false;
    }

    boolean drag(double mx, double my) {
        if (active == null) return false;
        active.at(mx, my, false);
        return true;
    }

    void release() {
        active = null;
    }

    /** "Label|Key" draws the label with a small key cap. */
    private void drawTip(GuiGraphicsExtractor g, int screenW, int screenH) {
        String[] parts = tipText.split("\\|", 2);
        int w = font.width(parts[0]) + 12 + (parts.length > 1 ? font.width(parts[1]) + 12 : 0), h = 16;
        int x = Math.max(2, Math.min(screenW - w - 2, mouseX + 8)), y = mouseY + 16 + h > screenH ? mouseY - h - 4 : mouseY + 16;
        Theme.shadow(g, x, y, w, h);
        Theme.box(g, x, y, w, h, Theme.PANEL2, Theme.BORDER);
        g.text(font, parts[0], x + 6, y + 4, Theme.TEXT, false);
        if (parts.length > 1) {
            int kx = x + 6 + font.width(parts[0]) + 5;
            Theme.rrect(g, kx, y + 3, font.width(parts[1]) + 6, 10, Theme.CONTROL);
            g.text(font, parts[1], kx + 3, y + 4, Theme.MUTED, false);
        }
    }
}
