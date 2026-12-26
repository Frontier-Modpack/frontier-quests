package dev.carb.frontierquests.registry;

import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.item.MeantFor;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import java.util.function.Supplier;

/** The data components of Frontier Quests. */
public final class QuestComponents {
    private static final DeferredRegister<DataComponentType<?>> COMPONENTS =
            DeferredRegister.create(Registries.DATA_COMPONENT_TYPE, FrontierQuests.MODID);

    public static final Supplier<DataComponentType<MeantFor>> MEANT_FOR = COMPONENTS.register("meant_for",
            () -> DataComponentType.<MeantFor>builder().persistent(MeantFor.CODEC).networkSynchronized(MeantFor.STREAM_CODEC).build());

    private QuestComponents() {}

    public static void register(IEventBus modBus) {
        COMPONENTS.register(modBus);
    }
}
