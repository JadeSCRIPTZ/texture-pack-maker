package com.jadescriptz.tpm.client;

import com.jadescriptz.tpm.core.ColorUtil;
import com.jadescriptz.tpm.core.History;
import com.jadescriptz.tpm.core.PackExporter;
import com.jadescriptz.tpm.core.PixelCanvas;
import com.jadescriptz.tpm.core.Profile;
import com.jadescriptz.tpm.client.ui.Toasts;
import com.jadescriptz.tpm.core.ProfileStore;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.PackType;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** The editing session: active profile, open texture, unsaved changes. Survives closing the screen. */
public final class Workspace {
    private static final long AUTOSAVE_MS = 1500;
    private static final int THUMBNAILS = 600;

    public final ProfileStore store;
    public String profileId;
    public Profile profile;
    public String texture;
    public PixelCanvas canvas;
    private PixelCanvas original;
    public int frames = 1, frame;
    /** Bumped on every pixel change so views know when to re-upload. */
    public long revision;
    /** Bumped when the set of modified textures may have changed. */
    public long modifiedRevision;
    public Set<String> modified = new TreeSet<>();
    public float hue, sat, val;
    public String status = "";
    public boolean statusError;
    public long statusAt;
    /** True while the mouse is painting; autosave waits. */
    public boolean stroking;
    /** Bumped when the pack icon changes. */
    public int iconRevision;

    private final Map<String, History> histories = new HashMap<>();
    private boolean canvasDirty, profileDirty;
    private long changedAt;
    private final LinkedHashMap<String, GpuImage> thumbnails = new LinkedHashMap<>(64, 0.75f, true);

    Workspace(Minecraft mc) throws IOException {
        int format = SharedConstants.getCurrentVersion().packVersion(PackType.CLIENT_RESOURCES).major();
        store = new ProfileStore(FabricLoader.getInstance().getConfigDir().resolve(TpmClient.ID),
                SharedConstants.getCurrentVersion().name(), format);
        load(store.activeId());
    }

    public void message(String text, boolean error) {
        status = text;
        statusError = error;
        statusAt = System.currentTimeMillis();
        Toasts.add(text, error);
    }

    private void fail(String what, Exception e) {
        TpmClient.LOG.error(what, e);
        message(what + ": " + e.getMessage(), true);
    }

    private void load(String id) throws IOException {
        profileId = id;
        profile = store.load(id);
        store.setActive(id);
        modified = store.modified(id);
        histories.clear();
        clearThumbnails();
        texture = null;
        canvas = null;
        profileDirty = false;
        canvasDirty = false;
        modifiedRevision++;
        float[] hsv = ColorUtil.toHsv(profile.color);
        hue = hsv[0];
        sat = hsv[1];
        val = hsv[2];
        if (!open(profile.lastTexture)) open("block/stone.png");
    }

    /** Saves the current profile first; refuses to switch if that fails. */
    public boolean activate(String id) {
        if (!save()) return false;
        try {
            load(id);
            message("Profile: " + profile.name, false);
            return true;
        } catch (IOException e) {
            fail("Could not open profile", e);
            return false;
        }
    }

    /** Reloads from disk after the active profile was renamed, deleted or imported into. */
    public void reload(String id) throws IOException {
        load(id);
    }

    public byte[] textureBytes(String rel) throws IOException {
        Path mine = store.textureFile(profileId, rel);
        return Files.exists(mine) ? Files.readAllBytes(mine) : Textures.vanilla(rel);
    }

    private byte[] mcmeta(String rel) throws IOException {
        Path mine = ProfileStore.mcmetaOf(store.textureFile(profileId, rel));
        return Files.exists(mine) ? Files.readAllBytes(mine) : Textures.vanilla(rel + ".mcmeta");
    }

