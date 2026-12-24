package com.jadescriptz.tpm.gametest;

import com.jadescriptz.tpm.client.PackApplier;
import com.jadescriptz.tpm.client.Textures;
import com.jadescriptz.tpm.client.TpmClient;
import com.jadescriptz.tpm.client.Workspace;
import com.jadescriptz.tpm.client.ui.EditorScreen;
import com.jadescriptz.tpm.client.ui.ProfilesScreen;
import com.jadescriptz.tpm.client.ui.Toasts;
import com.jadescriptz.tpm.core.ProfileStore;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.HitResult;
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

        // line tool: a diagonal drag
        key(ctx, GLFW.GLFW_KEY_L, 0);
        cursorTo(ctx, 2, 12);
        ctx.getInput().holdMouse(0);
        ctx.waitTicks(2);
        cursorTo(ctx, 9, 5);
        ctx.waitTicks(3);
        ctx.getInput().releaseMouse(0);
        ctx.waitTicks(2);
        check(pixel(ctx, 5, 9) == MAGENTA && pixel(ctx, 2, 12) == MAGENTA, "line tool draws a diagonal");

        // hollow rectangle, then filled rectangle
        key(ctx, GLFW.GLFW_KEY_R, 0);
        cursorTo(ctx, 10, 1);
        ctx.getInput().holdMouse(0);
        ctx.waitTicks(2);
        cursorTo(ctx, 14, 5);
        ctx.waitTicks(3);
        ctx.getInput().releaseMouse(0);
        ctx.waitTicks(2);
        check(pixel(ctx, 10, 3) == MAGENTA && pixel(ctx, 12, 3) != MAGENTA, "rectangle is hollow");
        key(ctx, GLFW.GLFW_KEY_R, GLFW.GLFW_MOD_SHIFT);
        cursorTo(ctx, 11, 8);
        ctx.getInput().holdMouse(0);
        ctx.waitTicks(2);
        cursorTo(ctx, 14, 11);
        ctx.waitTicks(3);
        ctx.getInput().releaseMouse(0);
        ctx.waitTicks(2);
        check(pixel(ctx, 12, 9) == MAGENTA, "filled rectangle is solid");
        key(ctx, GLFW.GLFW_KEY_B, 0);
        ctx.takeScreenshot("03b-shapes");

        // flip and rotate act on the whole texture, and undo brings it back
        int cornerBefore = pixel(ctx, 3, 4);
        key(ctx, GLFW.GLFW_KEY_H, 0);
        ctx.waitTicks(2);
        check(pixel(ctx, 12, 4) == cornerBefore && pixel(ctx, 3, 4) != MAGENTA, "flip horizontal");
        key(ctx, GLFW.GLFW_KEY_Z, GLFW.GLFW_MOD_CONTROL);
        ctx.waitTicks(2);
        check(pixel(ctx, 3, 4) == MAGENTA, "undo flips back");
        key(ctx, GLFW.GLFW_KEY_T, 0);
        ctx.waitTicks(2);
        check(pixel(ctx, 11, 3) == MAGENTA, "rotate turns (3,4) to (11,3)");
        key(ctx, GLFW.GLFW_KEY_Z, GLFW.GLFW_MOD_CONTROL);
        ctx.waitTicks(2);

        // hold O to see the original
        key(ctx, GLFW.GLFW_KEY_O, 0);
        ctx.waitTicks(3);
        check(ctx.computeOnClient(mc -> ((EditorScreen) mc.gui.screen()).comparing()), "O shows the original");
        ctx.takeScreenshot("03c-compare");
        onClient(ctx, mc -> mc.gui.screen().keyReleased(new KeyEvent(GLFW.GLFW_KEY_O, 0, 0)));
        ctx.waitTicks(2);
        check(!ctx.computeOnClient(mc -> ((EditorScreen) mc.gui.screen()).comparing()), "releasing O returns to the edit");

        // search field: click-free focus, real typed characters
        onClient(ctx, mc -> ((EditorScreen) mc.gui.screen()).focusSearch());
        ctx.getInput().typeChars("bamboo");
        ctx.waitTicks(4);
        int found = ctx.computeOnClient(mc -> ((EditorScreen) mc.gui.screen()).visibleTextureCount());
        check(found > 0 && found < 100, "typing filters the browser, found " + found);
        ctx.takeScreenshot("03d-search");
        onClient(ctx, mc -> ((EditorScreen) mc.gui.screen()).closeOverlays());
        key(ctx, GLFW.GLFW_KEY_ESCAPE, 0);
        ctx.waitTicks(2);
        check(ctx.computeOnClient(mc -> mc.gui.screen() instanceof EditorScreen), "Esc only leaves the text field");

        // profile menu, help, and the reset confirmation
        onClient(ctx, mc -> ((EditorScreen) mc.gui.screen()).showProfileMenu());
        ctx.waitTicks(10);
        ctx.takeScreenshot("03e-profile-menu");
        key(ctx, GLFW.GLFW_KEY_ESCAPE, 0);
        onClient(ctx, mc -> ((EditorScreen) mc.gui.screen()).showHelp());
        ctx.waitTicks(10);
        ctx.takeScreenshot("03f-help");
        key(ctx, GLFW.GLFW_KEY_ESCAPE, 0);
        ctx.waitTicks(2);
        onClient(ctx, mc -> ((EditorScreen) mc.gui.screen()).requestReset());
        ctx.waitTicks(10);
        check(ctx.computeOnClient(mc -> ((EditorScreen) mc.gui.screen()).modalOpen()), "reset asks first");
        ctx.takeScreenshot("03g-confirm");
        key(ctx, GLFW.GLFW_KEY_ENTER, 0);
        ctx.waitTicks(3);
        check(pixel(ctx, 3, 4) != MAGENTA, "confirming restores the vanilla pixels");
        key(ctx, GLFW.GLFW_KEY_Z, GLFW.GLFW_MOD_CONTROL);
        ctx.waitTicks(2);
        check(pixel(ctx, 3, 4) == MAGENTA, "reset can be undone");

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
        ctx.waitTicks(10);
        onClient(ctx, mc -> Toasts.clear());
        ctx.waitTicks(2);
        ctx.takeScreenshot("04-profiles");
        onClient(ctx, mc -> ((ProfilesScreen) mc.gui.screen()).askDeleteForTest());
        ctx.waitTicks(10);
        check(ctx.computeOnClient(mc -> ((ProfilesScreen) mc.gui.screen()).modalOpen()), "delete asks first");
        ctx.takeScreenshot("04b-delete-confirm");
        key(ctx, GLFW.GLFW_KEY_ESCAPE, 0);

        ctx.getInput().resizeWindow(1280, 720);
        ctx.setScreen(() -> new EditorScreen(workspace(), null));
        onClient(ctx, mc -> check(workspace().open("block/water_still.png") && workspace().frames > 1, "animation frames"));
        ctx.waitTicks(10);
        onClient(ctx, mc -> Toasts.clear());
        ctx.waitTicks(2);
        ctx.takeScreenshot("05-animated");
        onClient(ctx, mc -> {
            check(workspace().open("block/bamboo_block.png"), "open bamboo");
            ((EditorScreen) mc.gui.screen()).showTab(1);
        });
        ctx.waitTicks(10);
        onClient(ctx, mc -> Toasts.clear());
        ctx.waitTicks(2);
        ctx.takeScreenshot("06-preview");
        onClient(ctx, mc -> ((EditorScreen) mc.gui.screen()).showTab(2));
        ctx.waitTicks(10);
        onClient(ctx, mc -> Toasts.clear());
        ctx.waitTicks(2);
        ctx.takeScreenshot("07-pack");

        // a big window shows hundreds of cells: every one of them must get its preview (this used to stop at 40)
        onClient(ctx, mc -> mc.options.guiScale().set(2));
        ctx.getInput().resizeWindow(2560, 1440);
        ctx.waitTicks(40);
        int pending = ctx.computeOnClient(mc -> ((EditorScreen) mc.gui.screen()).pendingThumbnails());
        check(pending == 0, "every visible texture has a preview, still waiting: " + pending);
        onClient(ctx, mc -> Toasts.clear());
        ctx.waitTicks(2);
        ctx.takeScreenshot("08-big-grid");
        key(ctx, GLFW.GLFW_KEY_ESCAPE, 0);
        ctx.waitTicks(5);
        ctx.getInput().resizeWindow(854, 480);

        // aim at blocks in a real world and press the key
        try (TestSingleplayerContext world = ctx.worldBuilder().create()) {
            world.getServer().runCommand("gamemode creative @p");
            world.getServer().runCommand("fill -3 99 -3 3 99 5 minecraft:stone");
            world.getServer().runCommand("fill -3 100 -3 3 106 5 minecraft:air");
            world.getServer().runCommand("setblock 0 100 0 minecraft:bamboo_block");
            world.getServer().runCommand("setblock 2 100 0 minecraft:grass_block");
            // yaw 180 looks north; the pitch decides whether the ray lands on the side or on the top of a block
            aimAndPick(ctx, world, "tp @p 0.5 100 2.5 180 29", "block/bamboo_block.png", "09-picked-bamboo");
            aimAndPick(ctx, world, "tp @p 2.5 100 2.5 180 17", "block/grass_block_top.png", "10-picked-grass-top");
            aimAndPick(ctx, world, "tp @p 2.5 100 2.5 180 29", "block/grass_block_side.png", "11-picked-grass-side");
        }
        ctx.setScreen(TitleScreen::new);
    }

    /** Teleports the player so the crosshair is on a block, presses the key and checks which texture opened. */
    private static void aimAndPick(ClientGameTestContext ctx, TestSingleplayerContext world, String tp, String expected, String shot) {
        world.getServer().runCommand(tp);
        ctx.waitTicks(40);
        ctx.takeScreenshot(shot + "-aim");
        String state = ctx.computeOnClient(mc -> "hit=" + mc.hitResult + " player=" + (mc.player == null ? null : mc.player.position()
                + " yaw=" + mc.player.getYRot() + " pitch=" + mc.player.getXRot()) + " screen=" + mc.gui.screen()
                + " bambooBlockAt0=" + (mc.level == null ? null : mc.level.getBlockState(new net.minecraft.core.BlockPos(0, 100, 0))));
        check(ctx.computeOnClient(mc -> mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK), "crosshair is on a block: " + state);
        ctx.getInput().pressKey(TpmClient.PICK_KEY);
        ctx.waitForScreen(EditorScreen.class);
        ctx.waitTicks(10);
        String opened = ctx.computeOnClient(mc -> workspace().texture);
        check(expected.equals(opened), "pressing the key opened " + opened + ", expected " + expected);
        ctx.takeScreenshot(shot);
        key(ctx, GLFW.GLFW_KEY_ESCAPE, 0);
        ctx.waitTicks(10);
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

    private static void key(ClientGameTestContext ctx, int key, int modifiers) {
        onClient(ctx, mc -> mc.gui.screen().keyPressed(new KeyEvent(key, 0, modifiers)));
        ctx.waitTicks(1);
    }

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }
}
