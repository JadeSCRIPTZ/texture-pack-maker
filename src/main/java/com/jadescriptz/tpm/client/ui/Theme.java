package com.jadescriptz.tpm.client.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Colours and the few shapes every panel is built from. */
final class Theme {
    static final int BG = 0xFF0B0C10, PANEL = 0xFF14161B, PANEL2 = 0xFF1B1E25, BORDER = 0xFF272B35,
            CONTROL = 0xFF20242C, HOVER = 0xFF2D323E, CANVAS = 0xFF090A0D,
            ACCENT = 0xFF35C47C, ACCENT_HI = 0xFF5FDB9C, ACCENT_DIM = 0xFF1B4A34, ON_ACCENT = 0xFF04130B,
            TEXT = 0xFFE9EBF1, MUTED = 0xFF8D93A3, FAINT = 0xFF5B6170,
            DANGER = 0xFFEF5B5B, DANGER_TEXT = 0xFFFF9A9A, DANGER_BG = 0xFF3A1F24, DANGER_HI = 0xFF5A2830,
            WARN = 0xFFFFB454;

    /** Rectangle with cut corners; at any GUI scale it reads as slightly rounded pixel art. */
    static void rrect(GuiGraphicsExtractor g, int x, int y, int w, int h, int c) {
        if (w < 3 || h < 3) {
            g.fill(x, y, x + w, y + h, c);
            return;
        }
        g.fill(x + 1, y, x + w - 1, y + h, c);
        g.fill(x, y + 1, x + 1, y + h - 1, c);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, c);
    }

    static void box(GuiGraphicsExtractor g, int x, int y, int w, int h, int fill, int border) {
        rrect(g, x, y, w, h, border);
        rrect(g, x + 1, y + 1, w - 2, h - 2, fill);
    }

    static void shadow(GuiGraphicsExtractor g, int x, int y, int w, int h) {
        g.fill(x + 2, y + h, x + w - 2, y + h + 1, 0x38000000);
        g.fill(x + 3, y + h + 1, x + w - 3, y + h + 2, 0x20000000);
    }

    static void card(GuiGraphicsExtractor g, Rect r) {
        shadow(g, r.x(), r.y(), r.w(), r.h());
        box(g, r.x(), r.y(), r.w(), r.h(), PANEL, BORDER);
    }

    static int lerp(int a, int b, float t) {
        t = Math.max(0, Math.min(1, t));
        int out = 0;
        for (int shift = 0; shift <= 24; shift += 8) {
            int ca = (a >>> shift) & 255, cb = (b >>> shift) & 255;
            out |= Math.round(ca + (cb - ca) * t) << shift;
        }
        return out;
    }

    static int withAlpha(int color, float alpha) {
        int a = Math.round(((color >>> 24) & 255) * Math.max(0, Math.min(1, alpha)));
        return (color & 0xFFFFFF) | (a << 24);
    }
}
