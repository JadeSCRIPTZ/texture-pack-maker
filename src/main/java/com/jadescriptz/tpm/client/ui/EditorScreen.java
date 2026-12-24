package com.jadescriptz.tpm.client.ui;

import com.jadescriptz.tpm.client.GpuImage;
import com.jadescriptz.tpm.client.PackApplier;
import com.jadescriptz.tpm.client.Textures;
import com.jadescriptz.tpm.client.TpmClient;
import com.jadescriptz.tpm.client.Workspace;
import com.jadescriptz.tpm.core.PixelCanvas;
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
import java.util.Locale;

/** The editor: top bar, asset browser, canvas, tabbed sidebar and status bar. */
public final class EditorScreen extends Screen {
    static final int TOP = 24, STATUS = 13, M = 3;
    private static final String[][] HELP = {{"B", "Pencil"}, {"E", "Eraser"}, {"I", "Eyedropper"}, {"F", "Fill"},
            {"L", "Line"}, {"R", "Rectangle"}, {"Shift+R", "Filled rectangle"}, {"H / V", "Flip H / V"},
            {"T", "Rotate 90 degrees"}, {"G", "Pixel grid"}, {"Hold O", "Show the original"}, {"Ctrl+Z", "Undo"},
            {"Ctrl+Y", "Redo"}, {"Ctrl+S", "Save"}, {"Right click", "Pick a colour"}, {"Middle drag", "Pan"},
            {"Wheel", "Zoom"}, {"", "Edit target"}};

    final Workspace ws;
    final Ui ui = new Ui();
    private final Screen parent;
    private final AssetBrowser browser = new AssetBrowser();
    private final CanvasView canvas;
    private final List<SidePanel> tabs;
    private int tab;
    private Rect left = new Rect(0, 0, 0, 0), center = left, right = left;
    private boolean profileMenu, help;
    private int menuX;
    private List<String[]> menuRows = List.of();
    private Modal modal;
    private GpuImage live, originalImage;
    private long liveRevision;
    private String originalKey = "";

    public EditorScreen(Workspace ws, Screen parent) {
        this(ws, parent, null, null);
    }

    /** {@code texture} opens that file; {@code search} fills the search box (used when a guess found nothing). */
    public EditorScreen(Workspace ws, Screen parent, String texture, String search) {
        super(Component.literal("Texture Pack Maker"));
        this.ws = ws;
        this.parent = parent;
        this.canvas = new CanvasView(ws);
        this.tabs = List.of(new ColorPanel(ws), new PreviewPanel(), new PackPanel(ws));
        if (texture != null) ws.open(texture);
        if (search != null) {
            ws.profile.category = "All";
            browser.search(search);
        }
    }

