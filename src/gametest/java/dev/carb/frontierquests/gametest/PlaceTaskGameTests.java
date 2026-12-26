package dev.carb.frontierquests.gametest;

import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.quest.AcceptResult;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.quest.Quests;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.minecraft.world.level.levelgen.structure.structures.BuriedTreasurePieces;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** The tasks a pack can use with no other mod: biome, structure, dimension, advancement and statistic, and two starts. */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class PlaceTaskGameTests {
    private static final String P = "test_place_tasks/";
    /** Longer than the slowest step that looks at these tasks (statistics, once a second). */
    private static final int WAIT = 45;

    private static ServerPlayer player(GameTestHelper h, String... quests) {
        ServerPlayer p = h.makeMockServerPlayerInLevel();
        BlockPos pos = h.absolutePos(new BlockPos(1, 2, 1));
        p.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        for (String quest : quests)
            h.assertValueEqual(QuestStates.accept(p, P + quest), AcceptResult.OK, "accept " + quest);
        return p;
    }

    private static long progress(ServerPlayer p, String quest, int task) {
        return QuestStates.progress(p.server, p.getUUID(), Quests.book().quest(P + quest), task);
    }

    /** Runs the check after the periodic steps, and takes the player away whatever it says. */
    private static void later(GameTestHelper h, ServerPlayer p, Runnable check) {
        h.runAfterDelay(WAIT, () -> {
            try {
                check.run();
            } finally {
                p.server.getPlayerList().remove(p);
            }
            h.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void biomeAndDimensionAreReachedByStandingThere(GameTestHelper h) {
        ServerPlayer p = player(h, "biome", "dimension");
        later(h, p, () -> {
            h.assertValueEqual(progress(p, "biome", 0), 1L, "a biome of the tag, in its dimension");
            h.assertValueEqual(progress(p, "biome", 1), 0L, "not a biome of elsewhere");
            h.assertValueEqual(progress(p, "dimension", 0), 1L, "this dimension");
            h.assertValueEqual(progress(p, "dimension", 1), 0L, "not another one");
        });
    }

    /** Only inside a piece: a structure of one block, first beside the player and then around the feet. */
    @GameTest(template = "empty")
    public static void structureIsReachedInsideOneOfItsPieces(GameTestHelper h) {
        ServerPlayer p = player(h, "structure");
        LevelChunk chunk = h.getLevel().getChunkAt(p.blockPosition());
        Structure structure = h.getLevel().registryAccess().registryOrThrow(Registries.STRUCTURE).getOrThrow(BuiltinStructures.BURIED_TREASURE);
        Map<Structure, StructureStart> starts = new HashMap<>(chunk.getAllStarts());
        Map<Structure, it.unimi.dsi.fastutil.longs.LongSet> references = new HashMap<>(chunk.getAllReferences());
        place(chunk, structure, p.blockPosition().above(20));
        h.runAfterDelay(WAIT, () -> {
            h.assertValueEqual(progress(p, "structure", 0), 0L, "the chunk of a structure is not its inside");
            place(chunk, structure, p.blockPosition());
        });
        h.runAfterDelay(2 * WAIT, () -> {
            try {
                h.assertValueEqual(progress(p, "structure", 0), 1L, "inside the piece");
            } finally {
                chunk.setAllStarts(starts);
                chunk.setAllReferences(references);
                p.server.getPlayerList().remove(p);
            }
            h.succeed();
        });
    }

    private static void place(LevelChunk chunk, Structure structure, BlockPos piece) {
        chunk.setStartForStructure(structure, new StructureStart(structure, chunk.getPos(), 0,
                new PiecesContainer(List.of(new BuriedTreasurePieces.BuriedTreasurePiece(piece)))));
        chunk.setAllReferences(new HashMap<>(Map.of(structure, new LongOpenHashSet(new long[] {chunk.getPos().toLong()}))));
    }

    private static void earn(ServerPlayer p, String advancement) {
        var holder = p.server.getAdvancements().get(ResourceLocation.parse(advancement));
        for (String criterion : p.getAdvancements().getOrStartProgress(holder).getRemainingCriteria())
            p.getAdvancements().award(holder, criterion);
    }

    /** One earned before the quest counts; so does one earned after, even with nothing to show on the screen. */
    @GameTest(template = "empty")
    public static void advancementCountsBeforeAndAfter(GameTestHelper h) {
        ServerPlayer p = player(h);
        try {
            earn(p, "minecraft:story/mine_stone");
            QuestStates.accept(p, P + "advancement");
            h.assertValueEqual(progress(p, "advancement", 0), 1L, "earned before");
            h.assertValueEqual(progress(p, "advancement", 1), 0L, "not earned yet");
            earn(p, "minecraft:recipes/misc/charcoal");
            h.assertValueEqual(progress(p, "advancement", 1), 1L, "earned now, a hidden one");
        } finally {
            p.server.getPlayerList().remove(p);
        }
        h.succeed();
    }

    /** By itself a statistic counts from the quest on; with since_start false it is the whole total. */
    @GameTest(template = "empty")
    public static void statisticCountsFromTheQuestOrAll(GameTestHelper h) {
        ServerPlayer p = player(h);
        p.awardStat(Stats.JUMP, 4);
        QuestStates.accept(p, P + "stat");
        p.awardStat(Stats.JUMP, 3);
        p.awardStat(Stats.BLOCK_MINED.get(Blocks.STONE));
        p.awardStat(Stats.BLOCK_MINED.get(Blocks.DIRT), 5);
        later(h, p, () -> {
            h.assertValueEqual(progress(p, "stat", 0), 3L, "only the jumps after the quest");
            h.assertValueEqual(progress(p, "stat", 1), 7L, "all the jumps");
            h.assertValueEqual(progress(p, "stat", 2), 1L, "stone, not dirt");
        });
    }

    @GameTest(template = "empty")
    public static void biomeAndAdvancementStartAQuest(GameTestHelper h) {
        ServerPlayer p = player(h, "gate");
        earn(p, "minecraft:story/smelt_iron");
        later(h, p, () -> {
            h.assertValueEqual(QuestStates.status(p, P + "biome_start"), QuestStatus.ACTIVE, "given by the biome");
            h.assertValueEqual(QuestStates.status(p, P + "advancement_start"), QuestStatus.ACTIVE, "given by the advancement");
        });
    }
}
