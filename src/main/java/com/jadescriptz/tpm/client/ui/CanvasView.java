package com.jadescriptz.tpm.client.ui;

import com.jadescriptz.tpm.client.GpuImage;
import com.jadescriptz.tpm.client.Workspace;
import com.jadescriptz.tpm.core.ColorUtil;
import com.jadescriptz.tpm.core.PixelCanvas;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;

import java.util.Arrays;
import java.util.BitSet;

/** Centre card: tool rail, action strip and the zoomable pixel canvas. */
final class CanvasView {
    enum Tool { PENCIL, ERASER, PICK, FILL, LINE, RECT, RECT_FILL }

    private static final Icon[] ICONS = {Icon.PENCIL, Icon.ERASER, Icon.PICKER, Icon.FILL, Icon.LINE, Icon.RECT, Icon.RECT_FILL};
    private static final String[] TIPS = {"Pencil|B", "Eraser|E", "Eyedropper|I", "Fill|F", "Line|L", "Rectangle|R",
            "Filled rectangle|Shift+R"};

    private final Workspace ws;
    Tool tool = Tool.PENCIL;
    /** True while the O key is held. */
    boolean comparing;
    private boolean compareSticky;
    private Rect view = new Rect(0, 0, 0, 0);
    private int zoom = 1, panX, panY;
    private String fittedTo = "";
    private BitSet touched;
    private int[] before;
    private int lastX, lastY, anchorX, anchorY;
    private boolean panning;
    private int hoverX = -1, hoverY = -1;

    CanvasView(Workspace ws) {
        this.ws = ws;
    }

    boolean showingOriginal() {
        return comparing || compareSticky;
    }

    void toggleCompare() {
        compareSticky = !compareSticky;
    }

    void fit() {
        fittedTo = "";
    }

