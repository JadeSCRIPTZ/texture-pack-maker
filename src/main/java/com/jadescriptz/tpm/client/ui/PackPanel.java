package com.jadescriptz.tpm.client.ui;

import com.jadescriptz.tpm.client.PackApplier;
import com.jadescriptz.tpm.client.Workspace;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Pack metadata and export options of the active profile. */
final class PackPanel implements SidePanel {
    @Override
    public String title() {
        return "Pack";
    }

    @Override
    public void init(EditorScreen screen, Rect area) {
        Workspace ws = screen.ws;
        int x = area.x() + 4, w = area.w() - 8;
        screen.box(x, area.y() + 11, w, ws.profile.name, "Pack name", 64, v -> {
            if (!v.isBlank()) {
                ws.profile.name = v;
                ws.profileChanged();
            }
        });
        screen.box(x, area.y() + 36, w, ws.profile.description, "Description", 200, v -> {
            ws.profile.description = v;
            ws.profileChanged();
        });
        screen.box(x, area.y() + 61, w, String.valueOf(ws.profile.packFormat), "Format", 4, v -> {
            if (v.matches("\\d{1,4}") && Integer.parseInt(v) > 0) {
                ws.profile.packFormat = Integer.parseInt(v);
                ws.profileChanged();
            }
        });
        screen.box(x, area.y() + 86, w, ws.profile.exportDir, "resourcepacks", 260, v -> {
            ws.profile.exportDir = v;
            ws.profileChanged();
        });
    }

    @Override
    public void draw(EditorScreen screen, GuiGraphicsExtractor g, Rect area) {
        Workspace ws = screen.ws;
        Ui ui = screen.ui;
        int x = area.x() + 4, w = area.w() - 8;
        String[] labels = {"Name", "Description", "Format (MC " + ws.profile.targetVersion + ")", "Zip export folder"};
        for (int i = 0; i < labels.length; i++) g.text(ui.font, ui.fit(labels[i], w), x, area.y() + 2 + 25 * i, Ui.DIM);
        ui.button(g, x, area.y() + 104, w, "Icon from texture", false, ws::setIconFromTexture);
        ui.button(g, x, area.y() + 119, w, "Export .zip", false, () -> PackApplier.exportZip(ws));
        ui.button(g, x, area.y() + 134, w, "Apply in game", false, () -> PackApplier.apply(ws));
    }
}