    private void layout() {
        int bodyY = TOP + M, bodyH = height - TOP - STATUS - 2 * M;
        int lw = Math.max(108, Math.min(170, width * 26 / 100)), rw = Math.max(112, Math.min(160, width * 27 / 100));
        left = new Rect(M, bodyY, lw, bodyH);
        right = new Rect(width - M - rw, bodyY, rw, bodyH);
        center = new Rect(left.right() + M, bodyY, right.x() - M - left.right() - M, bodyH);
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

    /** The vanilla version of the open texture, or null when there is none. */
    GpuImage originalImage() {
        PixelCanvas o = ws.original();
        if (o == null) return null;
        String key = ws.profileId + "/" + ws.texture + "/" + o.width + "x" + o.height;
        if (!key.equals(originalKey)) {
            if (originalImage != null) originalImage.close();
            originalImage = new GpuImage(o);
            originalKey = key;
        }
        return originalImage;
    }

    private void closeLive() {
        if (live != null) live.close();
        live = null;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        g.fill(0, 0, width, height, Theme.BG);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        ui.begin(font, mouseX, mouseY);
        layout();
        ui.blocked = modal != null || profileMenu || help;
        drawTopBar(g);
        Theme.card(g, left);
        browser.draw(this, g, left);
        Theme.card(g, center);
        canvas.draw(this, g, center);
        Theme.card(g, right);
        drawSidebar(g);
        drawStatusBar(g);
        ui.blocked = false;

        if (profileMenu) drawProfileMenu(g);
        if (help) drawHelp(g);
        if (modal != null) modal.draw(ui, g, width, height, () -> modal = null);
        Toasts.draw(g, font, width - 6, height - STATUS - 4);
        ui.end(g, width, height);
    }

    private void drawTopBar(GuiGraphicsExtractor g) {
        g.fill(0, 0, width, TOP, Theme.PANEL);
        g.fill(0, TOP - 1, width, TOP, Theme.BORDER);
        int x = 8;
        Icon.LOGO.draw(g, x, 8, Theme.ACCENT);
        x += 15;
        if (width >= 560) {
            g.text(font, "Texture Pack Maker", x, 8, Theme.TEXT, true);
            x += font.width("Texture Pack Maker") + 12;
        }
        String name = ui.fit(ws.profile.name, 74);
        int cw = 9 + 4 + font.width(name) + 32;
        menuX = x;
        ui.button(g, x, 4, cw, 16, name, Icon.BOX, Ui.Style.DEFAULT, profileMenu, "Switch profile", this::toggleMenu);
        Icon.CHEVRON.draw(g, x + cw - 14, 8, Theme.MUTED);
        int crumbX = x + cw + 10;

        boolean wide = width >= 560;
        int rx = width - 6;
        String apply = "Apply";
        int aw = ui.buttonWidth(apply, Icon.PLAY);
        rx -= aw;
        ui.button(g, rx, 4, aw, 16, apply, Icon.PLAY, Ui.Style.PRIMARY, false, "Write the pack, enable it and reload", () -> PackApplier.apply(ws));
        rx -= 4;
        rx = topButton(g, rx, wide ? "Export" : null, Icon.EXPORT, "Export a .zip you can share", () -> PackApplier.exportZip(ws));
        rx = topButton(g, rx, wide ? "Import" : null, Icon.IMPORT, "Import a resource pack or manage profiles", this::openProfiles);
        int sx = rx - 18;
        ui.iconButton(g, sx, 4, 18, Icon.SAVE, Ui.Style.DEFAULT, false, "Save now|Ctrl+S", () -> {
            if (ws.save()) ws.message("Saved", false);
        });
        if (ws.unsaved()) g.fill(sx + 12, 5, sx + 16, 9, Theme.WARN);
        ui.iconButton(g, sx - 20, 4, 18, Icon.HELP, Ui.Style.GHOST, false, "Shortcuts|F1", () -> help = true);
        int room = sx - 24 - crumbX;
        if (room > 40 && ws.texture != null) drawBreadcrumb(g, crumbX, room);
    }

    private int topButton(GuiGraphicsExtractor g, int rx, String label, Icon icon, String tip, Runnable action) {
        int w = label == null ? 18 : ui.buttonWidth(label, icon);
        rx -= w;
        ui.button(g, rx, 4, w, 16, label, icon, Ui.Style.DEFAULT, false, tip, action);
        return rx - 4;
    }

    private void drawBreadcrumb(GuiGraphicsExtractor g, int x, int room) {
        String rel = ws.texture;
        String[] cat = {"Blocks", "block/", "Items", "item/", "Entity", "entity/", "GUI", "gui/", "Env", "environment/"};
        String category = "Other", path = rel;
        for (int i = 0; i < cat.length; i += 2) {
            if (rel.startsWith(cat[i + 1])) {
                category = cat[i];
                path = rel.substring(cat[i + 1].length());
                break;
            }
        }
        path = path.substring(0, path.length() - 4);
        String badge = ws.modified.isEmpty() ? null : ws.modified.size() + " edited";
        int badgeW = badge == null ? 0 : font.width(badge) + 14;
        ui.text(g, category, x, 8, Theme.FAINT);
        int px = x + font.width(category) + 6;
        ui.text(g, ">", px, 8, Theme.FAINT);
        px += 11;
        boolean badgeFits = badge != null && px - x + font.width(path) + 8 + badgeW <= room;
        String shown = ui.fit(path, Math.max(20, room - (px - x)));
        ui.text(g, shown, px, 8, Theme.TEXT);
        if (badgeFits) {
            int bx = px + font.width(shown) + 8;
            Theme.rrect(g, bx, 5, badgeW, 14, Theme.ACCENT_DIM);
            g.fill(bx + 5, 10, bx + 8, 13, Theme.ACCENT);
            ui.text(g, badge, bx + 11, 8, Theme.ACCENT_HI);
        }
    }

    private void drawSidebar(GuiGraphicsExtractor g) {
        int tabW = (right.w() - 8) / tabs.size();
        boolean labels = tabW >= 52;
        for (int i = 0; i < tabs.size(); i++) {
            int index = i;
            SidePanel p = tabs.get(i);
            ui.button(g, right.x() + 4 + i * tabW, right.y() + 4, tabW - 2, 16, labels ? p.title() : null, p.icon(),
                    Ui.Style.DEFAULT, tab == i, p.title(), () -> showTab(index));
        }
        ui.rule(g, right.x() + 4, right.y() + 24, right.w() - 8);
        tabs.get(tab).draw(this, g, new Rect(right.x() + 5, right.y() + 29, right.w() - 10, right.h() - 33));
    }

    private void drawStatusBar(GuiGraphicsExtractor g) {
        int y = height - STATUS;
        g.fill(0, y, width, height, Theme.PANEL);
        g.fill(0, y, width, y + 1, Theme.BORDER);
        boolean unsaved = ws.unsaved();
        g.fill(7, y + 5, 10, y + 8, unsaved ? Theme.WARN : Theme.ACCENT);
        ui.text(g, unsaved ? "Unsaved changes" : "All changes saved", 14, y + 3, Theme.MUTED);
        String info = canvas.hoverInfo();
        if (info != null && width >= 330) ui.text(g, info, (width - font.width(info)) / 2, y + 3, Theme.TEXT);
        String size = canvas.sizeInfo();
        ui.text(g, size, width - 8 - font.width(size), y + 3, Theme.MUTED);
    }

    private void toggleMenu() {
        profileMenu = !profileMenu;
        if (!profileMenu) return;
        List<String[]> rows = new ArrayList<>();
        try {
            for (String id : ws.store.ids()) {
                Profile p = ws.store.load(id);
                rows.add(new String[]{id, p.name, String.valueOf(ws.store.modified(id).size())});
            }
        } catch (IOException e) {
            ws.message("Could not list profiles: " + e.getMessage(), true);
        }
        menuRows = rows;
    }

    private void drawProfileMenu(GuiGraphicsExtractor g) {
        int rowH = 17, w = 180, n = menuRows.size();
        int h = 8 + n * rowH + 5 + 2 * rowH;
        int x = Math.max(4, Math.min(menuX, width - w - 4)), y = TOP + 2;
        ui.area(0, 0, width, height, (mx, my, pressed) -> {
            if (pressed) profileMenu = false;
        });
        Theme.shadow(g, x, y, w, h);
        Theme.box(g, x, y, w, h, Theme.PANEL2, Theme.BORDER);
        int ry = y + 4;
        for (String[] row : menuRows) {
            boolean active = row[0].equals(ws.profileId);
            menuRow(g, x + 4, ry, w - 8, rowH - 1, active ? Icon.CHECK : null, row[1], row[2].equals("0") ? null : row[2] + " edited", active,
                    () -> {
                        profileMenu = false;
                        if (!active) ws.activate(row[0]);
                    });
            ry += rowH;
        }
        ui.rule(g, x + 6, ry + 1, w - 12);
        ry += 5;
        menuRow(g, x + 4, ry, w - 8, rowH - 1, Icon.PLUS, "New profile", null, false, () -> {
            profileMenu = false;
            try {
                String id = ws.store.create("New Pack " + (menuRows.size() + 1));
                ws.activate(id);
            } catch (IOException e) {
                ws.message("Could not create profile: " + e.getMessage(), true);
            }
        });
        menuRow(g, x + 4, ry + rowH, w - 8, rowH - 1, Icon.IMPORT, "Manage and import...", null, false, () -> {
            profileMenu = false;
            openProfiles();
        });
    }

    private void menuRow(GuiGraphicsExtractor g, int x, int y, int w, int h, Icon icon, String text, String right, boolean active, Runnable action) {
        boolean hov = ui.hovered(x, y, w, h);
        float f = ui.fade(((long) x << 40) ^ ((long) y << 20) ^ text.hashCode(), hov);
        Theme.rrect(g, x, y, w, h, active ? Theme.ACCENT_DIM : Theme.lerp(0x00000000, Theme.HOVER, f));
        if (icon != null) icon.draw(g, x + 5, y + (h - 9) / 2, active ? Theme.ACCENT_HI : Theme.MUTED);
        int rw = right == null ? 0 : font.width(right) + 6;
        ui.text(g, ui.fit(text, w - 22 - rw), x + 19, y + (h - 8) / 2, active ? Theme.ACCENT_HI : Theme.TEXT);
        if (right != null) ui.text(g, right, x + w - 5 - font.width(right), y + (h - 8) / 2, Theme.MUTED);
        ui.click(x, y, w, h, action);
    }

    private void drawHelp(GuiGraphicsExtractor g) {
        g.fill(0, 0, width, height, 0xB0000000);
        ui.area(0, 0, width, height, (mx, my, pressed) -> {
            if (pressed) help = false;
        });
        int rows = (HELP.length + 1) / 2, w = Math.min(330, width - 16), h = 34 + rows * 12 + 24;
        int x = (width - w) / 2, y = Math.max(4, (height - h) / 2);
        Theme.shadow(g, x, y, w, h);
        Theme.box(g, x, y, w, h, Theme.PANEL, Theme.BORDER);
        g.text(font, "Shortcuts", x + 10, y + 9, Theme.TEXT, true);
        ui.text(g, "Esc or click to close", x + w - 10 - font.width("Esc or click to close"), y + 9, Theme.FAINT);
        ui.rule(g, x + 8, y + 22, w - 16);
        int col = (w - 20) / 2;
        String pickKey = TpmClient.PICK_KEY == null ? "J" : TpmClient.PICK_KEY.getTranslatedKeyMessage().getString();
        for (int i = 0; i < HELP.length; i++) {
            String keyLabel = HELP[i][0].isEmpty() ? pickKey + " in game" : HELP[i][0];
            int cx = x + 10 + (i / rows) * col, cy = y + 29 + (i % rows) * 12;
            int kw = font.width(keyLabel) + 8;
            Theme.rrect(g, cx, cy - 1, kw, 11, Theme.CONTROL);
            ui.text(g, keyLabel, cx + 4, cy, Theme.ACCENT_HI);
            ui.text(g, ui.fit(HELP[i][1], col - kw - 12), cx + kw + 5, cy, Theme.MUTED);
        }
        ui.text(g, ui.fit("Change keys in Options > Controls > Key Binds > Texture Pack Maker", w - 20), x + 10, y + h - 14, Theme.FAINT);
    }

    private void openProfiles() {
        if (ws.save()) minecraft.gui.setScreen(new ProfilesScreen(ws, this));
    }

    /** Asks before throwing away the player's version of the open texture. */
    public void requestReset() {
        if (ws.canvas == null) return;
        if (ws.original() == null) {
            ws.message("This texture has no original version", true);
            return;
        }
        if (!ws.differsFromOriginal()) {
            ws.message("This is already the original texture", false);
            return;
        }
        String name = ws.texture.substring(ws.texture.lastIndexOf('/') + 1, ws.texture.length() - 4);
        modal = new Modal("Reset texture", "Replace your version of " + name + " with the original Minecraft texture?",
                "Reset", true, ws::reset);
    }

    // ---- hooks used by the in-game test ----

    public int[] canvasPoint(int x, int y) {
        return canvas.pointOf(x, y);
    }

    public void showTab(int index) {
        tab = index;
        ui.focused = null;
    }

    public void showProfileMenu() {
        profileMenu = false;
        toggleMenu();
    }

    public void showHelp() {
        help = true;
    }

    public void closeOverlays() {
        profileMenu = false;
        help = false;
        modal = null;
    }

    public boolean modalOpen() {
        return modal != null;
    }

    public boolean comparing() {
        return canvas.showingOriginal();
    }

    public void focusSearch() {
        browser.focusSearch(ui);
    }

    public int pendingThumbnails() {
        return browser.pendingThumbnails();
    }

    public int visibleTextureCount() {
        return browser.shownCount();
    }

    // ---- input ----

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double x = event.x(), y = event.y();
        if (modal != null || profileMenu || help) {
            if (event.button() == 0) ui.press(x, y);
            return true;
        }
        if (event.button() == 0 && ui.press(x, y)) return true;
        ui.focused = null;
        return canvas.press(x, y, event.button());
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (modal != null || profileMenu || help) return true;
        if (ui.drag(event.x(), event.y())) return true;
        return canvas.drag(event.x(), event.y(), dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        canvas.release();
        ui.release();
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (modal != null || profileMenu || help) return true;
        return browser.scroll(x, y, scrollY) || canvas.scroll(x, y, scrollY);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        return ui.focused != null && ui.focused.chars(event.codepoint());
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        if (event.key() == GLFW.GLFW_KEY_O) canvas.comparing = false;
        return super.keyReleased(event);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key(), mods = event.modifiers();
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
        if (help) {
            help = false;
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (profileMenu) profileMenu = false;
            else if (ui.focused != null) ui.focused = null;
            else onClose();
            return true;
        }
        if (ui.focused != null) return ui.focused.key(ui, key, mods);
        if (profileMenu) return true;

        boolean ctrl = (mods & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0, shift = (mods & GLFW.GLFW_MOD_SHIFT) != 0;
        if (ctrl) {
            switch (key) {
                case GLFW.GLFW_KEY_Z -> {
                    if (shift) ws.redo();
                    else ws.undo();
                    return true;
                }
                case GLFW.GLFW_KEY_Y -> {
                    ws.redo();
                    return true;
                }
                case GLFW.GLFW_KEY_S -> {
                    if (ws.save()) ws.message("Saved", false);
                    return true;
                }
                default -> {
                    return super.keyPressed(event);
                }
            }
        }
        switch (key) {
            case GLFW.GLFW_KEY_B -> canvas.tool = CanvasView.Tool.PENCIL;
            case GLFW.GLFW_KEY_E -> canvas.tool = CanvasView.Tool.ERASER;
            case GLFW.GLFW_KEY_I -> canvas.tool = CanvasView.Tool.PICK;
            case GLFW.GLFW_KEY_F -> canvas.tool = CanvasView.Tool.FILL;
            case GLFW.GLFW_KEY_L -> canvas.tool = CanvasView.Tool.LINE;
            case GLFW.GLFW_KEY_R -> canvas.tool = shift ? CanvasView.Tool.RECT_FILL : CanvasView.Tool.RECT;
            case GLFW.GLFW_KEY_H -> ws.flipHorizontal();
            case GLFW.GLFW_KEY_V -> ws.flipVertical();
            case GLFW.GLFW_KEY_T -> ws.rotate();
            case GLFW.GLFW_KEY_O -> canvas.comparing = true;
            case GLFW.GLFW_KEY_F1 -> help = true;
            case GLFW.GLFW_KEY_G -> {
                ws.profile.grid = !ws.profile.grid;
                ws.profileChanged();
            }
            default -> {
                return super.keyPressed(event);
            }
        }
        return true;
    }

    /** Drop a .png to replace the open texture, or a .zip/folder to import it as a new profile. */
    @Override
    public void onFilesDrop(List<Path> files) {
        if (files.isEmpty()) return;
        Path file = files.getFirst();
        if (file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".png")) {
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
        canvas.comparing = false;
        ws.save();
        closeLive();
        if (originalImage != null) originalImage.close();
        originalImage = null;
        originalKey = "";
        tabs.forEach(SidePanel::close);
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
