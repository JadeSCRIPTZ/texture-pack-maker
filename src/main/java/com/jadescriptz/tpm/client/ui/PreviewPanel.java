package com.jadescriptz.tpm.client.ui;

import com.jadescriptz.tpm.client.GpuImage;
import com.jadescriptz.tpm.client.Workspace;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;

/** Live preview: the texture tiled 3x3, which shows seams on blocks. */
final class PreviewPanel implements SidePanel {
    @Override
    public String title() {
        return "View";
    }

    @Override
    public void draw(EditorScreen screen, GuiGraphicsExtractor g, Rect area) {
        Workspace ws = screen.ws;
        GpuImage image = screen.live();
        if (image == null) return;
        int cw = image.width, ch = ws.frameHeight();
        int box = Math.min(area.w() - 8, area.h() - 28);
        int w = cw >= ch ? box / 3 : box / 3 * cw / ch, h = ch >= cw ? box / 3 : box / 3 * ch / cw;
        if (w < 1 || h < 1) return;
        int x = area.x() + (area.w() - w * 3) / 2, y = area.y() + 16;
        g.text(screen.ui.font, "Tiled 3x3", area.x() + 4, area.y() + 3, Ui.DIM);
        CanvasView.checker(g, x, y, w * 3, h * 3, area);
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                g.blit(RenderPipelines.GUI_TEXTURED, image.id, x + col * w, y + row * h, 0f, ws.frame * ch,
                        w, h, cw, ch, cw, image.height);
            }
        }
    }
}
