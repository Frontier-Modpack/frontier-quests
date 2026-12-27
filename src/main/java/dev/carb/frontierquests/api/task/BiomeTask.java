package dev.carb.frontierquests.api.task;

import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.TaskType;
import dev.carb.frontierquests.api.match.RegistryMatcher;
import java.util.Optional;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;

/**
 * Reach a biome, or any biome of a tag.
 * <p>JSON fields: "biome" (id or #tag), "dimension" (only there; default: anywhere).
 */
public record BiomeTask(RegistryMatcher<Biome> biome, Optional<ResourceKey<Level>> dimension) implements PlaceTask {
    public static final TaskType<BiomeTask> TYPE = new TaskType<>(FrontierQuests.id("biome"), RecordCodecBuilder.mapCodec(i -> i.group(
            RegistryMatcher.codec(Registries.BIOME).fieldOf("biome").forGetter(BiomeTask::biome),
            Level.RESOURCE_KEY_CODEC.optionalFieldOf("dimension").forGetter(BiomeTask::dimension)
    ).apply(i, BiomeTask::new)));

    @Override
    public TaskType<?> type() {
        return TYPE;
    }

    @Override
    public boolean aboutPlace() {
        return true;
    }

    @Override
    public boolean holds(ServerPlayer player) {
        Level level = player.level();
        return dimension.map(level.dimension()::equals).orElse(true) && level.isLoaded(player.blockPosition())
                && biome.matches(level.getBiome(player.blockPosition()));
    }
}
