package com.jadescriptz.tpm.client.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.List;

/**
 * Tiny immediate-mode controls: each frame, drawing a control also registers where it can be clicked.
 * Panels therefore need no widget bookkeeping.
 */
final class Ui {
    static final int BG = 0xFF121216, PANEL = 0xFF1A1A20, CONTROL = 0xFF2A2A33, HOVER = 0xFF3B3B47,
            ACCENT = 0xFF3C8527, TEXT = 0xFFE6E6E6, DIM = 0xFF9A9AA5, ERROR = 0xFFFF6B6B;

    interface Drag {
        void at(double x, double y, boolean pressed);
    }

    private record Hit(Rect r, Drag action) {}

    private final List<Hit> hits = new ArrayList<>();
    private Drag active;
    Font font;
    private int mouseX, mouseY;

    void begin(Font font, int mouseX, int mouseY) {
        this.font = font;
        this.mouseX = mouseX;
        this.mouseY = mouseY;
        hits.clear();
    }

    boolean hovered(int x, int y, int w, int h) {
        return new Rect(x, y, w, h).has(mouseX, mouseY);
    }

    void area(int x, int y, int w, int h, Drag action) {
        hits.add(new Hit(new Rect(x, y, w, h), action));
    }

    void click(int x, int y, int w, int h, Runnable action) {
        area(x, y, w, h, (mx, my, pressed) -> { if (pressed) action.run(); });
    }

    int buttonWidth(String label) {
        return font.width(label) + 8;
    }

    void button(GuiGraphicsExtractor g, int x, int y, int w, String label, boolean selected, Runnable action) {
        g.fill(x, y, x + w, y + 13, selected ? ACCENT : hovered(x, y, w, 13) ? HOVER : CONTROL);
        if (selected) g.outline(x, y, w, 13, 0xFFFFFFFF);
        g.centeredText(font, fit(label, w - 2), x + w / 2, y + 3, TEXT);
        click(x, y, w, 13, action);
    }

    void slider(GuiGraphicsExtractor g, int x, int y, int w, String label, float value, java.util.function.Consumer<Float> set) {
        g.fill(x, y, x + w, y + 13, CONTROL);
        g.fill(x, y + 11, x + Math.round(w * value), y + 13, ACCENT);
        g.centeredText(font, fit(label, w - 2), x + w / 2, y + 2, TEXT);
        area(x, y, w, 13, (mx, my, pressed) -> set.accept((float) Math.max(0, Math.min(1, (mx - x) / w))));
    }

    String fit(String text, int width) {
        if (font.width(text) <= width) return text;
        return font.plainSubstrByWidth(text, Math.max(0, width - font.width(".."))) + "..";
    }

    boolean press(double mx, double my) {
        for (Hit hit : hits.reversed()) {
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
}
