package dev.carb.frontierquests.runtime;

import dev.carb.frontierquests.item.MeantFor;
import dev.carb.frontierquests.registry.QuestComponents;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;

final class MeantForItems {
    private MeantForItems() {}

    static void register(IEventBus bus) {
        bus.addListener(LivingEntityUseItemEvent.Start.class, e -> {
            if (!(e.getEntity() instanceof ServerPlayer player))
                return;
            MeantFor mark = e.getItem().get(QuestComponents.MEANT_FOR.get());
            if (mark == null || !mark.waitsFor(player, e.getItem()))
                return;
            e.setCanceled(true);
            player.level().playSound(null, player.blockPosition(), SoundEvents.DISPENSER_FAIL, SoundSource.PLAYERS, 0.6F, 1.2F);
        });
    }
}
