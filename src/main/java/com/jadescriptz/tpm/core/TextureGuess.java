package com.jadescriptz.tpm.core;

import java.util.Set;

/** Guesses which texture belongs to a block, item or mob id, so the editor can open it straight from the game world. */
public final class TextureGuess {
    private static final String[] BLOCK_SUFFIXES = {"", "_top", "_side", "_front", "_0", "_bottom", "_stage0", "_on"};
    private static final String[] SHAPES = {"_stairs", "_slab", "_wall", "_fence_gate", "_fence", "_button",
            "_pressure_plate", "_trapdoor", "_door"};

    /** Returns a path like "block/stone.png", or null when nothing fits. */
    public static String block(String id, Set<String> catalog) {
        return block(id, null, catalog);
    }

    /**
     * Like {@link #block(String, Set)} but prefers the texture of the face being looked at:
     * "up" ("_top"), "down" ("_bottom") or "side" ("_side"). A null face uses the default order.
     */
    public static String block(String id, String face, Set<String> catalog) {
        String[] order = BLOCK_SUFFIXES;
        if ("up".equals(face)) order = new String[]{"_top", "", "_side", "_front", "_0", "_bottom", "_stage0", "_on"};
        else if ("down".equals(face)) order = new String[]{"_bottom", "", "_top", "_side", "_front", "_0", "_stage0", "_on"};
        else if ("side".equals(face)) order = new String[]{"_side", "", "_front", "_top", "_0", "_bottom", "_stage0", "_on"};
        for (String suffix : order) {
            if (catalog.contains("block/" + id + suffix + ".png")) return "block/" + id + suffix + ".png";
        }
        for (String shape : SHAPES) {
            if (!id.endsWith(shape)) continue;
            String base = id.substring(0, id.length() - shape.length());
            // oak_stairs -> oak_planks, brick_stairs -> bricks, stone_slab -> stone
            for (String name : new String[]{base, base + "s", base + "_planks", base + "_block"}) {
                String hit = block(name, face, catalog);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    public static String item(String id, Set<String> catalog) {
        String direct = "item/" + id + ".png";
        return catalog.contains(direct) ? direct : block(id, catalog);
    }

    public static String entity(String id, Set<String> catalog) {
        for (String path : new String[]{"entity/" + id + ".png", "entity/" + id + "/" + id + ".png"}) {
            if (catalog.contains(path)) return path;
        }
        String folder = "entity/" + id + "/";
        return catalog.stream().filter(p -> p.startsWith(folder)).sorted().findFirst().orElse(null);
    }
}