    void draw(EditorScreen screen, GuiGraphicsExtractor g, Rect area) {
        Ui ui = screen.ui;
        int rx = area.x() + 4, ry = area.y() + 5;
        for (Tool t : Tool.values()) {
            ui.iconButton(g, rx, ry, 18, ICONS[t.ordinal()], Ui.Style.TOOL, tool == t, TIPS[t.ordinal()], () -> tool = t);
            ry += 20;
        }
        g.fill(area.x() + 26, area.y() + 5, area.x() + 27, area.bottom() - 5, Theme.BORDER);
        int swatchY = area.bottom() - 24;
        Theme.box(g, rx, swatchY, 18, 18, 0xFF000000 | ws.profile.color, ui.hovered(rx, swatchY, 18, 18) ? Theme.TEXT : Theme.BORDER);
        ui.click(rx, swatchY, 18, 18, () -> screen.showTab(0));

        int sx = area.x() + 31, sy = area.y() + 4;
        ui.iconButton(g, sx, sy, 18, Icon.UNDO, Ui.Style.DEFAULT, false, "Undo|Ctrl+Z", ws::undo);
        ui.iconButton(g, sx + 20, sy, 18, Icon.REDO, Ui.Style.DEFAULT, false, "Redo|Ctrl+Y", ws::redo);
        sx += 46;
        ui.iconButton(g, sx, sy, 18, Icon.FLIP_H, Ui.Style.DEFAULT, false, "Flip horizontally|H", ws::flipHorizontal);
        ui.iconButton(g, sx + 20, sy, 18, Icon.FLIP_V, Ui.Style.DEFAULT, false, "Flip vertically|V", ws::flipVertical);
        ui.iconButton(g, sx + 40, sy, 18, Icon.ROTATE, Ui.Style.DEFAULT, false, "Rotate 90 degrees|T", ws::rotate);
        sx += 66;
        ui.iconButton(g, sx, sy, 18, Icon.GRID, Ui.Style.DEFAULT, ws.profile.grid, "Pixel grid|G", () -> {
            ws.profile.grid = !ws.profile.grid;
            ws.profileChanged();
        });
        ui.iconButton(g, sx + 20, sy, 18, Icon.EYE, Ui.Style.DEFAULT, compareSticky, "Show the original|Hold O", this::toggleCompare);

        view = new Rect(area.x() + 31, area.y() + 26, area.w() - 35, area.h() - 30);
        Theme.box(g, view.x(), view.y(), view.w(), view.h(), Theme.CANVAS, Theme.BORDER);
        PixelCanvas c = ws.canvas;
        GpuImage image = screen.live();
        hoverX = hoverY = -1;
        if (c == null || image == null) return;
        if (showingOriginal()) {
            GpuImage original = screen.originalImage();
            if (original != null && original.width == c.width && original.height == c.height) image = original;
        }

        int cw = c.width, ch = ws.frameHeight();
        String key = ws.profileId + "/" + ws.texture + "/" + cw + "x" + ch + "/" + view.w() + "x" + view.h();
        if (!key.equals(fittedTo)) {
            fittedTo = key;
            zoom = Math.max(1, Math.min((view.w() - 12) / cw, (view.h() - 12) / ch));
            panX = panY = 0;
        }
        int x0 = originX(), y0 = originY(), w = cw * zoom, h = ch * zoom;
        Rect clip = view.inset(1);

        g.enableScissor(clip.x(), clip.y(), clip.right(), clip.bottom());
        checker(g, x0, y0, w, h, clip);
        g.blit(RenderPipelines.GUI_TEXTURED, image.id, x0, y0, 0f, ws.frame * ch, w, h, cw, ch, cw, c.height);
        if (ws.profile.grid && zoom >= 4) {
            for (int i = 0; i <= cw; i++) g.fill(x0 + i * zoom, y0, x0 + i * zoom + 1, y0 + h, 0x40000000);
            for (int i = 0; i <= ch; i++) g.fill(x0, y0 + i * zoom, x0 + w, y0 + i * zoom + 1, 0x40000000);
        }
        int mx = ui.mouseX, my = ui.mouseY;
        if (!ui.blocked && clip.has(mx, my) && mx >= x0 && my >= y0 && mx < x0 + w && my < y0 + h) {
            int size = tool == Tool.PENCIL || tool == Tool.ERASER ? ws.profile.brushSize : 1;
            hoverX = (mx - x0) / zoom;
            hoverY = (my - y0) / zoom + ws.frame * ch;
            int hx = hoverX - (size - 1) / 2, hy = (my - y0) / zoom - (size - 1) / 2;
            g.outline(x0 + hx * zoom, y0 + hy * zoom, size * zoom + 1, size * zoom + 1, 0xFF000000);
            g.outline(x0 + hx * zoom + 1, y0 + hy * zoom + 1, size * zoom - 1, size * zoom - 1, 0xFFFFFFFF);
        }
        g.disableScissor();

        if (showingOriginal()) {
            int pw = ui.textWidth("ORIGINAL") + 14;
            Theme.rrect(g, view.x() + (view.w() - pw) / 2, view.y() + 6, pw, 13, Theme.ACCENT_DIM);
            ui.text(g, "ORIGINAL", view.x() + (view.w() - pw) / 2 + 7, view.y() + 9, Theme.ACCENT_HI);
        }

        String zl = zoom + "x";
        int zw = ui.textWidth(zl) + 10, pw = 14 + zw + 14 + 6, px = view.right() - pw - 6, py = view.bottom() - 22;
        Theme.rrect(g, px, py, pw, 18, Theme.withAlpha(Theme.PANEL, 0.94f));
        ui.iconButton(g, px + 2, py + 2, 14, Icon.ZOOM_OUT, Ui.Style.GHOST, false, "Zoom out|Wheel",
                () -> zoomBy(-1, view.x() + view.w() / 2.0, view.y() + view.h() / 2.0));
        ui.button(g, px + 16, py + 2, zw, 14, zl, null, Ui.Style.GHOST, false, "Fit to window", this::fit);
        ui.iconButton(g, px + 16 + zw, py + 2, 14, Icon.ZOOM_IN, Ui.Style.GHOST, false, "Zoom in|Wheel",
                () -> zoomBy(1, view.x() + view.w() / 2.0, view.y() + view.h() / 2.0));

        if (ws.frames > 1) {
            String fl = (ws.frame + 1) + "/" + ws.frames;
            int fw = ui.textWidth(fl) + 10, fpw = 14 + fw + 14 + 6;
            int fx = view.x() + 6;
            Theme.rrect(g, fx, py, fpw, 18, Theme.withAlpha(Theme.PANEL, 0.94f));
            ui.button(g, fx + 2, py + 2, 14, 14, "<", null, Ui.Style.GHOST, false, "Previous frame", () -> ws.setFrame(ws.frame - 1));
            ui.text(g, fl, fx + 16 + 5, py + 5, Theme.TEXT);
            ui.button(g, fx + 16 + fw, py + 2, 14, 14, ">", null, Ui.Style.GHOST, false, "Next frame", () -> ws.setFrame(ws.frame + 1));
        }
    }

    /** "X 3  Y 4  #FF00FF" for the status bar, or null when the mouse is off the image. */
    String hoverInfo() {
        if (hoverX < 0 || ws.canvas == null || !ws.canvas.inside(hoverX, hoverY)) return null;
        int argb = ws.canvas.get(hoverX, hoverY);
        int a = argb >>> 24;
        return "X " + hoverX + "  Y " + (hoverY - ws.frame * ws.frameHeight()) + "  " + ColorUtil.hex(argb) + (a < 255 ? "  A " + a : "");
    }

    String sizeInfo() {
        return ws.canvas == null ? "" : ws.canvas.width + "x" + ws.frameHeight() + "  " + zoom + "x";
    }

    static void checker(GuiGraphicsExtractor g, int x, int y, int w, int h, Rect clip) {
        int size = 6;
        int fromX = Math.max(x, clip.x()), toX = Math.min(x + w, clip.right());
        int fromY = Math.max(y, clip.y()), toY = Math.min(y + h, clip.bottom());
        if (fromX >= toX || fromY >= toY) return;
        g.fill(fromX, fromY, toX, toY, 0xFF4E5057);
        for (int row = (fromY - y) / size; y + row * size < toY; row++) {
            for (int col = (fromX - x) / size; x + col * size < toX; col++) {
                if ((row + col) % 2 == 0) continue;
                g.fill(Math.max(fromX, x + col * size), Math.max(fromY, y + row * size),
                        Math.min(toX, x + (col + 1) * size), Math.min(toY, y + (row + 1) * size), 0xFF3C3E44);
            }
        }
    }

