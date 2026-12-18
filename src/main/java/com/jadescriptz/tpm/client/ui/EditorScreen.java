package com.jadescriptz.tpm.client.ui;

import com.jadescriptz.tpm.client.GpuImage;
import com.jadescriptz.tpm.client.PackApplier;
import com.jadescriptz.tpm.client.Textures;
import com.jadescriptz.tpm.client.Workspace;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

/** The editor: top bar, asset browser, canvas and the tabbed right sidebar. */
public final class EditorScreen extends Screen {
    private static final int TOP = 20;

    final Workspace ws;
    final Ui ui = new Ui();
    private final Screen parent;
    private final AssetBrowser browser = new AssetBrowser();
    private final CanvasView canvas;
    private final List<SidePanel> tabs = List.of(new ColorPanel(), new PreviewPanel(), new PackPanel());
    private int tab;
    private Rect left, center, right, side;
    private GpuImage live;
    private long liveRevision;

    public EditorScreen(Workspace ws, Screen parent) {
        super(Component.literal("Texture Pack Maker"));
        this.ws = ws;
        this.parent = parent;
        this.canvas = new CanvasView(ws);
    }

    @Override
    protected void init() {
        int lw = Math.max(112, Math.min(180, width * 27 / 100)), rw = Math.max(112, Math.min(160, width * 27 / 100));
        left = new Rect(0, TOP, lw, height - TOP);
        right = new Rect(width - rw, TOP, rw, height - TOP);
        center = new Rect(lw, TOP, width - lw - rw, height - TOP);
        side = new Rect(right.x(), TOP + 17, rw, right.h() - 17);
        browser.init(this, left);
        tabs.get(tab).init(this, side);
    }

    EditBox box(int x, int y, int w, String value, String hint, int maxLength, Consumer<String> changed) {
        EditBox box = new EditBox(font, x, y, w, 14, Component.literal(hint));
        box.setMaxLength(maxLength);
        box.setHint(Component.literal(hint));
        box.setValue(value);
        box.moveCursorToStart(false);
        box.setResponder(changed);
        return addRenderableWidget(box);
    }

    /** The open texture on the GPU, re-uploaded after changes. */
    GpuImage live() {
        if (ws.canvas == null) return null;
        if (live != null && (live.width != ws.canvas.width || live.height != ws.canvas.height)) closeLive();
        if (live == null) {
            live = new GpuImage(ws.canvas);
            liveRevision = ws.revision;
        } else if (liveRevision != ws.revision) {
            live.update(ws.canvas);
            liveRevision = ws.revision;
        }
        return live;
    }

    private void closeLive() {
        if (live != null) live.close();
        live = null;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, width, height, Ui.BG);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        ui.begin(font, mouseX, mouseY);
        g.fill(0, 0, width, TOP - 1, Ui.PANEL);
        g.fill(left.x(), left.y(), left.w() - 1, height, Ui.PANEL);
        g.fill(right.x() + 1, right.y(), width, height, Ui.PANEL);
        drawTopBar(g);
        browser.draw(this, g, left, mouseX, mouseY);
        canvas.draw(this, g, center, mouseX, mouseY);

        int tw = (right.w() - 8) / tabs.size();
        for (int i = 0; i < tabs.size(); i++) {
            int index = i;
            ui.button(g, right.x() + 4 + i * tw, TOP + 2, tw - 1, tabs.get(i).title(), tab == i, () -> {
                tab = index;
                rebuildWidgets();
            });
        }
        tabs.get(tab).draw(this, g, side);

