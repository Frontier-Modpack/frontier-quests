package dev.carb.frontierquests.api.view;

import dev.carb.frontierquests.api.text.Markup;
import dev.carb.frontierquests.api.text.Texts;
import dev.carb.frontierquests.quest.QuestText;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/**
 * On the page of a quest that is one answer of a choice ({@link dev.carb.frontierquests.api.quest.QuestChoice}): the
 * choice it belongs to (its id, texts and icon, the same on each of its quests) and this quest's answer ({@code label},
 * translated under {@code labelKey}). The English is in the record and the client looks for a translation, as for
 * {@link QuestInfo}. {@link OfferChoices} groups the pages of a choice into one offer.
 */
public record ChoiceInfo(String id, String keyBase, String title, String subtitle, String description, ItemStack icon,
                         String labelKey, String label) {
    public static final StreamCodec<RegistryFriendlyByteBuf, ChoiceInfo> CODEC = StreamCodec.of(
            (buf, c) -> {
                buf.writeUtf(c.id);
                buf.writeUtf(c.keyBase);
                buf.writeUtf(c.title, 1024);
                buf.writeUtf(c.subtitle, 1024);
                buf.writeUtf(c.description, 32767);
                ItemStack.OPTIONAL_STREAM_CODEC.encode(buf, c.icon);
                buf.writeUtf(c.labelKey);
                buf.writeUtf(c.label, 1024);
            },
            buf -> new ChoiceInfo(buf.readUtf(), buf.readUtf(), buf.readUtf(1024), buf.readUtf(1024), buf.readUtf(32767),
                    ItemStack.OPTIONAL_STREAM_CODEC.decode(buf), buf.readUtf(), buf.readUtf(1024)));
    public static final StreamCodec<RegistryFriendlyByteBuf, java.util.Optional<ChoiceInfo>> OPTIONAL_CODEC =
            ByteBufCodecs.optional(CODEC);

    public Component titleText(Markup.Context ctx) {
        return Markup.parse(Texts.translate(QuestText.field(keyBase, QuestText.FIELD_TITLE), title), ctx);
    }

    public Component subtitleText(Markup.Context ctx) {
        return Markup.parse(Texts.translate(QuestText.field(keyBase, QuestText.FIELD_SUBTITLE), subtitle), ctx);
    }

    public Component descriptionText(Markup.Context ctx) {
        return Markup.parse(Texts.translate(QuestText.field(keyBase, QuestText.FIELD_DESCRIPTION), description), ctx);
    }

    /** The answer that takes this quest. */
    public Component labelText(Markup.Context ctx) {
        return Markup.parse(Texts.translate(labelKey, label), ctx);
    }
}
