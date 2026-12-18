package com.jadescriptz.tpm.client.ui;

import com.jadescriptz.tpm.client.GpuImage;
import com.jadescriptz.tpm.client.Workspace;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;

/** Preview tab: the texture tiled 3x3 (shows seams), and the original next to yours. */
final class PreviewPanel implements SidePanel {
    @Override
    public String title() {
        return "View";
    }

    @Override
    public Icon icon() {
        return Icon.TILES;
    }

    @Override
    public void draw(EditorScreen screen, GuiGraphicsExtractor g, Rect area) {
        Workspace ws = screen.ws;
        Ui ui = screen.ui;
        GpuImage image = screen.live();
        if (image == null) return;
        int cw = image.width, ch = ws.frameHeight();

        ui.label(g, "Tiled 3x3", area.x(), area.y() + 1);
        int box = Math.min(area.w(), Math.max(48, area.h() - 86));
        float aspect = cw / (float) ch;
        int tw = Math.max(1, Math.round(aspect >= 1 ? box / 3f : box / 3f * aspect));
        int th = Math.max(1, Math.round(aspect >= 1 ? box / 3f / aspect : box / 3f));
        int x = area.x() + (area.w() - tw * 3) / 2, y = area.y() + 14;
        Rect tiles = new Rect(x, y, tw * 3, th * 3);
        Theme.box(g, x - 1, y - 1, tw * 3 + 2, th * 3 + 2, Theme.BORDER, Theme.BORDER);
        CanvasView.checker(g, x, y, tw * 3, th * 3, tiles);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                g.blit(RenderPipelines.GUI_TEXTURED, image.id, x + col * tw, y + row * th, 0f, ws.frame * ch,
                        tw, th, cw, ch, cw, image.height);
            }
        }

        int cy = y + th * 3 + 10, half = (area.w() - 4) / 2, size = Math.min(half, Math.max(24, area.bottom() - cy - 12));
        GpuImage original = screen.originalImage();
        drawSmall(ui, g, "Original", original != null && original.width == cw ? original : null, area.x(), cy, size, ch);
        drawSmall(ui, g, "Yours", image, area.x() + half + 4, cy, size, ch);
    }

    private void drawSmall(Ui ui, GuiGraphicsExtractor g, String label, GpuImage image, int x, int y, int size, int frameH) {
        ui.label(g, label, x, y);
        Rect r = new Rect(x, y + 11, size, size);
        Theme.box(g, x - 1, y + 10, size + 2, size + 2, Theme.BORDER, Theme.BORDER);
        CanvasView.checker(g, r.x(), r.y(), size, size, r);
        if (image == null) {
            ui.text(g, "-", x + size / 2 - 2, y + 11 + size / 2 - 4, Theme.FAINT);
            return;
        }
        float aspect = image.width / (float) frameH;
        int w = aspect >= 1 ? size : Math.round(size * aspect), h = aspect >= 1 ? Math.round(size / aspect) : size;
        g.blit(RenderPipelines.GUI_TEXTURED, image.id, x + (size - w) / 2, y + 11 + (size - h) / 2, 0f, 0f, w, h,
                image.width, frameH, image.width, image.height);
    }
}
