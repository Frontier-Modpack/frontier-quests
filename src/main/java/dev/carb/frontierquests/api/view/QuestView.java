package dev.carb.frontierquests.api.view;

import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import dev.carb.frontierquests.view.QuestViews;

public record QuestView(QuestInfo info, QuestDyn dyn) {
    public static final StreamCodec<RegistryFriendlyByteBuf, QuestView> CODEC = StreamCodec.composite(
            QuestInfo.CODEC, QuestView::info,
            QuestDyn.CODEC, QuestView::dyn,
            QuestView::new);
    public static final StreamCodec<RegistryFriendlyByteBuf, List<QuestView>> LIST_CODEC = CODEC.apply(ByteBufCodecs.list());

    public String id() {
        return info.id();
    }
}
