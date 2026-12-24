package com.jadescriptz.tpm.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.BitSet;
import java.util.Set;

/** Checks for the logic that can lose or corrupt work. Run by `gradlew check`. */
public final class CoreSelfTest {
    public static void main(String[] args) throws IOException {
        PixelCanvas c = new PixelCanvas(4, 4, new int[16]);
        c.line(0, 0, 3, 3, 1, 0xFFFF0000, 1f, false, new BitSet());
        check(c.get(2, 2) == 0xFFFF0000 && c.get(1, 0) == 0, "line");
        c.fill(3, 0, 0xFF00FF00, 1f);
        check(c.get(2, 1) == 0xFF00FF00 && c.get(0, 1) == 0, "fill stops at the line");

        PixelCanvas f = new PixelCanvas(4, 4, new int[16]);
        f.px[1] = 7;
        f.flipHorizontal();
        check(f.px[2] == 7 && f.px[1] == 0, "flip horizontal");
        f.flipVertical();
        check(f.px[14] == 7, "flip vertical");
        f.rotateClockwise();
        check(f.px[8] == 7, "rotate moves bottom row to the left column");
        PixelCanvas corner = new PixelCanvas(4, 4, new int[16]);
        corner.px[0] = 9;
        corner.rotateClockwise();
        check(corner.px[3] == 9 && corner.px[0] == 0, "rotate clockwise moves top-left to top-right");
        PixelCanvas strip = new PixelCanvas(2, 6, new int[12]);
        strip.clip(2, 4);
        strip.px[4] = 5;
        strip.rotateClockwise();
        check(strip.px[5] == 5 && strip.px[0] == 0 && strip.px[11] == 0, "rotate only touches the clipped frame");
        PixelCanvas r = new PixelCanvas(5, 5, new int[25]);
        r.rect(1, 1, 3, 3, false, 1, 0xFFFFFFFF, 1f, new BitSet());
        check(r.get(1, 2) != 0 && r.get(2, 2) == 0, "rect outline is hollow");
        r.rect(1, 1, 3, 3, true, 1, 0xFFFFFFFF, 1f, new BitSet());
        check(r.get(2, 2) != 0, "rect fill is solid");

        Set<String> cat = Set.of("block/bamboo_block.png", "block/grass_block_top.png", "block/oak_planks.png",
                "block/stone.png", "block/bricks.png", "item/diamond_sword.png", "entity/pig/pig_temperate.png",
                "entity/zombie/zombie.png");
        check("block/bamboo_block.png".equals(TextureGuess.block("bamboo_block", cat)), "block exact");
        check("block/grass_block_top.png".equals(TextureGuess.block("grass_block", cat)), "block top");
        check("block/oak_planks.png".equals(TextureGuess.block("oak_stairs", cat)), "stairs use planks");
        check("block/stone.png".equals(TextureGuess.block("stone_slab", cat)), "slab uses base");
        check("block/bricks.png".equals(TextureGuess.block("brick_stairs", cat)), "plural base");
        check("item/diamond_sword.png".equals(TextureGuess.item("diamond_sword", cat)), "item");
        check("block/stone.png".equals(TextureGuess.item("stone", cat)), "block item falls back to block");
        check("entity/zombie/zombie.png".equals(TextureGuess.entity("zombie", cat)), "entity folder");
        check("entity/pig/pig_temperate.png".equals(TextureGuess.entity("pig", cat)), "entity variant");
        check(TextureGuess.block("nonexistent_thing", cat) == null, "no guess");
        Set<String> faces = Set.of("block/grass_block_top.png", "block/grass_block_side.png", "block/oak_log.png",
                "block/oak_log_top.png", "block/oak_planks.png");
        check("block/grass_block_top.png".equals(TextureGuess.block("grass_block", "up", faces)), "face up");
        check("block/grass_block_side.png".equals(TextureGuess.block("grass_block", "side", faces)), "face side");
        check("block/oak_log_top.png".equals(TextureGuess.block("oak_log", "up", faces)), "log top");
        check("block/oak_log.png".equals(TextureGuess.block("oak_log", "side", faces)), "log side has no suffix");
        check("block/oak_planks.png".equals(TextureGuess.block("oak_stairs", "up", faces)), "stairs keep the face rule");

        BitSet touched = new BitSet();
        c.stamp(0, 3, 1, 0xFFFFFFFF, 0.5f, false, touched);
        int once = c.get(0, 3);
        c.stamp(0, 3, 1, 0xFFFFFFFF, 0.5f, false, touched);
        check(c.get(0, 3) == once, "one stroke blends once");

        History h = new History();
        int[] before = c.px.clone();
        h.record(before);
        c.px[5] = 123;
        check(h.undo(c.px) && c.px[5] == before[5], "undo");
        check(h.redo(c.px) && c.px[5] == 123, "redo");

        check(ColorUtil.hex(ColorUtil.parseHex("#3AB3DA")).equals("#3AB3DA"), "hex");
        float[] hsv = ColorUtil.toHsv(0xFF3AB3DA);
        check(ColorUtil.hsv(hsv[0], hsv[1], hsv[2]) == 0xFF3AB3DA, "hsv round trip");

        check(!ProfileStore.safePath("../x.png") && !ProfileStore.safePath("a/../../x.png")
                && !ProfileStore.safePath("/x.png") && ProfileStore.safePath("block/stone.png"), "path safety");

        Path tmp = Files.createTempDirectory("tpm");
        ProfileStore store = new ProfileStore(tmp.resolve("data"), "26.2", 88);
        String a = store.activeId();
        store.writeTexture(a, "block/stone.png", new byte[]{1, 2}, new byte[]{3});
        String b = store.duplicate(a);
        store.removeTexture(b, "block/stone.png");
        check(store.modified(a).equals(Set.of("block/stone.png")) && store.modified(b).isEmpty(), "profiles are separate");
        store.rename(b, "Renamed");
        check(new ProfileStore(tmp.resolve("data"), "26.2", 88).load(b).name.equals("Renamed"), "rename persists");

        Path zip = tmp.resolve("out.zip");
        PackExporter.zip(PackExporter.files(store, a), zip);
        PackExporter.zip(PackExporter.files(store, a), zip);
        PackExporter.Imported in = PackExporter.read(zip);
        check(in.textures().get("block/stone.png").length == 2 && in.mcmeta().containsKey("block/stone.png"), "zip round trip");

        Path foreign = Files.createDirectories(tmp.resolve("theirs"));
        Files.writeString(foreign.resolve("keep.txt"), "x");
        try {
            PackExporter.folder(PackExporter.files(store, a), foreign);
            check(false, "must not overwrite someone else's pack");
        } catch (IOException expected) {
            check(Files.exists(foreign.resolve("keep.txt")), "foreign folder untouched");
        }

        store.delete(a);
        check(!store.ids().contains(a) && !store.ids().isEmpty(), "delete");
        System.out.println("core checks passed");
    }

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }
}
