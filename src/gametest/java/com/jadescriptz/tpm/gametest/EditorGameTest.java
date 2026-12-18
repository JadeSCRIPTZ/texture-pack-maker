package com.jadescriptz.tpm.gametest;

import com.jadescriptz.tpm.client.PackApplier;
import com.jadescriptz.tpm.client.Textures;
import com.jadescriptz.tpm.client.TpmClient;
import com.jadescriptz.tpm.client.Workspace;
import com.jadescriptz.tpm.client.ui.EditorScreen;
import com.jadescriptz.tpm.client.ui.ProfilesScreen;
import com.jadescriptz.tpm.core.ProfileStore;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Path;

/** Drives the real client with mouse and keyboard: paint, undo, apply, switch profiles, import. */
@SuppressWarnings("UnstableApiUsage")
public class EditorGameTest implements FabricClientGameTest {
    private static final int MAGENTA = 0xFFFF00FF;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        ctx.waitForScreen(TitleScreen.class);
        ctx.clickScreenButton("texturepackmaker.open");
        ctx.waitForScreen(EditorScreen.class);
        ctx.waitTicks(10);
        ctx.takeScreenshot("01-editor");

        onClient(ctx, mc -> {
            Workspace ws = workspace();
            check(ws.open("block/stone.png"), "open stone");
            ws.setColor(MAGENTA);
        });
        ctx.waitTicks(5);

        cursorTo(ctx, 3, 4);
        ctx.getInput().pressMouse(0);
        ctx.waitTicks(5);
        check(pixel(ctx, 3, 4) == MAGENTA, "a click paints");

        cursorTo(ctx, 1, 9);
        ctx.getInput().holdMouse(0);
        ctx.waitTicks(3);
        cursorTo(ctx, 12, 9);
        ctx.waitTicks(3);
        ctx.getInput().releaseMouse(0);
        ctx.waitTicks(3);
        check(pixel(ctx, 6, 9) == MAGENTA, "dragging paints a line");
        ctx.takeScreenshot("02-painted");

        // the test input always sends modifiers = 0, so send the event the way GLFW would
        onClient(ctx, mc -> mc.gui.screen().keyPressed(new KeyEvent(GLFW.GLFW_KEY_Z, 0, GLFW.GLFW_MOD_CONTROL)));
        ctx.waitTicks(3);
        check(pixel(ctx, 6, 9) != MAGENTA && pixel(ctx, 3, 4) == MAGENTA, "Ctrl+Z undoes only the last stroke");

        onClient(ctx, mc -> PackApplier.apply(workspace()));
        ctx.waitTicks(5);
        ctx.waitFor(mc -> mc.gui.overlay() == null, 1200);
        ctx.waitTicks(20);
        onClient(ctx, mc -> {
            Workspace ws = workspace();
            check(!ws.statusError, ws.status);
            String id = "file/tpm_" + ws.profileId;
            check(mc.getResourcePackRepository().getSelectedIds().contains(id), "pack enabled");
            check(mc.getResourcePackRepository().getPack(id).getCompatibility().isCompatible(), "pack format accepted");
            try (InputStream in = mc.getResourceManager().open(Identifier.withDefaultNamespace("textures/block/stone.png"))) {
                check(Textures.decode(in.readAllBytes()).get(3, 4) == MAGENTA, "the game loads the painted pixel");
            }
        });
        ctx.takeScreenshot("03-applied");

        onClient(ctx, mc -> {
            Workspace ws = workspace();
            String first = ws.profileId, second = ws.store.create("Second Pack");
            check(ws.activate(second) && ws.modified.isEmpty(), "a new profile starts clean");
            check(ws.activate(first) && ws.modified.size() == 1, "switching back keeps the work");
            check(ws.open("block/stone.png") && ws.canvas.get(3, 4) == MAGENTA, "pixel reloaded from disk");

            PackApplier.exportZip(ws);
            check(!ws.statusError, ws.status);
            Path zip = mc.getResourcePackDirectory().resolve(ProfileStore.slug(ws.profile.name) + ".zip");
            check(ws.importPack(zip) && ws.modified.size() == 1 && ws.canvas.get(3, 4) == MAGENTA, "zip imports back");
        });
        ctx.setScreen(() -> new ProfilesScreen(workspace(), null));
        ctx.waitTicks(5);
        ctx.takeScreenshot("04-profiles");

        ctx.getInput().resizeWindow(1280, 720);
        ctx.setScreen(() -> new EditorScreen(workspace(), null));
        onClient(ctx, mc -> check(workspace().open("block/water_still.png") && workspace().frames > 1, "animation frames"));
        ctx.waitTicks(10);
        ctx.takeScreenshot("05-animated");
        onClient(ctx, mc -> {
            check(workspace().open("block/bamboo_block.png"), "open bamboo");
            ((EditorScreen) mc.gui.screen()).showTab(1);
        });
        ctx.waitTicks(10);
        ctx.takeScreenshot("06-preview");
        onClient(ctx, mc -> ((EditorScreen) mc.gui.screen()).showTab(2));
        ctx.waitTicks(10);
        ctx.takeScreenshot("07-pack");
        ctx.setScreen(TitleScreen::new);
    }

    private interface Step {
        void run(Minecraft mc) throws Exception;
    }

    /** runOnClient without checked exceptions leaking into runTest. */
    private static void onClient(ClientGameTestContext ctx, Step step) {
        ctx.runOnClient(mc -> {
            try {
                step.run(mc);
            } catch (RuntimeException | Error e) {
                throw e;
            } catch (Exception e) {
                throw new AssertionError(e);
            }
        });
    }

    private static Workspace workspace() {
        try {
            return TpmClient.workspace();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static int pixel(ClientGameTestContext ctx, int x, int y) {
        return ctx.computeOnClient(mc -> workspace().canvas.get(x, y));
    }

    /** The test input takes window pixels; the screen works in scaled GUI units. */
    private static void cursorTo(ClientGameTestContext ctx, int x, int y) {
        double[] at = ctx.computeOnClient(mc -> {
            int[] p = ((EditorScreen) mc.gui.screen()).canvasPoint(x, y);
            double scale = mc.getWindow().getGuiScale();
            return new double[]{p[0] * scale, p[1] * scale};
        });
        ctx.getInput().setCursorPos(at[0], at[1]);
    }

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }
}