    private int originX() {
        return view.x() + (view.w() - ws.canvas.width * zoom) / 2 + panX;
    }

    private int originY() {
        return view.y() + (view.h() - ws.frameHeight() * zoom) / 2 + panY;
    }

    /** Centre of a texel on screen in GUI coordinates (used by the in-game test). */
    int[] pointOf(int x, int y) {
        return new int[]{originX() + x * zoom + zoom / 2, originY() + y * zoom + zoom / 2};
    }

    private void zoomBy(int direction, double mx, double my) {
        if (ws.canvas == null) return;
        double fx = (mx - originX()) / zoom, fy = (my - originY()) / zoom;
        zoom = Math.max(1, Math.min(64, zoom + direction * Math.max(1, zoom / 6)));
        panX += (int) Math.round(mx - originX() - fx * zoom);
        panY += (int) Math.round(my - originY() - fy * zoom);
    }

    boolean scroll(double mx, double my, double amount) {
        if (!view.has(mx, my) || amount == 0) return false;
        zoomBy(amount > 0 ? 1 : -1, mx, my);
        return true;
    }

    private int texelX(double mx) {
        return (int) Math.floor((mx - originX()) / zoom);
    }

    private int texelY(double my) {
        return (int) Math.floor((my - originY()) / zoom) + ws.frame * ws.frameHeight();
    }

    private int clampX(int x) {
        return Math.max(0, Math.min(ws.canvas.width - 1, x));
    }

    private int clampY(int y) {
        int top = ws.frame * ws.frameHeight();
        return Math.max(top, Math.min(top + ws.frameHeight() - 1, y));
    }

    /** Left paints, right picks a colour, middle drags the view. */
    boolean press(double mx, double my, int button) {
        if (ws.canvas == null || !view.has(mx, my)) return false;
        if (button == 2) {
            panning = true;
            return true;
        }
        if (showingOriginal()) return true;
        int x = texelX(mx), y = texelY(my);
        if (button == 1 || tool == Tool.PICK) {
            pick(x, y);
            return true;
        }
        before = ws.canvas.px.clone();
        switch (tool) {
            case FILL -> {
                if (ws.canvas.inside(x, y)) {
                    ws.canvas.fill(x, y, ws.profile.color, ws.profile.opacity);
                    ws.useColor();
                    ws.edited();
                }
                release();
            }
            case LINE, RECT, RECT_FILL -> {
                ws.useColor();
                ws.stroking = true;
                anchorX = clampX(x);
                anchorY = clampY(y);
                touched = new BitSet();
                shape(anchorX, anchorY);
            }
            default -> {
                if (tool == Tool.PENCIL) ws.useColor();
                ws.stroking = true;
                touched = new BitSet();
                lastX = x;
                lastY = y;
                stroke(x, y);
            }
        }
        return true;
    }

    private void pick(int x, int y) {
        if (ws.canvas.inside(x, y) && (ws.canvas.get(x, y) >>> 24) != 0) ws.setColor(ws.canvas.get(x, y));
    }

    private void stroke(int x, int y) {
        ws.canvas.line(lastX, lastY, x, y, ws.profile.brushSize, ws.profile.color, ws.profile.opacity,
                tool == Tool.ERASER, touched);
        lastX = x;
        lastY = y;
        ws.edited();
    }

    /** Shapes are redrawn from the untouched pixels on every move, so the preview is the real result. */
    private void shape(int x, int y) {
        PixelCanvas c = ws.canvas;
        System.arraycopy(before, 0, c.px, 0, before.length);
        touched = new BitSet();
        switch (tool) {
            case LINE -> c.line(anchorX, anchorY, x, y, ws.profile.brushSize, ws.profile.color, ws.profile.opacity, false, touched);
            case RECT -> c.rect(anchorX, anchorY, x, y, false, ws.profile.brushSize, ws.profile.color, ws.profile.opacity, touched);
            default -> c.rect(anchorX, anchorY, x, y, true, 1, ws.profile.color, ws.profile.opacity, touched);
        }
        ws.edited();
    }

    boolean drag(double mx, double my, double dx, double dy) {
        if (panning) {
            panX += (int) Math.round(dx);
            panY += (int) Math.round(dy);
            return true;
        }
        if (touched == null) return false;
        int x = texelX(mx), y = texelY(my);
        switch (tool) {
            case LINE, RECT, RECT_FILL -> shape(clampX(x), clampY(y));
            default -> stroke(x, y);
        }
        return true;
    }

    /** Ends a stroke and makes it one undo step. */
    void release() {
        if (before != null && !Arrays.equals(before, ws.canvas.px)) ws.history().record(before);
        before = null;
        touched = null;
        panning = false;
        ws.stroking = false;
    }
}
