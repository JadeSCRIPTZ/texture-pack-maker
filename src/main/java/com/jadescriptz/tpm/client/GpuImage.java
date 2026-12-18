package com.jadescriptz.tpm.client;

import com.jadescriptz.tpm.core.PixelCanvas;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/** An image uploaded to the GPU so it can be drawn with one call. Close it when done. */
public final class GpuImage implements AutoCloseable {
    private static int next;
    public final Identifier id;
    public final int width, height;
    private final DynamicTexture texture;

    public GpuImage(PixelCanvas canvas) {
        width = canvas.width;
        height = canvas.height;
        id = Identifier.fromNamespaceAndPath(TpmClient.ID, "dynamic/" + next++);
        texture = new DynamicTexture(id::toString, new NativeImage(width, height, false));
        Minecraft.getInstance().getTextureManager().register(id, texture);
        update(canvas);
    }

    public void update(PixelCanvas canvas) {
        NativeImage image = texture.getPixels();
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) image.setPixel(x, y, canvas.get(x, y));
        }
        texture.upload();
    }

    @Override
    public void close() {
        Minecraft.getInstance().getTextureManager().release(id);
    }
}
