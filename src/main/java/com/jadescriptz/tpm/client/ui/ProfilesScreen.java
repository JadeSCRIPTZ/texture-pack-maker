package com.jadescriptz.tpm.client.ui;

import com.jadescriptz.tpm.client.Workspace;
import com.jadescriptz.tpm.core.Profile;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/** Profile manager: pick, create, rename, duplicate, delete, and import resource packs into new profiles. */
public final class ProfilesScreen extends Screen {
    private record Row(String id, String name, String version, int edited) {}

    private static final int ROW = 30;

    private final Workspace ws;
    private final Screen parent;
    private final Ui ui = new Ui();
    private List<Row> rows = List.of();
    private List<Path> packs = List.of();
    private String selected, shownSelection = "";
    private float listScroll, listTarget, packScroll, packTarget;
    private Rect listBox = new Rect(0, 0, 0, 0), packBox = listBox;
    private Modal modal;
    private final TextField name = new TextField("Profile name", 64, TextField.ANY, v -> {});

    public ProfilesScreen(Workspace ws, Screen parent) {
        super(Component.literal("Profiles"));
        this.ws = ws;
        this.parent = parent;
        this.selected = ws.profileId;
    }

    @Override
    protected void init() {
        refresh();
    }

    private void refresh() {
        try {
            List<Row> next = new ArrayList<>();
            for (String id : ws.store.ids()) {
                Profile p = ws.store.load(id);
                next.add(new Row(id, p.name, p.targetVersion, ws.store.modified(id).size()));
            }
            rows = next;
            if (rows.stream().noneMatch(r -> r.id.equals(selected))) selected = ws.profileId;
            try (Stream<Path> files = Files.list(minecraft.getResourcePackDirectory())) {
                packs = files.filter(p -> !p.getFileName().toString().startsWith("tpm_"))
                        .filter(p -> Files.isDirectory(p) || p.getFileName().toString().endsWith(".zip")).sorted().toList();
            }
        } catch (IOException e) {
            ws.message(e.getMessage(), true);
        }
    }

    private interface Action {
        void run() throws IOException;
    }

    private void run(Action action) {
        try {
            action.run();
        } catch (IOException | IllegalArgumentException e) {
            ws.message(e.getMessage(), true);
        }
        refresh();
        shownSelection = "";
    }

    private void create() {
        run(() -> {
            selected = ws.store.create("New Pack " + (rows.size() + 1));
            ws.message("Profile created", false);
        });
    }

    private void rename() {
        String wanted = name.value().strip();
        if (wanted.isEmpty()) return;
        run(() -> {
            if (selected.equals(ws.profileId)) {
                ws.profile.name = wanted;
                ws.profileChanged();
                ws.save();
            } else {
                ws.store.rename(selected, wanted);
            }
            ws.message("Renamed", false);
        });
    }

    private void duplicate() {
        run(() -> {
            if (ws.save()) selected = ws.store.duplicate(selected);
        });
    }

    private void askDelete() {
        Row row = rows.stream().filter(r -> r.id.equals(selected)).findFirst().orElse(null);
        if (row == null) return;
        modal = new Modal("Delete profile", "Delete \"" + row.name + "\" and its " + row.edited
                + (row.edited == 1 ? " edited texture" : " edited textures") + "? It is moved to the trash folder inside config/texturepackmaker.", "Delete", true, () -> run(() -> {
            if (!ws.save()) return;
            boolean active = selected.equals(ws.profileId);
            ws.store.delete(selected);
            if (active) ws.reload(ws.store.activeId());
            selected = ws.profileId;
            ws.message("Profile moved to trash", false);
        }));
    }

    private void open() {
        if (ws.activate(selected)) onClose();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, width, height, Theme.BG);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        ui.begin(font, mouseX, mouseY);
        ui.blocked = modal != null;

        g.fill(0, 0, width, 24, Theme.PANEL);
        g.fill(0, 23, width, 24, Theme.BORDER);
        ui.button(g, 6, 4, ui.buttonWidth("Back", null), 16, "Back", null, Ui.Style.DEFAULT, false, "Back to the editor|Esc", this::onClose);
        g.text(font, "Profiles", 14 + ui.buttonWidth("Back", null), 8, Theme.TEXT, true);

