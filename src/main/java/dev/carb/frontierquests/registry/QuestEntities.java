package dev.carb.frontierquests.registry;

import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.find.QuestDropEntity;
import java.util.function.Supplier;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class QuestEntities {
    private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(Registries.ENTITY_TYPE, FrontierQuests.MODID);
    public static final Supplier<EntityType<QuestDropEntity>> QUEST_DROP = TYPES.register("quest_drop",
            () -> EntityType.Builder.<QuestDropEntity>of(QuestDropEntity::new, MobCategory.MISC)
                    .sized(0.4f, 0.4f).clientTrackingRange(8).updateInterval(10).fireImmune().build("quest_drop"));

    private QuestEntities() {}
    public static void register(IEventBus bus) { TYPES.register(bus); }
}
