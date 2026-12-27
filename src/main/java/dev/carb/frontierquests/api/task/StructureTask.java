package dev.carb.frontierquests.api.task;

import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.TaskType;
import dev.carb.frontierquests.api.match.RegistryMatcher;
import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/**
 * Step inside a generated structure (one of its pieces, not only the box around them all), or any structure of a tag.
 * <p>JSON fields: "structure" (id or #tag).
 */
public record StructureTask(RegistryMatcher<Structure> structure) implements PlaceTask {
    public static final TaskType<StructureTask> TYPE = new TaskType<>(FrontierQuests.id("structure"), RecordCodecBuilder.mapCodec(i -> i.group(
            RegistryMatcher.codec(Registries.STRUCTURE).fieldOf("structure").forGetter(StructureTask::structure)
    ).apply(i, StructureTask::new)));

    @Override
    public TaskType<?> type() {
        return TYPE;
    }

    @Override
    public boolean aboutPlace() {
        return true;
    }

    /**
     * Reads the references the player's own chunk already holds: a chunk no structure reaches (most of them) costs one
     * look at an empty map.
     */
    @Override
    public boolean holds(ServerPlayer player) {
        ServerLevel level = player.serverLevel();
        BlockPos pos = player.blockPosition();
        ChunkAccess here = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (here == null || !here.hasAnyStructureReferences())
            return false;
        var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        for (Map.Entry<Structure, LongSet> entry : here.getAllReferences().entrySet())
            if (!entry.getValue().isEmpty() && structure.matches(registry.wrapAsHolder(entry.getKey()))
                    && insidePiece(level, pos, entry.getKey(), entry.getValue()))
                return true;
        return false;
    }

    /** {@code starts}: the chunks where the structures that reach this one begin. */
    private static boolean insidePiece(ServerLevel level, BlockPos pos, Structure structure, LongSet starts) {
        for (LongIterator it = starts.iterator(); it.hasNext(); ) {
            long at = it.nextLong();
            // never asks for a chunk nobody keeps ("false"): it is a few chunks away, held by the player's own ticket
            ChunkAccess chunk = level.getChunkSource().getChunk(ChunkPos.getX(at), ChunkPos.getZ(at), ChunkStatus.STRUCTURE_STARTS, false);
            StructureStart start = chunk == null ? null : chunk.getStartForStructure(structure);
            if (start != null && start.isValid() && level.structureManager().structureHasPieceAt(pos, start))
                return true;
        }
        return false;
    }
}
