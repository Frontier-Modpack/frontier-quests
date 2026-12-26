package dev.carb.frontierquests.trade;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.quest.ValidationIssue;
import dev.carb.frontierquests.quest.Quests;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.AddReloadListenerEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

/**
 * Reads the trades, {@code data/<ns>/frontier_titles/<id>.json}, on every data reload. A file without {@code quests} is
 * only a list of titles and is no trade of the journal. Which quest is of which trade is worked out the first time the
 * book is asked ({@link dev.carb.frontierquests.quest.QuestBook#trades()}), so the order of the loaders does not matter.
 */
public final class TradeLoader extends SimpleJsonResourceReloadListener {
    public static final String DIRECTORY = "frontier_titles";

    private TradeLoader() {
        super(new Gson(), DIRECTORY);
    }

    public static void register(IEventBus bus) {
        bus.addListener(AddReloadListenerEvent.class, e -> e.addListener(new TradeLoader()));
        bus.addListener(ServerStartedEvent.class, e -> logReport());
        bus.addListener(OnDatapackSyncEvent.class, e -> {
            if (e.getPlayer() == null)   // a /reload, not a player joining
                logReport();
        });
    }

    @Override
    protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
        List<Trade> trades = new ArrayList<>();
        files.forEach((id, json) -> {
            if (json instanceof JsonObject object && object.has("quests"))
                Trade.codec(id.getNamespace(), id.getPath()).parse(JsonOps.INSTANCE, json)
                        .ifSuccess(trades::add)
                        .ifError(error -> FrontierQuests.LOGGER.error("Trade {} skipped: {}", id, error.message()));
        });
        Trades.set(trades);
    }

    private static void logReport() {
        TradeIndex index = Quests.book().trades();
        for (ValidationIssue issue : index.issues())
            FrontierQuests.LOGGER.error("Trade problem: {}", issue);
        if (!index.trades().isEmpty())
            FrontierQuests.LOGGER.info("Loaded {} trades ({} problems)", index.trades().size(), index.issues().size());
    }
}
