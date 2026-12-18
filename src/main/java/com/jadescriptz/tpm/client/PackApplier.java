package com.jadescriptz.tpm.client;

import com.jadescriptz.tpm.core.PackExporter;
import com.jadescriptz.tpm.core.ProfileStore;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.repository.PackRepository;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;

/** Writes the active profile out as a resource pack, and optionally turns it on in game. */
public final class PackApplier {
    private static final String OURS = "tpm_";

    public static void exportZip(Workspace ws) {
        if (!ws.save()) return;
        Minecraft mc = Minecraft.getInstance();
        try {
            String dir = ws.profile.exportDir.strip();
            Path folder = dir.isEmpty() ? mc.getResourcePackDirectory() : mc.gameDirectory.toPath().resolve(dir);
            Path zip = folder.resolve(ProfileStore.slug(ws.profile.name) + ".zip");
            PackExporter.zip(PackExporter.files(ws.store, ws.profileId), zip);
            ws.message("Exported " + zip.getFileName(), false);
        } catch (IOException | IllegalArgumentException e) {
            TpmClient.LOG.error("Export failed", e);
            ws.message("Export failed: " + e.getMessage(), true);
        }
    }

    /**
     * Exports as a folder pack (zips stay locked by the game on Windows while enabled),
     * enables it on top and reloads resources.
     */
    public static void apply(Workspace ws) {
        if (!ws.save()) return;
        Minecraft mc = Minecraft.getInstance();
        try {
            String name = OURS + ws.profileId, packId = "file/" + name;
            PackExporter.folder(PackExporter.files(ws.store, ws.profileId), mc.getResourcePackDirectory().resolve(name));
            PackRepository repo = mc.getResourcePackRepository();
            repo.reload();
            if (!repo.isAvailable(packId)) throw new IOException("the game did not detect the exported pack");
            boolean alreadyOn = mc.options.resourcePacks.contains(packId);
            // only one profile of ours at a time, otherwise their textures would mix
            for (String other : List.copyOf(repo.getSelectedIds())) {
                if (other.startsWith("file/" + OURS) && !other.equals(packId)) repo.removePack(other);
            }
            repo.addPack(packId);
            mc.options.updateResourcePacks(repo);
            // updateResourcePacks only reloads when the list changed
            if (alreadyOn) mc.reloadResourcePacks();
            ws.message("Applied " + ws.profile.name, false);
        } catch (IOException | IllegalArgumentException e) {
            TpmClient.LOG.error("Apply failed", e);
            ws.message("Apply failed: " + e.getMessage(), true);
        }
    }
}
