package com.jadescriptz.tpm.client.ui;

import com.jadescriptz.tpm.client.Workspace;
import com.jadescriptz.tpm.core.ColorUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

/** Colour tab: picker, HEX/RGB, brush settings and swatches. */
final class ColorPanel implements SidePanel {
    private static final String[] SWATCH_TABS = {"Texture", "Recent", "Presets"}, SHORT_TABS = {"Used", "Last", "Dyes"};
    private static final int[] CHANNEL_COLORS = {0xFFE5534B, 0xFF57AB5A, 0xFF539BF5};
    /** The 16 dye colours, then gold, diamond, emerald, redstone, netherite, wood, stone, lapis. */
    private static final List<Integer> PRESETS = IntStream.of(
            0xF9FFFE, 0x9D9D97, 0x474F52, 0x1D1D21, 0x835432, 0xB02E26, 0xF9801D, 0xFED83D,
            0x80C71F, 0x5E7C16, 0x169C9C, 0x3AB3DA, 0x3C44AA, 0x8932B8, 0xC74EBD, 0xF38BAA,
            0xFDF55F, 0x4AEDD9, 0x17DD62, 0xAA0F01, 0x4D494D, 0x9C7F4E, 0x7D7D7D, 0x1F4AAA)
            .map(c -> c | 0xFF000000).boxed().toList();

    private final Workspace ws;
    private final TextField hex;
    private final TextField[] rgb = new TextField[3];
    private int swatchTab, shownColor;
    private List<Integer> palette = List.of();
    private String paletteKey = "";

    ColorPanel(Workspace ws) {
        this.ws = ws;
        hex = new TextField("#RRGGBB", 7, TextField.HEX, v -> {
            Integer color = ColorUtil.parseHex(v);
            if (color != null) ws.setColor(color);
        });
        for (int i = 0; i < 3; i++) {
            int shift = 16 - 8 * i;
            rgb[i] = new TextField("RGB".substring(i, i + 1), 3, TextField.DIGITS, v -> {
                if (!v.matches("\\d{1,3}") || Integer.parseInt(v) > 255) return;
                ws.setColor((ws.profile.color & ~(255 << shift)) | Integer.parseInt(v) << shift);
            });
        }
    }

    @Override
    public String title() {
        return "Color";
    }

    @Override
    public Icon icon() {
        return Icon.PALETTE;
    }

    /** Fields follow the colour, except the one being typed in. */
    private void sync(Ui ui) {
        if (shownColor == ws.profile.color) return;
        shownColor = ws.profile.color;
        if (ui.focused != hex) hex.set(ColorUtil.hex(shownColor));
        for (int i = 0; i < 3; i++) {
            if (ui.focused != rgb[i]) rgb[i].set(String.valueOf((shownColor >> (16 - 8 * i)) & 255));
        }
    }

