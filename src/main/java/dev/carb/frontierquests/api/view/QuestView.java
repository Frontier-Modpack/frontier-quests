package dev.carb.frontierquests.api.view;

import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import dev.carb.frontierquests.view.QuestViews;

/**
 * The page of one quest for one player: {@link QuestInfo} (the same for everybody) and {@link QuestDyn} (the
 * player's status and progress). Built by {@link QuestViews}; another mod can send it in its own NPC window's
 * packets with {@link #CODEC} / {@link #LIST_CODEC}, and the client draws it as the journal does.
 */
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