    public boolean open(String rel) {
        if (rel.equals(texture) && canvas != null) return true;
        if (!save()) return false;
        try {
            byte[] bytes = textureBytes(rel);
            if (bytes == null) throw new IOException("no such texture");
            PixelCanvas next = Textures.decode(bytes);
            byte[] vanilla = Textures.vanilla(rel);
            original = vanilla == null ? null : Textures.decode(vanilla);
            byte[] meta = mcmeta(rel);
            boolean animated = meta != null && new String(meta).contains("\"animation\"")
                    && next.height > next.width && next.height % next.width == 0;
            texture = rel;
            canvas = next;
            frames = animated ? next.height / next.width : 1;
            setFrame(0);
            profile.lastTexture = rel;
            profileDirty = true;
            return true;
        } catch (IOException | IllegalArgumentException e) {
            fail("Could not open " + rel, e);
            return false;
        }
    }

    public PixelCanvas original() {
        return original;
    }

    public boolean differsFromOriginal() {
        return original != null && canvas != null && (original.width != canvas.width
                || original.height != canvas.height || !Arrays.equals(original.px, canvas.px));
    }

    public Path iconFile() {
        return store.dir(profileId).resolve("icon.png");
    }

    public void flipHorizontal() {
        if (canvas == null) return;
        history().record(canvas.px);
        canvas.flipHorizontal();
        edited();
    }

    public void flipVertical() {
        if (canvas == null) return;
        history().record(canvas.px);
        canvas.flipVertical();
        edited();
    }

    public void rotate() {
        if (canvas == null) return;
        if (!canvas.canRotate()) {
            message("Only square textures can be rotated", true);
            return;
        }
        history().record(canvas.px);
        canvas.rotateClockwise();
        edited();
    }

    public int frameHeight() {
        return canvas.height / frames;
    }

    public void setFrame(int f) {
        frame = Math.floorMod(f, frames);
        canvas.clip(frame * frameHeight(), (frame + 1) * frameHeight());
        revision++;
    }

    public History history() {
        return histories.computeIfAbsent(texture, k -> new History());
    }

    /** Call after changing canvas pixels. */
    public void edited() {
        canvasDirty = true;
        changedAt = System.currentTimeMillis();
        revision++;
    }

    public void profileChanged() {
        profileDirty = true;
        changedAt = System.currentTimeMillis();
    }

    public void undo() {
        if (canvas != null && history().undo(canvas.px)) edited();
    }

    public void redo() {
        if (canvas != null && history().redo(canvas.px)) edited();
    }

    /** Back to the vanilla pixels. */
    public void reset() {
        if (canvas == null) return;
        if (original == null) {
            message("No vanilla version of this texture", true);
        } else if (original.width == canvas.width && original.height == canvas.height) {
            history().record(canvas.px);
            System.arraycopy(original.px, 0, canvas.px, 0, canvas.px.length);
            edited();
        } else {
            replace(original);
        }
    }

    /** Tints every visible pixel of the current frame with the selected colour. */
    public void recolor() {
        if (canvas == null) return;
        history().record(canvas.px);
        for (int y = 0; y < canvas.height; y++) {
            for (int x = 0; x < canvas.width; x++) {
                if (canvas.inside(x, y)) canvas.px[y * canvas.width + x] = ColorUtil.recolor(canvas.get(x, y), profile.color);
            }
        }
        useColor();
        edited();
    }

    /** Swaps in a whole new image (dropped PNG). Undo only works when the size matches. */
    public void replace(PixelCanvas next) {
        if (canvas == null) return;
        if (next.width == canvas.width && next.height == canvas.height) {
            history().record(canvas.px);
            System.arraycopy(next.px, 0, canvas.px, 0, canvas.px.length);
        } else {
            histories.remove(texture);
            canvas = new PixelCanvas(next.width, next.height, next.px.clone());
            frames = 1;
            setFrame(0);
        }
        edited();
    }

    public void setColor(int argb) {
        float[] hsv = ColorUtil.toHsv(argb);
        if (hsv[1] > 0) hue = hsv[0];
        sat = hsv[1];
        val = hsv[2];
        profile.color = argb | 0xFF000000;
        profileChanged();
    }

    public void setHsv(float h, float s, float v) {
        hue = h;
        sat = s;
        val = v;
        profile.color = ColorUtil.hsv(h, s, v);
        profileChanged();
    }

