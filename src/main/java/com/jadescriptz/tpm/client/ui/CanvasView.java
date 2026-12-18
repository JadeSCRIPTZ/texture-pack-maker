package com.jadescriptz.tpm.client.ui;

import com.jadescriptz.tpm.client.GpuImage;
import com.jadescriptz.tpm.client.Workspace;
import com.jadescriptz.tpm.core.PixelCanvas;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;

import java.util.Arrays;
import java.util.BitSet;

/** Centre: toolbar and the zoomable pixel canvas. */
final class CanvasView {
    enum Tool { PENCIL, ERASER, PICK, FILL }

    private static final String[] TOOL_NAMES = {"Pencil", "Erase", "Pick", "Fill"};

    private final Workspace ws;
    Tool tool = Tool.PENCIL;
    private Rect view = new Rect(0, 0, 0, 0);
    private int zoom, panX, panY;
    private String fittedTo = "";
    private BitSet touched;
    private int[] before;
    private int lastX, lastY;
    private boolean panning;

    CanvasView(Workspace ws) {
        this.ws = ws;
    }

    // toolbar layout cursor
    private int tx, ty, left, right;

    /** Starts a new row unless a whole group of controls still fits on this one. */
    private void ensure(int total) {
        if (tx + total > right && tx > left) {
            tx = left;
            ty += 14;
        }
    }

    private int place(int w) {
        if (tx + w > right && tx > left) {
            tx = left;
            ty += 14;
        }
        int x = tx;
        tx += w + 2;
        return x;
    }

    void draw(EditorScreen screen, GuiGraphicsExtractor g, Rect area, int mouseX, int mouseY) {
        Ui ui = screen.ui;
        left = tx = area.x() + 3;
        right = area.x() + area.w() - 3;
        ty = area.y() + 2;
        for (Tool t : Tool.values()) {
            String name = TOOL_NAMES[t.ordinal()];
            int w = ui.buttonWidth(name);
            ui.button(g, place(w), ty, w, name, tool == t, () -> tool = t);
        }
        ensure(ui.buttonWidth("Undo") + ui.buttonWidth("Redo") + ui.buttonWidth("Grid") + 6);
        int bw = ui.buttonWidth("Undo");
        ui.button(g, place(bw), ty, bw, "Undo", false, ws::undo);
        bw = ui.buttonWidth("Redo");
        ui.button(g, place(bw), ty, bw, "Redo", false, ws::redo);
        bw = ui.buttonWidth("Grid");
        ui.button(g, place(bw), ty, bw, "Grid", ws.profile.grid, () -> {
            ws.profile.grid = !ws.profile.grid;
            ws.profileChanged();
        });
        ensure(30);
        ui.button(g, place(13), ty, 13, "-", false, () -> zoomBy(-1, view.x() + view.w() / 2.0, view.y() + view.h() / 2.0));
        ui.button(g, place(13), ty, 13, "+", false, () -> zoomBy(1, view.x() + view.w() / 2.0, view.y() + view.h() / 2.0));
        ui.slider(g, place(46), ty, 46, "Size " + ws.profile.brushSize, (ws.profile.brushSize - 1) / 7f, v -> {
            ws.profile.brushSize = 1 + Math.round(v * 7);
            ws.profileChanged();
        });
        ui.slider(g, place(52), ty, 52, "Op " + Math.round(ws.profile.opacity * 100) + "%", ws.profile.opacity, v -> {
            ws.profile.opacity = Math.max(0.05f, v);
            ws.profileChanged();
        });
        if (ws.frames > 1) {
            ensure(60);
            ui.button(g, place(13), ty, 13, "<", false, () -> ws.setFrame(ws.frame - 1));
            String label = (ws.frame + 1) + "/" + ws.frames;
            g.text(ui.font, label, place(ui.font.width(label)), ty + 3, Ui.TEXT);
            ui.button(g, place(13), ty, 13, ">", false, () -> ws.setFrame(ws.frame + 1));
        }

        view = new Rect(area.x() + 2, ty + 16, area.w() - 4, area.y() + area.h() - ty - 29);
        g.fill(view.x(), view.y(), view.x() + view.w(), view.y() + view.h(), 0xFF0C0C0F);
        PixelCanvas c = ws.canvas;
        GpuImage image = screen.live();
        if (c == null || image == null) return;

        int cw = c.width, ch = ws.frameHeight();
        String key = ws.profileId + "/" + ws.texture + "/" + cw + "x" + ch;
        if (!key.equals(fittedTo)) {
            fittedTo = key;
            zoom = Math.max(1, Math.min((view.w() - 8) / cw, (view.h() - 8) / ch));
            panX = panY = 0;
        }
        int x0 = originX(), y0 = originY(), w = cw * zoom, h = ch * zoom;

        g.enableScissor(view.x(), view.y(), view.x() + view.w(), view.y() + view.h());
        checker(g, x0, y0, w, h, view);
        g.blit(RenderPipelines.GUI_TEXTURED, image.id, x0, y0, 0f, ws.frame * ch, w, h, cw, ch, cw, c.height);
        if (ws.profile.grid && zoom >= 4) {
            for (int i = 0; i <= cw; i++) g.fill(x0 + i * zoom, y0, x0 + i * zoom + 1, y0 + h, 0x40000000);
            for (int i = 0; i <= ch; i++) g.fill(x0, y0 + i * zoom, x0 + w, y0 + i * zoom + 1, 0x40000000);
        }
        if (view.has(mouseX, mouseY) && mouseX >= x0 && mouseY >= y0 && mouseX < x0 + w && mouseY < y0 + h) {
            int size = tool == Tool.PENCIL || tool == Tool.ERASER ? ws.profile.brushSize : 1;
            int hx = (mouseX - x0) / zoom - (size - 1) / 2, hy = (mouseY - y0) / zoom - (size - 1) / 2;
            g.outline(x0 + hx * zoom, y0 + hy * zoom, size * zoom + 1, size * zoom + 1, 0xFFFFFFFF);
        }
        g.disableScissor();
    }