        boolean recent = System.currentTimeMillis() - ws.statusAt < 5000;
        String line = recent ? ws.status : ws.unsaved() ? "Unsaved changes..." : "All changes saved";
        g.text(font, ui.fit(line, center.w() - 8), center.x() + 4, height - 10,
                recent && ws.statusError ? Ui.ERROR : Ui.DIM);
        super.extractRenderState(g, mouseX, mouseY, delta);
    }

    private void drawTopBar(GuiGraphicsExtractor g) {
        ui.button(g, 3, 3, 14, "<", false, this::onClose);
        String profile = ui.fit(ws.profile.name, 76) + " v";
        int pw = ui.buttonWidth(profile);
        ui.button(g, 20, 3, pw, profile, false, this::openProfiles);

        int x = width - 3;
        String[] labels = {"Apply", "Export", "Import", "Save"};
        Runnable[] actions = {() -> PackApplier.apply(ws), () -> PackApplier.exportZip(ws), this::openProfiles, () -> {
            if (ws.save()) ws.message("Saved", false);
        }};
        for (int i = 0; i < labels.length; i++) {
            int w = ui.buttonWidth(labels[i]);
            x -= w;
            ui.button(g, x, 3, w, labels[i], false, actions[i]);
            x -= 2;
        }

        int from = 26 + pw, room = x - from - 4;
        if (room > 30 && ws.texture != null) {
            String name = ws.texture.substring(ws.texture.lastIndexOf('/') + 1, ws.texture.length() - 4);
            String count = " [" + ws.modified.size() + " edited]";
            String label = font.width(name + count) <= room ? name + count : ui.fit(name, room);
            g.text(font, label, from, 6, Ui.TEXT);
        }
    }

    private void openProfiles() {
        if (ws.save()) minecraft.gui.setScreen(new ProfilesScreen(ws, this));
    }

    /** Screen position of a texel's centre, for the in-game test. */
    public int[] canvasPoint(int x, int y) {
        return canvas.pointOf(x, y);
    }

    /** Switches the right sidebar tab, for the in-game test. */
    public void showTab(int index) {
        tab = index;
        rebuildWidgets();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick)) return true;
        setFocused(null);
        if (canvas.press(event.x(), event.y(), event.button())) return true;
        return event.button() == 0 && ui.press(event.x(), event.y());
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (canvas.drag(event.x(), event.y(), dx, dy) || ui.drag(event.x(), event.y())) return true;
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        canvas.release();
        ui.release();
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        return browser.scroll(x, y, scrollY) || canvas.scroll(x, y, scrollY)
                || super.mouseScrolled(x, y, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!(getFocused() instanceof EditBox)) {
            boolean ctrl = (event.modifiers() & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0;
            boolean shift = (event.modifiers() & GLFW.GLFW_MOD_SHIFT) != 0;
            switch (event.key()) {
                case GLFW.GLFW_KEY_Z -> {
                    if (ctrl) {
                        if (shift) ws.redo();
                        else ws.undo();
                        return true;
                    }
                }
                case GLFW.GLFW_KEY_Y -> {
                    if (ctrl) {
                        ws.redo();
                        return true;
                    }
                }
                case GLFW.GLFW_KEY_S -> {
                    if (ctrl) {
                        if (ws.save()) ws.message("Saved", false);
                        return true;
                    }
                }
                case GLFW.GLFW_KEY_B -> { canvas.tool = CanvasView.Tool.PENCIL; return true; }
                case GLFW.GLFW_KEY_E -> { canvas.tool = CanvasView.Tool.ERASER; return true; }
                case GLFW.GLFW_KEY_I -> { canvas.tool = CanvasView.Tool.PICK; return true; }
                case GLFW.GLFW_KEY_F -> { canvas.tool = CanvasView.Tool.FILL; return true; }
                case GLFW.GLFW_KEY_G -> {
                    ws.profile.grid = !ws.profile.grid;
                    ws.profileChanged();
                    return true;
                }
                default -> {
                }
            }
        }
        return super.keyPressed(event);
    }

    /** Drop a .png to replace the open texture, or a .zip/folder to import it as a new profile. */
    @Override
    public void onFilesDrop(List<Path> files) {
        if (files.isEmpty()) return;
        Path file = files.getFirst();
        if (file.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".png")) {
            try {
                if (Files.size(file) > 8 * 1024 * 1024) throw new IOException("file is too large");
                ws.replace(Textures.decode(Files.readAllBytes(file)));
            } catch (IOException e) {
                ws.message("Could not read PNG: " + e.getMessage(), true);
            }
        } else {
            ws.importPack(file);
        }
    }

    @Override
    public void removed() {
        canvas.release();
        ws.save();
        closeLive();
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
