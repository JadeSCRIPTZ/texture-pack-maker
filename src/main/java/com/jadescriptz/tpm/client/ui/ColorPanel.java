package com.jadescriptz.tpm.client.ui;

import com.jadescriptz.tpm.client.Workspace;
import com.jadescriptz.tpm.core.ColorUtil;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** HSV picker, HEX/RGB input and swatches. */
final class ColorPanel implements SidePanel {
    private static final String[] SWATCH_TABS = {"Texture", "Recent", "Presets"};
    /** The 16 dye colours, then gold, diamond, emerald, redstone, netherite, wood, stone, lapis. */
    private static final List<Integer> PRESETS = java.util.stream.IntStream.of(
            0xF9FFFE, 0x9D9D97, 0x474F52, 0x1D1D21, 0x835432, 0xB02E26, 0xF9801D, 0xFED83D,
            0x80C71F, 0x5E7C16, 0x169C9C, 0x3AB3DA, 0x3C44AA, 0x8932B8, 0xC74EBD, 0xF38BAA,
            0xFDF55F, 0x4AEDD9, 0x17DD62, 0xAA0F01, 0x4D494D, 0x9C7F4E, 0x7D7D7D, 0x1F4AAA)
            .map(c -> c | 0xFF000000).boxed().toList();

    private int swatchTab;
    private EditBox hex;
    private final EditBox[] rgb = new EditBox[3];
    private int size, shownColor;
    private boolean syncing;
    private List<Integer> palette = List.of();
    private String paletteKey = "";

    @Override
    public String title() {
        return "Color";
    }

    @Override
    public void init(EditorScreen screen, Rect area) {
        Workspace ws = screen.ws;
        size = Math.max(36, Math.min(Math.min(100, area.w() - 8), area.h() - 118));
        int y = area.y() + size + 17;
        hex = screen.box(area.x() + 22, y, area.w() - 26, "", "#RRGGBB", 7, value -> {
            Integer color = ColorUtil.parseHex(value);
            if (!syncing && color != null) {
                shownColor = color;
                ws.setColor(color);
                fillRgb(color);
            }
        });
        int w = (area.w() - 10) / 3;
        for (int i = 0; i < 3; i++) {
            int shift = 16 - 8 * i;
            rgb[i] = screen.box(area.x() + 4 + i * (w + 1), y + 16, w, "", "RGB".substring(i, i + 1), 3, value -> {
                if (syncing || !value.matches("\\d{1,3}") || Integer.parseInt(value) > 255) return;
                int color = (ws.profile.color & ~(255 << shift)) | Integer.parseInt(value) << shift;
                shownColor = color;
                ws.setColor(color);
                syncing = true;
                hex.setValue(ColorUtil.hex(color));
                syncing = false;
            });
        }
        shownColor = 0;
    }

    private void fillRgb(int color) {
        syncing = true;
        for (int i = 0; i < 3; i++) rgb[i].setValue(String.valueOf((color >> (16 - 8 * i)) & 255));
        syncing = false;
    }

    @Override
    public void draw(EditorScreen screen, GuiGraphicsExtractor g, Rect area) {
        Workspace ws = screen.ws;
        Ui ui = screen.ui;
        if (shownColor != ws.profile.color) {
            shownColor = ws.profile.color;
            fillRgb(shownColor);
            syncing = true;
            hex.setValue(ColorUtil.hex(shownColor));
            syncing = false;
        }

        // saturation (x) / value (y) square: each column is a gradient down to black
        int x = area.x() + (area.w() - size) / 2, y = area.y() + 2;
        for (int i = 0; i < size; i++) {
            g.fillGradient(x + i, y, x + i + 1, y + size, ColorUtil.hsv(ws.hue, i / (size - 1f), 1), 0xFF000000);
        }
        g.outline(x + Math.round(ws.sat * (size - 1)) - 2, y + Math.round((1 - ws.val) * (size - 1)) - 2, 5, 5,
                ws.val > 0.5f ? 0xFF000000 : 0xFFFFFFFF);
        ui.area(x, y, size, size, (mx, my, p) -> ws.setHsv(ws.hue,
                clamp((mx - x) / (size - 1)), 1 - clamp((my - y) / (size - 1))));

        int hx = area.x() + 4, hy = y + size + 3, hw = area.w() - 8;
        for (int i = 0; i < hw; i++) g.fill(hx + i, hy, hx + i + 1, hy + 9, ColorUtil.hsv(i / (float) hw, 1, 1));
        int mark = hx + Math.round(ws.hue * (hw - 1));
        g.outline(mark - 1, hy - 1, 3, 11, 0xFFFFFFFF);
        ui.area(hx, hy, hw, 9, (mx, my, p) -> ws.setHsv(clamp((mx - hx) / hw) * 0.999f, ws.sat, ws.val));

        int sy = y + size + 15;
        g.fill(area.x() + 4, sy, area.x() + 18, sy + 14, ws.profile.color);
        g.outline(area.x() + 4, sy, 14, 14, 0xFFFFFFFF);

        int ty = sy + 33;
        int tw = (area.w() - 10) / 3;
        for (int i = 0; i < 3; i++) {
            int tab = i;
            ui.button(g, area.x() + 4 + i * (tw + 1), ty, tw, SWATCH_TABS[i], swatchTab == i, () -> swatchTab = tab);
        }
        List<Integer> colors = switch (swatchTab) {
            case 0 -> palette(ws);
            case 1 -> ws.profile.recentColors;
            default -> PRESETS;
        };
        int cols = Math.max(1, (area.w() - 8) / 11);
        for (int i = 0; i < colors.size(); i++) {
            int cx = area.x() + 4 + i % cols * 11, cy = ty + 16 + i / cols * 11;
            if (cy + 10 > area.y() + area.h()) break;
            int color = colors.get(i);
            g.fill(cx, cy, cx + 10, cy + 10, color | 0xFF000000);
            if (ui.hovered(cx, cy, 10, 10)) g.outline(cx, cy, 10, 10, 0xFFFFFFFF);
            ui.click(cx, cy, 10, 10, () -> ws.setColor(color));
        }
    }

    /** Most used colours of the open texture. */
    private List<Integer> palette(Workspace ws) {
        String key = ws.texture + ws.revision;
        // not recounted mid-stroke: large textures would stutter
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
