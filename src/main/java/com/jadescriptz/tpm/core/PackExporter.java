package com.jadescriptz.tpm.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** Builds resource packs from a profile, and reads existing packs for import. */
public final class PackExporter {
    /** Marks packs written by this mod; anything without it is never overwritten. */
    public static final String MARKER = ".tpm-export";
    private static final String TEXTURES = "assets/minecraft/textures/";
    private static final int MAX_ENTRY = 8 * 1024 * 1024, MAX_TOTAL = 256 * 1024 * 1024;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    public record Imported(String description, Map<String, byte[]> textures, Map<String, byte[]> mcmeta) {}

    /** Since format 65 packs declare a min/max range. An integer max covers every minor version. */
    public static String packMcmeta(String description, int format) {
        JsonObject pack = new JsonObject();
        pack.addProperty("description", description);
        pack.addProperty("min_format", format);
        pack.addProperty("max_format", format);
        JsonObject root = new JsonObject();
        root.add("pack", pack);
        return GSON.toJson(root);
    }

    /** Pack contents keyed by path inside the pack. */
    public static Map<String, byte[]> files(ProfileStore store, String id) throws IOException {
        Profile p = store.load(id);
        Map<String, byte[]> out = new LinkedHashMap<>();
        out.put(MARKER, new byte[0]);
        out.put("pack.mcmeta", packMcmeta(p.description, p.packFormat).getBytes(StandardCharsets.UTF_8));
        Path icon = store.dir(id).resolve("icon.png");
        if (Files.exists(icon)) out.put("pack.png", Files.readAllBytes(icon));
        for (String rel : store.modified(id)) {
            Path file = store.textureFile(id, rel);
            out.put(TEXTURES + rel, Files.readAllBytes(file));
            Path meta = ProfileStore.mcmetaOf(file);
            if (Files.exists(meta)) out.put(TEXTURES + rel + ".mcmeta", Files.readAllBytes(meta));
        }
        return out;
    }

    public static void folder(Map<String, byte[]> files, Path dir) throws IOException {
        if (Files.exists(dir) && !Files.exists(dir.resolve(MARKER))) {
            throw new IOException(dir.getFileName() + " already exists and was not made by this mod");
        }
        ProfileStore.deleteTree(dir);
        for (Map.Entry<String, byte[]> f : files.entrySet()) {
            Path target = dir.resolve(f.getKey());
            Files.createDirectories(target.getParent());
            Files.write(target, f.getValue());
        }
    }

    public static void zip(Map<String, byte[]> files, Path target) throws IOException {
        if (Files.exists(target)) {
            try (ZipFile old = new ZipFile(target.toFile())) {
                if (old.getEntry(MARKER) == null) {
                    throw new IOException(target.getFileName() + " already exists and was not made by this mod");
                }
            }
        }
        Files.createDirectories(target.toAbsolutePath().getParent());
        Path tmp = target.resolveSibling(target.getFileName() + ".tmp");
        try (OutputStream raw = Files.newOutputStream(tmp); ZipOutputStream out = new ZipOutputStream(raw)) {
            for (Map.Entry<String, byte[]> f : files.entrySet()) {
                out.putNextEntry(new ZipEntry(f.getKey()));
                out.write(f.getValue());
                out.closeEntry();
            }
        }
        Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
    }

    /** Reads a .zip or folder pack. Entry names are validated and sizes capped, because packs are untrusted. */
    public static Imported read(Path pack) throws IOException {
        Map<String, byte[]> textures = new LinkedHashMap<>(), meta = new LinkedHashMap<>();
        String[] description = {"Imported pack"};
        long[] total = {0};
        if (Files.isDirectory(pack)) {
            try (Stream<Path> all = Files.walk(pack)) {
                for (Path p : all.filter(Files::isRegularFile).toList()) {
                    String name = pack.relativize(p).toString().replace('\\', '/');
                    if (!wanted(name)) continue;
                    try (InputStream in = Files.newInputStream(p)) {
                        accept(name, in, textures, meta, description, total);
                    }
                }
            }
        } else {
            try (ZipFile zip = new ZipFile(pack.toFile())) {
                for (Enumeration<? extends ZipEntry> e = zip.entries(); e.hasMoreElements(); ) {
                    ZipEntry entry = e.nextElement();
                    if (entry.isDirectory() || !wanted(entry.getName())) continue;
                    try (InputStream in = zip.getInputStream(entry)) {
                        accept(entry.getName(), in, textures, meta, description, total);
                    }
                }
            }
        }
        return new Imported(description[0], textures, meta);
    }

    private static boolean wanted(String name) {
        return name.equals("pack.mcmeta")
                || name.startsWith(TEXTURES) && (name.endsWith(".png") || name.endsWith(".png.mcmeta"));
    }

    private static void accept(String name, InputStream in, Map<String, byte[]> textures, Map<String, byte[]> meta,
                               String[] description, long[] total) throws IOException {
        byte[] data = in.readNBytes(MAX_ENTRY + 1);
        total[0] += data.length;
        if (data.length > MAX_ENTRY || total[0] > MAX_TOTAL) throw new IOException("pack is too large: " + name);
        if (name.equals("pack.mcmeta")) {
            try {
                description[0] = GSON.fromJson(new String(data, StandardCharsets.UTF_8), JsonObject.class)
                        .getAsJsonObject("pack").get("description").getAsString();
            } catch (RuntimeException ignored) {
                // rich-text or broken description: keep the placeholder
            }
            return;
        }
        boolean isMeta = name.endsWith(".mcmeta");
        String rel = name.substring(TEXTURES.length(), name.length() - (isMeta ? ".mcmeta".length() : 0));
        if (ProfileStore.safePath(rel)) (isMeta ? meta : textures).put(rel, data);
    }
}
