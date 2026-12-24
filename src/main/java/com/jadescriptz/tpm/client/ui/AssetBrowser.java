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

/** Left card: search, category chips and the thumbnail grid. */
final class AssetBrowser {
    private static final String[][] CATEGORIES = {{"All", ""}, {"Edited", ""}, {"Blocks", "block/"}, {"Items", "item/"},
            {"Entity", "entity/"}, {"GUI", "gui/"}, {"Env", "environment/"}, {"Other", null}};
    private static final String[] SHORT = {"All", "Edited", "Block", "Item", "Mob", "GUI", "Env", "Misc"};
    private static final int CELL = 20, LOADS_PER_FRAME = 40;

    private String query = "";
    private float scrollPos, scrollTarget;
    private List<String> shown = List.of();
    private String shownKey = "";
    private Rect grid = new Rect(0, 0, 0, 0);
    private int cols = 1;
    private int pending;
    private final TextField search = new TextField("Search textures", 64, TextField.ANY, v -> {
        query = v;
        scrollTarget = 0;
    });

    /** Visible cells still waiting for their preview; 0 once everything on screen is drawn. */
    int pendingThumbnails() {
        return pending;
    }

    int shownCount() {
        return shown.size();
    }

    void search(String text) {
        search.set(text);
        query = text;
        scrollTarget = 0;
    }