    static void checker(GuiGraphicsExtractor g, int x, int y, int w, int h, Rect clip) {
        int size = 6;
        int fromX = Math.max(x, clip.x()), toX = Math.min(x + w, clip.x() + clip.w());
        int fromY = Math.max(y, clip.y()), toY = Math.min(y + h, clip.y() + clip.h());
        if (fromX >= toX || fromY >= toY) return;
        g.fill(fromX, fromY, toX, toY, 0xFF5A5A60);
        for (int row = (fromY - y) / size; y + row * size < toY; row++) {
            for (int col = (fromX - x) / size; x + col * size < toX; col++) {
                if ((row + col) % 2 == 0) continue;
                g.fill(Math.max(fromX, x + col * size), Math.max(fromY, y + row * size),
                        Math.min(toX, x + (col + 1) * size), Math.min(toY, y + (row + 1) * size), 0xFF46464C);
            }
        }
    }

    private int originX() {
        return view.x() + (view.w() - ws.canvas.width * zoom) / 2 + panX;
    }

    private int originY() {
        return view.y() + (view.h() - ws.frameHeight() * zoom) / 2 + panY;
    }

    /** Centre of a texel on screen, in GUI coordinates (used by the in-game test). */
    int[] pointOf(int x, int y) {
        return new int[]{originX() + x * zoom + zoom / 2, originY() + y * zoom + zoom / 2};
    }

    /** Zooms so the texel under the cursor stays put. */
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

    /** Left paints, right picks a colour, middle drags the view. */
    boolean press(double mx, double my, int button) {
        if (ws.canvas == null || !view.has(mx, my)) return false;
        if (button == 2) {
            panning = true;
            return true;
        }
        int x = texelX(mx), y = texelY(my);
        if (button == 1 || tool == Tool.PICK) {
            pick(x, y);
            return true;
        }
        before = ws.canvas.px.clone();
        if (tool == Tool.FILL) {
            if (ws.canvas.inside(x, y)) {
                ws.canvas.fill(x, y, ws.profile.color, ws.profile.opacity);
                ws.useColor();
                ws.edited();
            }
            release();
            return true;
        }
        if (tool == Tool.PENCIL) ws.useColor();
        ws.stroking = true;
        touched = new BitSet();
        lastX = x;
        lastY = y;
        stroke(x, y);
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

    boolean drag(double mx, double my, double dx, double dy) {
        if (panning) {
            panX += (int) Math.round(dx);
            panY += (int) Math.round(dy);
            return true;
        }
        if (touched == null) return false;
        stroke(texelX(mx), texelY(my));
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
