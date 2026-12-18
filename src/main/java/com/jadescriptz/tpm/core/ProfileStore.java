package com.jadescriptz.tpm.core;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

/**
 * Profiles on disk:
 * <pre>
 * root/state.json                      active profile
 * root/profiles/ID/profile.json        metadata and editor settings
 * root/profiles/ID/icon.png            optional pack icon
 * root/profiles/ID/textures/block/...  only the modified textures
 * root/trash/                          deleted profiles
 * </pre>
 */
public final class ProfileStore {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private final Path root;
    private final String gameVersion;
    private final int packFormat;

    public ProfileStore(Path root, String gameVersion, int packFormat) throws IOException {
        this.root = root;
        this.gameVersion = gameVersion;
        this.packFormat = packFormat;
        Files.createDirectories(root.resolve("profiles"));
        if (ids().isEmpty()) create("My Texture Pack");
    }

    public List<String> ids() throws IOException {
        try (Stream<Path> dirs = Files.list(root.resolve("profiles"))) {
            return dirs.filter(Files::isDirectory).map(p -> p.getFileName().toString())
                    .filter(n -> n.matches("[a-z0-9_-]+")).sorted().toList();
        }
    }

    public Path dir(String id) {
        if (!id.matches("[a-z0-9_-]+")) throw new IllegalArgumentException("bad profile id: " + id);
        return root.resolve("profiles").resolve(id);
    }

    public String activeId() throws IOException {
        List<String> ids = ids();
        try {
            JsonObject state = GSON.fromJson(Files.readString(root.resolve("state.json")), JsonObject.class);
            String id = state.get("active").getAsString();
            if (ids.contains(id)) return id;
        } catch (IOException | RuntimeException ignored) {
            // missing or damaged state file: fall back to the first profile
        }
        return ids.getFirst();
    }

    public void setActive(String id) throws IOException {
        JsonObject state = new JsonObject();
        state.addProperty("active", id);
        writeAtomic(root.resolve("state.json"), GSON.toJson(state).getBytes(StandardCharsets.UTF_8));
    }

    public Profile load(String id) throws IOException {
        Path file = dir(id).resolve("profile.json");
        Profile p = null;
        if (Files.exists(file)) {
            try {
                p = GSON.fromJson(Files.readString(file), Profile.class);
            } catch (JsonParseException e) {
                // keep the damaged file for manual recovery before it gets overwritten
                Files.copy(file, file.resolveSibling("profile.json.bad"), StandardCopyOption.REPLACE_EXISTING);
            }
        }
        if (p == null) {
            p = new Profile();
            p.name = id;
        }
        if (p.packFormat <= 0) p.packFormat = packFormat;
        if (p.targetVersion == null || p.targetVersion.isBlank()) p.targetVersion = gameVersion;
        return p;
    }

    public void save(String id, Profile profile) throws IOException {
        Files.createDirectories(dir(id));
        writeAtomic(dir(id).resolve("profile.json"), GSON.toJson(profile).getBytes(StandardCharsets.UTF_8));
    }

    private String freeId(String name) {
        String slug = slug(name), id = slug;
        for (int n = 2; Files.exists(dir(id)); n++) id = slug + "-" + n;
        return id;
    }

    public static String slug(String name) {
        String s = name.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
        return s.isEmpty() ? "pack" : s.substring(0, Math.min(40, s.length()));
    }

    public String create(String name) throws IOException {
        String id = freeId(name);
        Profile p = new Profile();
        p.name = name;
        p.packFormat = packFormat;
        p.targetVersion = gameVersion;
        save(id, p);
        return id;
    }

    /** Only the display name changes; the folder id stays, so nothing can be lost halfway. */
    public void rename(String id, String name) throws IOException {
        Profile p = load(id);
        p.name = name;
        save(id, p);
    }

    public String duplicate(String id) throws IOException {
        Profile p = load(id);
        p.name = p.name + " copy";
        String copy = freeId(p.name);
        Path from = dir(id), to = dir(copy);
        try (Stream<Path> all = Files.walk(from)) {
            for (Path src : all.toList()) {
                Path dst = to.resolve(from.relativize(src));
                if (Files.isDirectory(src)) Files.createDirectories(dst);
                else Files.copy(src, dst);
            }
        }
        save(copy, p);
        return copy;
    }

    /** Moves the profile to trash/ instead of erasing it. */
    public void delete(String id) throws IOException {
        Path trash = root.resolve("trash");
        Files.createDirectories(trash);
        Files.move(dir(id), trash.resolve(id + "-" + System.currentTimeMillis()));
        if (ids().isEmpty()) create("My Texture Pack");
        setActive(activeId());
    }

    /** Paths like "block/stone.png": lower case, no "..", safe to resolve. */
    public static boolean safePath(String rel) {
        return rel.matches("[a-z0-9_.-]+(/[a-z0-9_.-]+)*\\.png") && !("/" + rel).contains("/..");
    }

    public Path textureFile(String id, String rel) {
        if (!safePath(rel)) throw new IllegalArgumentException("bad texture path: " + rel);
        return dir(id).resolve("textures").resolve(rel);
    }

    public Set<String> modified(String id) throws IOException {
        Path base = dir(id).resolve("textures");
        Set<String> out = new TreeSet<>();
        if (!Files.isDirectory(base)) return out;
        try (Stream<Path> all = Files.walk(base)) {
            all.filter(Files::isRegularFile)
                    .map(p -> base.relativize(p).toString().replace('\\', '/'))
                    .filter(ProfileStore::safePath).forEach(out::add);
        }
        return out;
    }

    public static Path mcmetaOf(Path png) {
        return png.resolveSibling(png.getFileName() + ".mcmeta");
    }

    /** {@code mcmeta} (animation or GUI scaling data) must travel with the texture; null leaves it as is. */
    public void writeTexture(String id, String rel, byte[] png, byte[] mcmeta) throws IOException {
        Path file = textureFile(id, rel);
        Files.createDirectories(file.getParent());
        writeAtomic(file, png);
        if (mcmeta != null) writeAtomic(mcmetaOf(file), mcmeta);
    }

    public void removeTexture(String id, String rel) throws IOException {
        Files.deleteIfExists(textureFile(id, rel));
        Files.deleteIfExists(mcmetaOf(textureFile(id, rel)));
    }

    public static void writeAtomic(Path file, byte[] data) throws IOException {
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.write(tmp, data);
        try {
            Files.move(tmp, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    static void deleteTree(Path path) throws IOException {
        if (!Files.exists(path)) return;
        try (Stream<Path> all = Files.walk(path)) {
            for (Path p : all.sorted(Comparator.reverseOrder()).toList()) Files.delete(p);
        }
    }
}
