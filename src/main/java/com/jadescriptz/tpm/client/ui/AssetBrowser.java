package com.jadescriptz.tpm.client.ui;

import com.jadescriptz.tpm.client.GpuImage;
import com.jadescriptz.tpm.client.Textures;
import com.jadescriptz.tpm.client.Workspace;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TreeSet;

/** Left sidebar: search, category filters and a thumbnail grid. */
final class AssetBrowser {
    private static final String[][] CATEGORIES = {{"All", ""}, {"Edited", ""}, {"Blocks", "block/"}, {"Items", "item/"},
            {"Entity", "entity/"}, {"GUI", "gui/"}, {"Env", "environment/"}, {"Other", null}};
    private static final int CELL = 18, LOADS_PER_FRAME = 40;

    private String query = "";
    private List<String> shown = List.of();
    private String shownKey = "";
    private int scroll;
    private Rect grid = new Rect(0, 0, 0, 0);
    private int cols = 1;

    void init(EditorScreen screen, Rect area) {
        screen.box(area.x() + 4, area.y() + 4, area.w() - 8, query, "Search textures...", 64, value -> {
            query = value;
            scroll = 0;
        });
    }

    private void refilter(Workspace ws) {
        String key = ws.profile.category + "|" + query + "|" + ws.profileId + "|" + ws.modifiedRevision;
        if (key.equals(shownKey)) return;
        shownKey = key;
        TreeSet<String> all = new TreeSet<>(Textures.catalog());
        all.addAll(ws.modified);
        String needle = query.toLowerCase(Locale.ROOT).strip().replace(' ', '_');
        List<String> out = new ArrayList<>();
        for (String rel : all) {
            if (rel.contains(needle) && inCategory(ws, rel)) out.add(rel);
        }
        shown = out;
    }

    private static boolean inCategory(Workspace ws, String rel) {
        for (String[] c : CATEGORIES) {
            if (!c[0].equals(ws.profile.category)) continue;
            if (c[0].equals("Edited")) return ws.modified.contains(rel);
            if (c[1] != null) return rel.startsWith(c[1]);
            return !rel.startsWith("block/") && !rel.startsWith("item/") && !rel.startsWith("entity/")
                    && !rel.startsWith("gui/") && !rel.startsWith("environment/");
        }
        return true;
    }

    void draw(EditorScreen screen, GuiGraphicsExtractor g, Rect area, int mouseX, int mouseY) {
        Workspace ws = screen.ws;
        Ui ui = screen.ui;
        refilter(ws);

        int x = area.x() + 4, y = area.y() + 21;
        for (String[] c : CATEGORIES) {
            int w = ui.buttonWidth(c[0]);
            if (x + w > area.x() + area.w() - 4) {
                x = area.x() + 4;
                y += 14;
            }
            ui.button(g, x, y, w, c[0], c[0].equals(ws.profile.category), () -> {
                ws.profile.category = c[0];
                ws.profileChanged();
                scroll = 0;
            });
            x += w + 1;
        }

        int bottom = area.y() + area.h();
        grid = new Rect(area.x() + 4, y + 16, area.w() - 8, Math.max(CELL, bottom - 29 - (y + 16)));
        cols = Math.max(1, grid.w() / CELL);
        scroll = Math.max(0, Math.min(scroll, maxScroll()));

        String hovered = null;
        int loads = 0;
        g.enableScissor(grid.x(), grid.y(), grid.x() + grid.w(), grid.y() + grid.h());
        for (int row = scroll / CELL; row * CELL - scroll < grid.h(); row++) {
            for (int col = 0; col < cols; col++) {
                int i = row * cols + col;
                if (i >= shown.size()) break;
                String rel = shown.get(i);
                int cx = grid.x() + col * CELL, cy = grid.y() + row * CELL - scroll;
                boolean over = grid.has(mouseX, mouseY) && mouseX >= cx && mouseX < cx + CELL
                        && mouseY >= cy && mouseY < cy + CELL;
                g.fill(cx, cy, cx + 17, cy + 17, over ? Ui.HOVER : Ui.BG);
                GpuImage image = loads < LOADS_PER_FRAME ? ws.thumbnail(rel) : null;
                if (image != null) drawThumbnail(g, image, cx, cy);
                loads++;
                if (ws.modified.contains(rel)) g.fill(cx + 13, cy + 1, cx + 16, cy + 4, 0xFFFFA500);
                if (rel.equals(ws.texture)) g.outline(cx, cy, 17, 17, 0xFFFFFFFF);
                if (over) hovered = rel;
                int top = Math.max(cy, grid.y()), height = Math.min(cy + CELL, grid.y() + grid.h()) - top;
                if (height > 0) ui.click(cx, top, CELL, height, () -> ws.open(rel));
            }
        }
        g.disableScissor();

        String info = hovered != null ? hovered.substring(0, hovered.length() - 4) : shown.size() + " textures";
        // long names keep their end, which is the part that differs
        if (ui.font.width(info) > grid.w()) info = ".." + ui.font.plainSubstrByWidth(info, grid.w() - 12, true);
        g.text(ui.font, info, grid.x(), bottom - 26, Ui.DIM);
        int half = (area.w() - 9) / 2;
        ui.button(g, area.x() + 4, bottom - 15, half, "Recolour", false, ws::recolor);
        ui.button(g, area.x() + 5 + half, bottom - 15, half, "Reset", false, ws::reset);
    }

    private static void drawThumbnail(GuiGraphicsExtractor g, GpuImage image, int x, int y) {
        // tall strips are animations: show the first frame
        int sh = image.height > image.width * 2 ? image.width : image.height;
        int w = 16, h = 16;
        if (image.width > sh) h = Math.max(1, 16 * sh / image.width);
        else w = Math.max(1, 16 * image.width / sh);
        g.blit(RenderPipelines.GUI_TEXTURED, image.id, x + (17 - w) / 2, y + (17 - h) / 2, 0f, 0f, w, h,
                image.width, sh, image.width, image.height);
    }

    private int maxScroll() {
        return Math.max(0, (shown.size() + cols - 1) / cols * CELL - grid.h());
    }

    boolean scroll(double mx, double my, double amount) {
        if (!grid.has(mx, my)) return false;
        scroll = Math.max(0, Math.min(maxScroll(), scroll - (int) Math.round(amount * CELL * 2)));
        return true;
    }
}
