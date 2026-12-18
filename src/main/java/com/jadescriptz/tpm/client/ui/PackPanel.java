package com.jadescriptz.tpm.client.ui;

import com.jadescriptz.tpm.client.GpuImage;
import com.jadescriptz.tpm.client.PackApplier;
import com.jadescriptz.tpm.client.Textures;
import com.jadescriptz.tpm.client.Workspace;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Pack tab: metadata of the active profile and export actions. */
final class PackPanel implements SidePanel {
    private final Workspace ws;
    private final TextField name, description, format, folder;
    private String shownProfile = "";
    private GpuImage icon;
    private String iconKey = "";

    PackPanel(Workspace ws) {
        this.ws = ws;
        name = new TextField("Pack name", 64, TextField.ANY, v -> {
            if (!v.isBlank()) {
                ws.profile.name = v;
                ws.profileChanged();
            }
        });
        description = new TextField("Description", 200, TextField.ANY, v -> {
            ws.profile.description = v;
            ws.profileChanged();
        });
        format = new TextField("88", 4, TextField.DIGITS, v -> {
            if (v.matches("\\d{1,4}") && Integer.parseInt(v) > 0) {
                ws.profile.packFormat = Integer.parseInt(v);
                ws.profileChanged();
            }
        });
        folder = new TextField("resourcepacks", 260, TextField.ANY, v -> {
            ws.profile.exportDir = v;
            ws.profileChanged();
        });
    }

    @Override
    public String title() {
        return "Pack";
    }

    @Override
    public Icon icon() {
        return Icon.BOX;
    }

    @Override
    public void draw(EditorScreen screen, GuiGraphicsExtractor g, Rect area) {
        Ui ui = screen.ui;
        if (!shownProfile.equals(ws.profileId)) {
            shownProfile = ws.profileId;
            name.set(ws.profile.name);
            description.set(ws.profile.description);
            format.set(String.valueOf(ws.profile.packFormat));
            folder.set(ws.profile.exportDir);
        }
        int x = area.x(), w = area.w(), y = area.y();

        ui.label(g, "Name", x, y + 1);
        name.draw(ui, g, x, y + 11, w, 16, null);
        ui.label(g, "Description", x, y + 31);
        description.draw(ui, g, x, y + 41, w, 16, null);

        int fw = 40;
        ui.label(g, "Format", x, y + 61);
        format.draw(ui, g, x, y + 71, fw, 16, null);
        ui.label(g, "Zip folder", x + fw + 4, y + 61);
        folder.draw(ui, g, x + fw + 4, y + 71, w - fw - 4, 16, null);

        int iy = y + 94;
        Theme.box(g, x, iy, 26, 26, Theme.CANVAS, Theme.BORDER);
        GpuImage img = icon(screen);
        if (img != null) g.blit(RenderPipelines.GUI_TEXTURED, img.id, x + 1, iy + 1, 0f, 0f, 24, 24, img.width, img.height, img.width, img.height);
        else ui.text(g, "?", x + 11, iy + 9, Theme.FAINT);
        ui.button(g, x + 30, iy + 5, w - 30, 16, "Icon from texture", null, Ui.Style.DEFAULT, false,
                "Use the open texture as the pack icon", ws::setIconFromTexture);

        int by = iy + 32, half = (w - 3) / 2;
        ui.button(g, x, by, half, 16, "Zip", Icon.EXPORT, Ui.Style.DEFAULT, false, "Export a .zip you can share", () -> PackApplier.exportZip(ws));
        ui.button(g, x + half + 3, by, w - half - 3, 16, "Apply", Icon.PLAY, Ui.Style.PRIMARY, false,
                "Write the pack, enable it and reload", () -> PackApplier.apply(ws));
        if (by + 20 + 10 <= area.bottom()) ui.text(g, "Made for Minecraft " + ws.profile.targetVersion, x, by + 22, Theme.FAINT);
    }

    @Override
    public void close() {
        if (icon != null) icon.close();
        icon = null;
        iconKey = "";
    }

    private GpuImage icon(EditorScreen screen) {
        String key = ws.profileId + "/" + ws.iconRevision;
        if (key.equals(iconKey)) return icon;
        iconKey = key;
        if (icon != null) icon.close();
        icon = null;
        try {
            Path file = ws.iconFile();
            if (Files.exists(file)) icon = new GpuImage(Textures.decode(Files.readAllBytes(file)));
        } catch (IOException | IllegalArgumentException ignored) {
            // a broken icon.png just shows the placeholder
        }
        return icon;
    }
}