    @Override
    public void draw(EditorScreen screen, GuiGraphicsExtractor g, Rect area) {
        Ui ui = screen.ui;
        sync(ui);
        int x = area.x(), w = area.w(), y = area.y() + 1;

        int svH = Math.max(40, Math.min(96, area.h() - 122));
        for (int i = 0; i < w; i++) {
            g.fillGradient(x + i, y, x + i + 1, y + svH, ColorUtil.hsv(ws.hue, i / (w - 1f), 1), 0xFF000000);
        }
        g.outline(x - 1, y - 1, w + 2, svH + 2, Theme.BORDER);
        int mx = x + Math.round(ws.sat * (w - 1)), my = y + Math.round((1 - ws.val) * (svH - 1));
        g.outline(mx - 3, my - 3, 7, 7, 0xFF000000);
        g.outline(mx - 2, my - 2, 5, 5, 0xFFFFFFFF);
        int svTop = y;
        ui.area(x, y, w, svH, (px, py, p) -> ws.setHsv(ws.hue, clamp((px - x) / (w - 1)), 1 - clamp((py - svTop) / (svH - 1))));

        int hy = y + svH + 6;
        for (int i = 0; i < w; i++) g.fill(x + i, hy, x + i + 1, hy + 9, ColorUtil.hsv(i / (float) w, 1, 1));
        g.outline(x - 1, hy - 1, w + 2, 11, Theme.BORDER);
        int mark = x + Math.round(ws.hue * (w - 1));
        g.outline(mark - 2, hy - 2, 5, 13, 0xFF000000);
        g.outline(mark - 1, hy - 1, 3, 11, 0xFFFFFFFF);
        ui.area(x, hy - 2, w, 13, (px, py, p) -> ws.setHsv(clamp((px - x) / w) * 0.999f, ws.sat, ws.val));

        int ry = hy + 15;
        Theme.box(g, x, ry, 18, 16, 0xFF000000 | ws.profile.color, Theme.BORDER);
        hex.draw(ui, g, x + 22, ry, w - 22, 16, null);

        int fy = ry + 20, cell = (w - 4) / 3;
        for (int i = 0; i < 3; i++) {
            int fx = x + i * (cell + 2);
            rgb[i].draw(ui, g, fx, fy, cell, 16, null);
            g.fill(fx + 1, fy + 3, fx + 3, fy + 13, CHANNEL_COLORS[i]);
        }

        int sy = fy + 20, half = (w - 3) / 2;
        ui.slider(g, x, sy, half, 14, "Size", String.valueOf(ws.profile.brushSize), (ws.profile.brushSize - 1) / 7f, v -> {
            ws.profile.brushSize = 1 + Math.round(v * 7);
            ws.profileChanged();
        });
        ui.slider(g, x + half + 3, sy, w - half - 3, 14, half >= 70 ? "Opacity" : "Op",
                Math.round(ws.profile.opacity * 100) + "%", ws.profile.opacity, v -> {
                    ws.profile.opacity = Math.max(0.05f, v);
                    ws.profileChanged();
                });

        int ty = sy + 19, tw = (w - 4) / 3;
        if (ty + 14 > area.bottom()) return;
        for (int i = 0; i < 3; i++) {
            int tab = i;
            ui.button(g, x + i * (tw + 2), ty, tw, 13, tw >= 48 ? SWATCH_TABS[i] : SHORT_TABS[i], null, Ui.Style.GHOST, swatchTab == i, null, () -> swatchTab = tab);
        }
        List<Integer> colors = switch (swatchTab) {
            case 0 -> palette();
            case 1 -> ws.profile.recentColors;
            default -> PRESETS;
        };
        int cols = Math.max(1, (w + 1) / 12);
        for (int i = 0; i < colors.size(); i++) {
            int cx = x + i % cols * 12, cy = ty + 17 + i / cols * 12;
            if (cy + 11 > area.bottom()) break;
            int color = colors.get(i) | 0xFF000000;
            Theme.rrect(g, cx, cy, 11, 11, color);
            if (ui.hovered(cx, cy, 11, 11)) g.outline(cx - 1, cy - 1, 13, 13, Theme.TEXT);
            ui.click(cx, cy, 11, 11, () -> ws.setColor(color));
        }
    }

    /** Most used colours of the open texture, recounted when it changes. */
    private List<Integer> palette() {
        String key = ws.texture + ws.revision;
        if (ws.canvas == null || key.equals(paletteKey) || ws.stroking) return palette;
        paletteKey = key;
        Map<Integer, Integer> count = new HashMap<>();
        for (int argb : ws.canvas.px) {
            if ((argb >>> 24) != 0) count.merge(argb | 0xFF000000, 1, Integer::sum);
        }
        List<Integer> sorted = new ArrayList<>(count.keySet());
        sorted.sort(Comparator.comparingInt((Integer c) -> -count.get(c)).thenComparingInt(c -> c));
        palette = sorted.subList(0, Math.min(64, sorted.size()));
        return palette;
    }

    private static float clamp(double v) {
        return (float) Math.max(0, Math.min(1, v));
    }
}
