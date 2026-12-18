package com.jadescriptz.tpm.client.ui;

import com.jadescriptz.tpm.client.Workspace;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/** Profile manager: create, rename, duplicate, delete, switch, and import packs. */
public final class ProfilesScreen extends Screen {
    private record Row(String id, String name, int edited) {}

    private final Workspace ws;
    private final Screen parent;
    private final Ui ui = new Ui();
    private List<Row> rows = List.of();
    private List<Path> packs = List.of();
    private String selected;
    private EditBox name;
    private int profileScroll, packScroll;
    private boolean confirmDelete;

    public ProfilesScreen(Workspace ws, Screen parent) {
        super(Component.literal("Profiles"));
        this.ws = ws;
        this.parent = parent;
        this.selected = ws.profileId;
    }

    @Override
    protected void init() {
        refresh();
        name = new EditBox(font, 8, height - 58, width / 2 - 14, 14, Component.literal("Profile name"));
        name.setMaxLength(64);
        name.setHint(Component.literal("Profile name"));
        rows.stream().filter(r -> r.id.equals(selected)).findFirst().ifPresent(r -> name.setValue(r.name));
        addRenderableWidget(name);
    }

    private void refresh() {
        try {
            List<Row> next = new ArrayList<>();
            for (String id : ws.store.ids()) {
                next.add(new Row(id, ws.store.load(id).name, ws.store.modified(id).size()));
            }
            rows = next;
            try (Stream<Path> files = Files.list(minecraft.getResourcePackDirectory())) {
                packs = files.filter(p -> !p.getFileName().toString().startsWith("tpm_"))
                        .filter(p -> Files.isDirectory(p) || p.getFileName().toString().endsWith(".zip"))
                        .sorted().toList();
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
        confirmDelete = false;
        rebuildWidgets();
    }

    private void select(String id) {
        selected = id;
        confirmDelete = false;
        rows.stream().filter(r -> r.id.equals(id)).findFirst().ifPresent(r -> name.setValue(r.name));
    }

    private void create() {
        run(() -> {
            String wanted = name.getValue().isBlank() ? "New Pack" : name.getValue().strip();
            selected = ws.store.create(wanted);
            ws.activate(selected);
        });
    }

    private void rename() {
        String wanted = name.getValue().strip();
        if (wanted.isEmpty()) return;
        run(() -> {
            if (selected.equals(ws.profileId)) {
                ws.profile.name = wanted;
                ws.profileChanged();
                ws.save();
            } else {
                ws.store.rename(selected, wanted);
            }
        });
    }

    private void duplicate() {
        run(() -> {
            if (ws.save()) selected = ws.store.duplicate(selected);
        });
    }

    private void delete() {
        if (!confirmDelete) {
            confirmDelete = true;
            return;
        }
        run(() -> {
            if (!ws.save()) return;
            boolean active = selected.equals(ws.profileId);
            ws.store.delete(selected);
            if (active) ws.reload(ws.store.activeId());
            selected = ws.profileId;
            ws.message("Moved to config/texturepackmaker/trash", false);
        });
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, width, height, Ui.BG);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        ui.begin(font, mouseX, mouseY);
        int half = width / 2, listBottom = height - 64;
        g.text(font, "Profiles", 8, 8, Ui.TEXT);
        g.text(font, ui.fit("Import from resourcepacks (or drop a .zip)", half - 14), half + 6, 8, Ui.TEXT);
        g.fill(6, 20, half - 4, listBottom, Ui.PANEL);
        g.fill(half + 4, 20, width - 6, listBottom, Ui.PANEL);

        int visible = Math.max(1, (listBottom - 24) / 14);
        profileScroll = Math.max(0, Math.min(profileScroll, rows.size() - visible));
        for (int i = profileScroll; i < Math.min(rows.size(), profileScroll + visible); i++) {
            Row r = rows.get(i);
            String label = (r.id.equals(ws.profileId) ? "* " : "") + r.name + " (" + r.edited + " edited)";
            ui.button(g, 8, 22 + (i - profileScroll) * 14, half - 14, label, r.id.equals(selected), () -> select(r.id));
        }
        packScroll = Math.max(0, Math.min(packScroll, packs.size() - visible));
        for (int i = packScroll; i < Math.min(packs.size(), packScroll + visible); i++) {
            Path pack = packs.get(i);
            ui.button(g, half + 6, 22 + (i - packScroll) * 14, width - half - 14, pack.getFileName().toString(), false,
                    () -> {
                        if (ws.importPack(pack)) selected = ws.profileId;
                        rebuildWidgets();
                    });
        }
        if (packs.isEmpty()) g.text(font, "No packs found", half + 10, 26, Ui.DIM);

        int bw = (width - 16) / 5;
        String[] labels = {"New", "Rename", "Duplicate", confirmDelete ? "Sure?" : "Delete", "Switch to"};
        Runnable[] actions = {this::create, this::rename, this::duplicate, this::delete, () -> {
            if (ws.activate(selected)) onClose();
        }};
        for (int i = 0; i < labels.length; i++) {
            ui.button(g, 8 + i * bw, height - 40, bw - 2, labels[i], false, actions[i]);
        }
        ui.button(g, width - 68, height - 20, 60, "Done", false, this::onClose);
        if (System.currentTimeMillis() - ws.statusAt < 5000) {
            g.text(font, ui.fit(ws.status, width - 84), 8, height - 17, ws.statusError ? Ui.ERROR : Ui.DIM);
        }
        super.extractRenderState(g, mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        setFocused(null);
        return event.button() == 0 && ui.press(event.x(), event.y());
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (x < width / 2.0) profileScroll -= (int) Math.signum(scrollY);
        else packScroll -= (int) Math.signum(scrollY);
        return true;
    }

    @Override
    public void onFilesDrop(List<Path> files) {
        if (!files.isEmpty() && ws.importPack(files.getFirst())) selected = ws.profileId;
        rebuildWidgets();
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
