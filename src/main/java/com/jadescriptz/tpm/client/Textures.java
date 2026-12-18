package com.jadescriptz.tpm.client;

import com.jadescriptz.tpm.core.PixelCanvas;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.IoSupplier;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Vanilla textures (never the ones overridden by enabled packs) and PNG conversion. */
public final class Textures {
    private static final int MAX_PIXELS = 1024 * 1024;
    private static List<String> catalog;

    /** Paths like "block/stone.png". */
    public static List<String> catalog() {
        if (catalog == null) {
            List<String> found = new ArrayList<>();
            Minecraft.getInstance().getVanillaPackResources().listResources(PackType.CLIENT_RESOURCES, "minecraft",
                    "textures", (id, data) -> {
                        if (id.getPath().endsWith(".png")) found.add(id.getPath().substring("textures/".length()));
                    });
            Collections.sort(found);
            catalog = found;
        }
        return catalog;
    }

    /** Null when vanilla has no such file. */
    public static byte[] vanilla(String relWithExtension) throws IOException {
        IoSupplier<InputStream> data = Minecraft.getInstance().getVanillaPackResources().getResource(
                PackType.CLIENT_RESOURCES, Identifier.withDefaultNamespace("textures/" + relWithExtension));
        if (data == null) return null;
        try (InputStream in = data.get()) {
            return in.readAllBytes();
        }
    }

    public static PixelCanvas decode(byte[] png) throws IOException {
        try (NativeImage image = NativeImage.read(png)) {
            int w = image.getWidth(), h = image.getHeight();
            if ((long) w * h > MAX_PIXELS) throw new IOException("image is too large: " + w + "x" + h);
            int[] px = new int[w * h];
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) px[y * w + x] = image.getPixel(x, y);
            }
            return new PixelCanvas(w, h, px);
        }
    }

    public static byte[] encode(PixelCanvas canvas) throws IOException {
        Path tmp = Files.createTempFile("tpm", ".png");
        try (NativeImage image = new NativeImage(canvas.width, canvas.height, false)) {
            for (int y = 0; y < canvas.height; y++) {
                for (int x = 0; x < canvas.width; x++) image.setPixel(x, y, canvas.get(x, y));
            }
            image.writeToFile(tmp);
            return Files.readAllBytes(tmp);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