        int pad = 6, top = 28;
        int lw = Math.max(150, Math.min(230, width * 42 / 100));
        Rect list = new Rect(pad, top, lw, height - top - pad);
        Rect details = new Rect(list.right() + pad, top, width - lw - 3 * pad, 96);
        Rect imports = new Rect(details.x(), details.bottom() + pad, details.w(), height - details.bottom() - 2 * pad);
        drawList(g, list);
        drawDetails(g, details);
        drawImports(g, imports);

        ui.blocked = false;
        if (modal != null) modal.draw(ui, g, width, height, () -> modal = null);
        Toasts.draw(g, font, width - 6, height - 6);
        ui.end(g, width, height);
    }

    private void drawList(GuiGraphicsExtractor g, Rect r) {
        Theme.card(g, r);
        g.text(font, "Your profiles", r.x() + 8, r.y() + 8, Theme.TEXT, false);
        String newLabel = "New";
        int nw = ui.buttonWidth(newLabel, Icon.PLUS);
        ui.button(g, r.right() - nw - 5, r.y() + 4, nw, 16, newLabel, Icon.PLUS, Ui.Style.DEFAULT, false, "Create a profile", this::create);
        listBox = new Rect(r.x() + 4, r.y() + 26, r.w() - 8, r.h() - 30);
        int max = Math.max(0, rows.size() * ROW - listBox.h());
        listTarget = Math.max(0, Math.min(max, listTarget));
        listScroll += (listTarget - listScroll) * Math.min(1f, ui.dt * 18f);
        if (Math.abs(listTarget - listScroll) < 0.5f) listScroll = listTarget;
        int sp = Math.round(listScroll);
        g.enableScissor(listBox.x(), listBox.y(), listBox.right(), listBox.bottom());
        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            int y = listBox.y() + i * ROW - sp;
            if (y + ROW < listBox.y() || y > listBox.bottom()) continue;
            boolean sel = row.id.equals(selected), active = row.id.equals(ws.profileId);
            boolean hov = ui.hovered(listBox.x(), Math.max(y, listBox.y()), listBox.w(), ROW - 2) && ui.mouseY >= listBox.y() && ui.mouseY < listBox.bottom();
            float f = ui.fade(((long) listBox.x() << 40) ^ ((long) i << 20) ^ row.id.hashCode(), hov);
            if (sel) Theme.box(g, listBox.x(), y, listBox.w(), ROW - 2, Theme.ACCENT_DIM, Theme.ACCENT);
            else Theme.rrect(g, listBox.x(), y, listBox.w(), ROW - 2, Theme.lerp(Theme.CONTROL, Theme.HOVER, f));
            Icon.BOX.draw(g, listBox.x() + 8, y + (ROW - 2 - 9) / 2, sel ? Theme.ACCENT_HI : Theme.MUTED);
            int tx = listBox.x() + 24, badge = active ? ui.textWidth("ACTIVE") + 10 : 0;
            ui.text(g, ui.fit(row.name, listBox.w() - 32 - badge), tx, y + 6, Theme.TEXT);
            ui.text(g, row.edited + " edited  -  MC " + row.version, tx, y + 17, Theme.MUTED);
            if (active) {
                Theme.rrect(g, listBox.right() - badge - 5, y + 6, badge, 12, Theme.ACCENT_DIM);
                ui.text(g, "ACTIVE", listBox.right() - badge, y + 8, Theme.ACCENT_HI);
            }
            int clipTop = Math.max(y, listBox.y()), clipH = Math.min(y + ROW - 2, listBox.bottom()) - clipTop;
            if (clipH > 0) ui.click(listBox.x(), clipTop, listBox.w(), clipH, () -> selected = row.id);
        }
        g.disableScissor();
    }

    private void drawDetails(GuiGraphicsExtractor g, Rect r) {
        Theme.card(g, r);
        Row row = rows.stream().filter(x -> x.id.equals(selected)).findFirst().orElse(null);
        if (row == null) return;
        if (!shownSelection.equals(selected)) {
            shownSelection = selected;
            name.set(row.name);
        }
        int x = r.x() + 8, w = r.w() - 16;
        ui.label(g, "Name", x, r.y() + 8);
        int rw = ui.buttonWidth("Rename", null);
        name.draw(ui, g, x, r.y() + 19, w - rw - 4, 16, null);
        ui.button(g, x + w - rw, r.y() + 19, rw, 16, "Rename", null, Ui.Style.DEFAULT, false, null, this::rename);
        ui.text(g, ui.fit(row.edited + (row.edited == 1 ? " edited texture" : " edited textures") + "  -  Minecraft " + row.version, w), x, r.y() + 42, Theme.MUTED);

        int by = r.y() + 58, gap = 4;
        int ow = ui.buttonWidth("Open", Icon.CHECK), dw = ui.buttonWidth("Duplicate", Icon.COPY), xw = ui.buttonWidth("Delete", Icon.TRASH);
        boolean active = selected.equals(ws.profileId);
        ui.button(g, x, by, ow, 20, active ? "Back" : "Open", Icon.CHECK, Ui.Style.PRIMARY, false, "Make this the active profile", this::open);
        ui.button(g, x + ow + gap, by, dw, 20, "Duplicate", Icon.COPY, Ui.Style.DEFAULT, false, "Copy this profile", this::duplicate);
        ui.button(g, x + ow + dw + 2 * gap, by, xw, 20, "Delete", Icon.TRASH, Ui.Style.DANGER, false, "Move this profile to the trash", this::askDelete);
    }

    private void drawImports(GuiGraphicsExtractor g, Rect r) {
        Theme.card(g, r);
        g.text(font, "Import a resource pack", r.x() + 8, r.y() + 8, Theme.TEXT, false);
        ui.text(g, ui.fit("Becomes a new profile. You can also drop a .zip here.", r.w() - 16), r.x() + 8, r.y() + 20, Theme.MUTED);
        packBox = new Rect(r.x() + 4, r.y() + 34, r.w() - 8, r.h() - 38);
        if (packs.isEmpty()) {
            ui.text(g, "No packs in your resourcepacks folder.", packBox.x() + 6, packBox.y() + 6, Theme.FAINT);
            return;
        }
        int rowH = 20, max = Math.max(0, packs.size() * rowH - packBox.h());
        packTarget = Math.max(0, Math.min(max, packTarget));
        packScroll += (packTarget - packScroll) * Math.min(1f, ui.dt * 18f);
        if (Math.abs(packTarget - packScroll) < 0.5f) packScroll = packTarget;
        int sp = Math.round(packScroll);
        g.enableScissor(packBox.x(), packBox.y(), packBox.right(), packBox.bottom());
        for (int i = 0; i < packs.size(); i++) {
            int y = packBox.y() + i * rowH - sp;
            if (y + rowH < packBox.y() || y > packBox.bottom()) continue;
            Path pack = packs.get(i);
            Theme.rrect(g, packBox.x(), y, packBox.w(), rowH - 2, Theme.CONTROL);
            int bw = ui.buttonWidth("Import", Icon.IMPORT);
            ui.text(g, ui.fit(pack.getFileName().toString(), packBox.w() - bw - 20), packBox.x() + 6, y + 5, Theme.TEXT);
            if (y >= packBox.y() - 4 && y + rowH <= packBox.bottom() + 4) {
                ui.button(g, packBox.right() - bw - 2, y + 1, bw, rowH - 4, "Import", Icon.IMPORT, Ui.Style.DEFAULT, false, null, () -> {
                    if (ws.importPack(pack)) selected = ws.profileId;
                    refresh();
                });
            }
        }
        g.disableScissor();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 0) ui.press(event.x(), event.y());
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        return ui.drag(event.x(), event.y());
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        ui.release();
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (modal != null) return true;
        if (packBox.has(x, y)) packTarget -= (float) (scrollY * 20);
        else listTarget -= (float) (scrollY * ROW);
        return true;
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        return ui.focused != null && ui.focused.chars(event.codepoint());
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (modal != null) {
            if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                Modal m = modal;
                modal = null;
                m.action.run();
            } else if (key == GLFW.GLFW_KEY_ESCAPE) {
                modal = null;
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (ui.focused != null) ui.focused = null;
            else onClose();
            return true;
        }
        if (ui.focused != null) {
            boolean enter = key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER;
            boolean handled = ui.focused.key(ui, key, event.modifiers());
            if (enter) rename();
            return handled;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onFilesDrop(List<Path> files) {
        if (!files.isEmpty() && ws.importPack(files.getFirst())) selected = ws.profileId;
        refresh();
    }

    public boolean modalOpen() {
        return modal != null;
    }

    public void askDeleteForTest() {
        askDelete();
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
