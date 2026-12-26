package dev.carb.frontierquests.quest;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.GiverInfo;
import dev.carb.frontierquests.api.Givers;
import dev.carb.frontierquests.api.quest.ValidationIssue;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.neoforge.event.AddReloadListenerEvent;

/**
 * Reads the givers a datapack adds, {@code data/<ns>/frontier_givers/<id>.json}, on every data reload. Registered before
 * the {@link QuestLoader}, whose validation asks which givers exist. A file never takes the place of a giver a mod
 * registered ({@link Givers#get} answers with the mod's).
 */
public final class GiverLoader extends SimpleJsonResourceReloadListener {
    public static final String DIRECTORY = "frontier_givers";

    private final DynamicOps<JsonElement> ops;

    private GiverLoader(RegistryAccess access) {
        super(new Gson(), DIRECTORY);
        this.ops = RegistryOps.create(JsonOps.INSTANCE, access);
    }

    public static void onAddReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new GiverLoader(event.getRegistryAccess()));
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        List<ValidationIssue> issues = new ArrayList<>();
        Givers.setFromData(read(files, ops, issues));
        for (ValidationIssue issue : issues)
            FrontierQuests.LOGGER.warn("Giver problem: {}", issue);
    }

    /** The givers of the files, in the order of their ids; a file that cannot be used is left out and reported. */
    public static List<GiverInfo> read(Map<ResourceLocation, JsonElement> files, DynamicOps<JsonElement> ops,
                                       List<ValidationIssue> issues) {
        Map<String, GiverInfo> givers = new LinkedHashMap<>();
        for (ResourceLocation id : files.keySet().stream().sorted().toList()) {
            String file = "file " + id.getNamespace() + ":" + DIRECTORY + "/" + id.getPath() + ".json";
            var parsed = JournalGiver.Definition.CODEC.parse(ops, files.get(id));
            if (parsed.isError()) {
                issues.add(ValidationIssue.error(file, "giver skipped: " + parsed.error().orElseThrow().message()));
                continue;
            }
            if (files.get(id) instanceof JsonObject object)
                for (String key : object.keySet())
                    if (!JournalGiver.Definition.FIELDS.contains(key))
                        issues.add(ValidationIssue.warn(file, "unknown field '" + key + "' (ignored; a typo?)"));
            if (Givers.isFromMod(id.getPath()))
                issues.add(ValidationIssue.warn(file, "a mod already has the giver '" + id.getPath() + "': the mod's is kept"));
            else if (givers.putIfAbsent(id.getPath(), parsed.getOrThrow().at(id)) != null)
                issues.add(ValidationIssue.warn(file, "another datapack already adds the giver '" + id.getPath() + "': this one is ignored"));
        }
        return List.copyOf(givers.values());
    }
}