    void focusSearch(Ui ui) {
        ui.focused = search;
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

    void draw(EditorScreen screen, GuiGraphicsExtractor g, Rect area) {
        Workspace ws = screen.ws;
        Ui ui = screen.ui;
        refilter(ws);
        int x = area.x() + 5, w = area.w() - 10, y = area.y() + 5;

        search.draw(ui, g, x, y, w, 16, Icon.SEARCH);
        if (!query.isEmpty()) {
            ui.iconButton(g, x + w - 14, y + 2, 12, Icon.CLOSE, Ui.Style.GHOST, false, null, () -> search("")); 
        }

        int cx = x, cy = y + 21;
        boolean narrow = w < 130;
        for (int ci = 0; ci < CATEGORIES.length; ci++) {
            String[] c = CATEGORIES[ci];
            String name = narrow ? SHORT[ci] : c[0];
            String label = c[0].equals("Edited") && !ws.modified.isEmpty() ? name + " " + ws.modified.size() : name;
            int cw = ui.textWidth(label) + 8;
            if (cx + cw > x + w && cx > x) {
                cx = x;
                cy += 14;
            }
            ui.button(g, cx, cy, cw, 12, label, null, Ui.Style.DEFAULT, c[0].equals(ws.profile.category), null, () -> {
                ws.profile.category = c[0];
                ws.profileChanged();
                scrollTarget = 0;
            });
            cx += cw + 2;
        }

        boolean showInfo = area.h() >= 230;
        int top = cy + 17, bottom = area.bottom() - (showInfo ? 42 : 30);
        grid = new Rect(x, top, w, Math.max(CELL, bottom - top));
        int gridW = w - 6;
        cols = Math.max(1, gridW / CELL);
        int gx = x + (gridW - cols * CELL) / 2;
        int rows = (shown.size() + cols - 1) / cols, max = Math.max(0, rows * CELL - grid.h());
        scrollTarget = Math.max(0, Math.min(max, scrollTarget));
        scrollPos += (scrollTarget - scrollPos) * Math.min(1f, ui.dt * 18f);
        if (Math.abs(scrollTarget - scrollPos) < 0.5f) scrollPos = scrollTarget;
        int sp = Math.round(scrollPos);

        String hovered = null;
        GpuImage hoveredImage = null;
        int loads = 0;
        pending = 0;
        g.enableScissor(grid.x(), grid.y(), grid.right(), grid.bottom());
        for (int row = sp / CELL; row * CELL - sp < grid.h(); row++) {
            for (int col = 0; col < cols; col++) {
                int i = row * cols + col;
                if (i >= shown.size()) break;
                String rel = shown.get(i);
                int px = gx + col * CELL, py = grid.y() + row * CELL - sp;
                boolean over = ui.hovered(px, Math.max(py, grid.y()), CELL, Math.min(py + CELL, grid.bottom()) - Math.max(py, grid.y()))
                        && ui.mouseY >= grid.y() && ui.mouseY < grid.bottom();
                boolean selected = rel.equals(ws.texture);
                if (selected) Theme.box(g, px + 1, py + 1, 18, 18, Theme.CANVAS, Theme.ACCENT);
                else Theme.rrect(g, px + 1, py + 1, 18, 18, over ? Theme.HOVER : Theme.CANVAS);
                // only previews that have to be decoded count against the per-frame budget
                boolean known = ws.hasThumbnail(rel);
                GpuImage image = null;
                if (known || loads < LOADS_PER_FRAME) {
                    image = ws.thumbnail(rel);
                    if (!known) loads++;
                } else {
                    pending++;
                }
                if (image != null) drawThumbnail(g, image, px + 2, py + 2, 16);
                else if (known) Icon.CLOSE.draw(g, px + 6, py + 6, Theme.FAINT);
                if (ws.modified.contains(rel)) {
                    g.fill(px + 13, py + 1, px + 19, py + 7, Theme.PANEL);
                    g.fill(px + 14, py + 2, px + 18, py + 6, Theme.ACCENT);
                }
                if (over) {
                    hovered = rel;
                    hoveredImage = image;
                }
                int clipTop = Math.max(py, grid.y()), clipH = Math.min(py + CELL, grid.bottom()) - clipTop;
                if (clipH > 0) ui.click(px, clipTop, CELL, clipH, () -> ws.open(rel));
            }
        }
        g.disableScissor();

        if (max > 0) {
            int thumb = Math.max(14, grid.h() * grid.h() / (rows * CELL));
            int ty = grid.y() + Math.round((grid.h() - thumb) * (sp / (float) max));
            Theme.rrect(g, grid.right() - 3, grid.y(), 3, grid.h(), Theme.withAlpha(Theme.BORDER, 0.6f));
            Theme.rrect(g, grid.right() - 3, ty, 3, thumb, ui.hovered(grid.right() - 7, grid.y(), 7, grid.h()) ? Theme.MUTED : Theme.FAINT);
            ui.area(grid.right() - 7, grid.y(), 7, grid.h(), (mx, my, pressed) -> {
                scrollTarget = Math.max(0, Math.min(max, (float) ((my - grid.y() - thumb / 2.0) / (grid.h() - thumb) * max)));
                scrollPos = scrollTarget;
            });
        }

        if (showInfo) {
            String info = hovered != null ? hovered.substring(0, hovered.length() - 4) : shown.size() + " textures";
            if (ui.textWidth(info) > w) info = ".." + ui.font.plainSubstrByWidth(info, w - 12, true);
            ui.text(g, info, x, area.bottom() - 37, hovered != null ? Theme.TEXT : Theme.MUTED);
        }

        int half = (w - 3) / 2, by = area.bottom() - 22;
        ui.button(g, x, by, half, 16, "Tint", Icon.PALETTE, Ui.Style.DEFAULT, false,
                "Recolour the texture with the selected colour", ws::recolor);
        ui.button(g, x + half + 3, by, w - half - 3, 16, "Reset", null, Ui.Style.DEFAULT, false,
                "Back to the original texture", screen::requestReset);

        if (hovered != null && hoveredImage != null) {
            GpuImage img = hoveredImage;
            String name = hovered.substring(hovered.lastIndexOf('/') + 1, hovered.length() - 4);
            boolean edited = ws.modified.contains(hovered);
            ui.later(o -> hoverCard(ui, o, img, name, edited, screen.width, screen.height));
        }
    }

    private static void drawThumbnail(GuiGraphicsExtractor g, GpuImage image, int x, int y, int size) {
        // tall strips are animations: show the first frame
        int sh = image.height > image.width * 2 ? image.width : image.height;
        int w = size, h = size;
        if (image.width > sh) h = Math.max(1, size * sh / image.width);
        else w = Math.max(1, size * image.width / sh);
        g.blit(RenderPipelines.GUI_TEXTURED, image.id, x + (size - w) / 2, y + (size - h) / 2, 0f, 0f, w, h,
                image.width, sh, image.width, image.height);
    }

    private void hoverCard(Ui ui, GuiGraphicsExtractor g, GpuImage image, String name, boolean edited, int sw, int sh) {
        int w = Math.max(72, Math.min(130, ui.textWidth(name) + 14)), h = 88;
        int x = Math.min(sw - w - 3, ui.mouseX + 12), y = Math.max(3, Math.min(sh - h - 3, ui.mouseY - h / 2));
        Theme.shadow(g, x, y, w, h);
        Theme.box(g, x, y, w, h, Theme.PANEL2, Theme.BORDER);
        int box = 56, bx = x + (w - box) / 2;
        CanvasView.checker(g, bx, y + 6, box, box, new Rect(bx, y + 6, box, box));
        drawThumbnail(g, image, bx, y + 6, box);
        ui.text(g, ui.fit(name, w - 10), x + 5, y + 66, Theme.TEXT);
        String dims = image.width + "x" + image.height + (edited ? "  edited" : "");
        ui.text(g, dims, x + 5, y + 76, edited ? Theme.ACCENT_HI : Theme.MUTED);
    }

    boolean scroll(double mx, double my, double amount) {
        if (!grid.has(mx, my)) return false;
        scrollTarget -= (float) (amount * CELL * 2);
        return true;
    }
}
