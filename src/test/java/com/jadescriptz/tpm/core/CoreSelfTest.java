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