    public void useColor() {
        Integer c = profile.color;
        profile.recentColors.remove(c);
        profile.recentColors.addFirst(c);
        while (profile.recentColors.size() > 24) profile.recentColors.removeLast();
        profileChanged();
    }

    public void tick() {
        if ((canvasDirty || profileDirty) && !stroking && System.currentTimeMillis() - changedAt > AUTOSAVE_MS) save();
    }

    public boolean unsaved() {
        return canvasDirty || profileDirty;
    }

    /** Returns false (and keeps the changes in memory) if the disk write failed. */
    public boolean save() {
        try {
            if (canvasDirty && canvas != null) {
                boolean vanilla = original != null && original.width == canvas.width
                        && Arrays.equals(original.px, canvas.px);
                if (vanilla) store.removeTexture(profileId, texture);
                else store.writeTexture(profileId, texture, Textures.encode(canvas), mcmeta(texture));
                canvasDirty = false;
                forgetThumbnail(texture);
                modified = store.modified(profileId);
                modifiedRevision++;
            }
            if (profileDirty) {
                store.save(profileId, profile);
                profileDirty = false;
            }
            return true;
        } catch (IOException e) {
            changedAt = System.currentTimeMillis();
            fail("Save failed", e);
            return false;
        }
    }

    /** Cached preview of a texture as this profile has it, or null if it cannot be read. */
    public GpuImage thumbnail(String rel) {
        GpuImage cached = thumbnails.get(rel);
        if (cached != null || thumbnails.containsKey(rel)) return cached;
        try {
            byte[] bytes = textureBytes(rel);
            if (bytes != null) cached = new GpuImage(Textures.decode(bytes));
        } catch (IOException | IllegalArgumentException e) {
            TpmClient.LOG.warn("No preview for {}", rel, e);
        }
        thumbnails.put(rel, cached);
        if (thumbnails.size() > THUMBNAILS) {
            var eldest = thumbnails.entrySet().iterator();
            GpuImage old = eldest.next().getValue();
            eldest.remove();
            if (old != null) old.close();
        }
        return cached;
    }

    /** True once a preview was tried for this texture (even if it could not be read). */
    public boolean hasThumbnail(String rel) {
        return thumbnails.containsKey(rel);
    }

    private void forgetThumbnail(String rel) {
        GpuImage old = thumbnails.remove(rel);
        if (old != null) old.close();
    }

    private void clearThumbnails() {
        thumbnails.values().forEach(t -> { if (t != null) t.close(); });
        thumbnails.clear();
    }

    public void setIconFromTexture() {
        if (canvas == null) return;
        try {
            int size = 128, fh = frameHeight();
            int[] px = new int[size * size];
            for (int y = 0; y < size; y++) {
                for (int x = 0; x < size; x++) {
                    px[y * size + x] = canvas.get(x * canvas.width / size, frame * fh + y * fh / size);
                }
            }
            Files.write(iconFile(), Textures.encode(new PixelCanvas(size, size, px)));
            iconRevision++;
            message("Pack icon set", false);
        } catch (IOException e) {
            fail("Could not set icon", e);
        }
    }

    /** Imports a pack into a new profile, so no existing work is overwritten. */
    public boolean importPack(Path pack) {
        if (!save()) return false;
        try {
            PackExporter.Imported in = PackExporter.read(pack);
            if (in.textures().isEmpty()) throw new IOException("no minecraft textures in this pack");
            String name = pack.getFileName().toString().replaceAll("(?i)\\.zip$", "");
            String id = store.create(name);
            Profile p = store.load(id);
            p.description = in.description();
            p.lastTexture = in.textures().keySet().iterator().next();
            store.save(id, p);
            for (var t : in.textures().entrySet()) {
                byte[] meta = in.mcmeta().get(t.getKey());
                if (meta == null) meta = Textures.vanilla(t.getKey() + ".mcmeta");
                store.writeTexture(id, t.getKey(), t.getValue(), meta);
            }
            load(id);
            message("Imported " + in.textures().size() + " textures into " + name, false);
            return true;
        } catch (IOException | IllegalArgumentException e) {
            fail("Import failed", e);
            return false;
        }
    }
}
