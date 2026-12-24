package com.jadescriptz.tpm.client;

import com.jadescriptz.tpm.client.ui.EditorScreen;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;

/** Entry point: keybind, menu buttons and the autosave tick. */
public final class TpmClient implements ClientModInitializer {
    public static final String ID = "texturepackmaker";
    public static final Logger LOG = LoggerFactory.getLogger(ID);
    private static Workspace workspace;
    public static KeyMapping OPEN_KEY, PICK_KEY;

    /** Created on first use, when the game's resources are ready. */
    public static Workspace workspace() throws IOException {
        if (workspace == null) workspace = new Workspace(Minecraft.getInstance());
        return workspace;
    }

    public static void open(Minecraft mc, Screen parent) {
        try {
            mc.gui.setScreen(new EditorScreen(workspace(), parent));
        } catch (IOException | RuntimeException e) {
            LOG.error("Could not open the texture pack maker", e);
        }
    }

    @Override
    public void onInitializeClient() {
        // own section in Options > Controls > Key Binds
        KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(ID, "main"));
        KeyMapping key = OPEN_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.texturepackmaker.open",
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, category));
        KeyMapping pick = PICK_KEY = KeyMappingHelper.registerKeyMapping(new KeyMapping("key.texturepackmaker.pick",
                InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_J, category));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (key.consumeClick()) open(mc, null);
            while (pick.consumeClick()) Picker.open(mc);
            if (workspace != null) workspace.tick();
        });
        ScreenEvents.AFTER_INIT.register((mc, screen, width, height) -> {
            if (screen instanceof TitleScreen || screen instanceof PauseScreen) {
                Screens.getWidgets(screen).add(Button.builder(Component.translatable("texturepackmaker.open"),
                        b -> open(mc, screen)).bounds(4, 4, 100, 20).build());
            }
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(mc -> {
            if (workspace != null) workspace.save();
        });
    }
}
