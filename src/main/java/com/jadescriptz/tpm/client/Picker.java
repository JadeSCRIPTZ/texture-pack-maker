package com.jadescriptz.tpm.client;

import com.jadescriptz.tpm.client.ui.EditorScreen;
import com.jadescriptz.tpm.core.TextureGuess;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;

import java.io.IOException;
import java.util.HashSet;
import java.util.Set;

/** Opens the editor on the block or mob under the crosshair, or on the held item when aiming at nothing. */
final class Picker {
    static void open(Minecraft mc) {
        try {
            Workspace ws = TpmClient.workspace();
            Set<String> catalog = new HashSet<>(Textures.catalog());
            String id = null, texture = null;
            HitResult hit = mc.hitResult;
            if (hit != null && hit.getType() == HitResult.Type.BLOCK && mc.level != null) {
                BlockHitResult block = (BlockHitResult) hit;
                id = BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(block.getBlockPos()).getBlock()).getPath();
                Direction face = block.getDirection();
                texture = TextureGuess.block(id, face == Direction.UP ? "up" : face == Direction.DOWN ? "down" : "side", catalog);
            } else if (hit != null && hit.getType() == HitResult.Type.ENTITY) {
                id = BuiltInRegistries.ENTITY_TYPE.getKey(((EntityHitResult) hit).getEntity().getType()).getPath();
                texture = TextureGuess.entity(id, catalog);
            } else if (mc.player != null && !mc.player.getMainHandItem().isEmpty()) {
                id = BuiltInRegistries.ITEM.getKey(mc.player.getMainHandItem().getItem()).getPath();
                texture = TextureGuess.item(id, catalog);
            }
            // the exact texture opens, and the search box lists its relatives (top, side, bottom, variants)
            mc.gui.setScreen(new EditorScreen(ws, null, texture, id));
            if (id == null) ws.message("Aim at a block or mob, or hold an item, then press the key", false);
            else if (texture == null) ws.message("No texture found for " + id + ", showing the closest matches", false);
            else ws.message("Editing " + texture.substring(0, texture.length() - 4) + " (" + id + ")", false);
        } catch (IOException | RuntimeException e) {
            TpmClient.LOG.error("Could not open the editor for the target", e);
        }
    }
}
