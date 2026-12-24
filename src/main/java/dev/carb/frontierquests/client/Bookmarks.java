package dev.carb.frontierquests.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.fml.loading.FMLPaths;
import org.slf4j.Logger;

@org.jetbrains.annotations.ApiStatus.Internal
public final class Bookmarks {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final String FILE = "frontier-bookmarks.json";
    private static JsonObject root;

    private Bookmarks() {}

    public static JsonObject read(String screen) {
        if (root == null)
            root = load();
        JsonElement world = root.get(worldKey());
        if (world != null && world.isJsonObject() && world.getAsJsonObject().get(screen) instanceof JsonObject saved)
            return saved;
        return new JsonObject();
    }

    public static void write(String screen, JsonObject state) {
        root = load();
        String key = worldKey();
        JsonObject world = root.get(key) instanceof JsonObject existing ? existing : new JsonObject();
        world.add(screen, state);
        root.add(key, world);
        try {
            Files.writeString(file(), GSON.toJson(root), StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.warn("Could not save the book bookmarks", e);
        }
    }

    private static Path file() {
        return FMLPaths.CONFIGDIR.get().resolve(FILE);
    }

    private static JsonObject load() {
        Path file = file();
        if (!Files.isRegularFile(file))
            return new JsonObject();
        try {
            return JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)) instanceof JsonObject object
                    ? object : new JsonObject();
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("Could not read the book bookmarks", e);
            return new JsonObject();
        }
    }

    private static String worldKey() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.getSingleplayerServer() != null) {
            Path folder = mc.getSingleplayerServer().getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize().getFileName();
            return "world:" + (folder == null ? "" : folder);
        }
        return mc.getCurrentServer() != null ? "server:" + mc.getCurrentServer().ip : "other";
    }
}
