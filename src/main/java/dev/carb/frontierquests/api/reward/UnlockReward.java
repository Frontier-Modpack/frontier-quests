package dev.carb.frontierquests.api.reward;

import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.RewardDef;
import dev.carb.frontierquests.api.RewardType;
import dev.carb.frontierquests.api.ValidationContext;
import dev.carb.frontierquests.api.match.RegistryMatcher;
import dev.carb.frontierquests.api.text.Markup;
import java.util.List;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * Unlocks items for the player in the shops (until then no shop trades them to them).
 * <p>JSON fields: "items" (list of item ids or #tags).
 */
public record UnlockReward(List<RegistryMatcher<Item>> items) implements RewardDef {
    /** Names shared by the journal preview and the completion notice, each item with its tooltip. */
    public Component itemNames() {
        MutableComponent names = Component.empty();
        for (var matcher : items) {
            if (!names.getSiblings().isEmpty()) names.append(", ");
            if (matcher.isTag()) {
                var id = matcher.tag().location();
                names.append(Component.translatableWithFallback(
                        "tag.item." + id.getNamespace() + "." + id.getPath().replace('/', '.'),
                        dev.carb.frontierquests.api.text.Texts.prettify(id.getPath())));
            } else {
                names.append(BuiltInRegistries.ITEM.getOptional(matcher.id())
                        .map(item -> Markup.itemName(new ItemStack(item), 1)).orElse(Component.literal(matcher.id().toString())));
            }
        }
        return names;
    }

    public static final RewardType<UnlockReward> TYPE = new RewardType<>(FrontierQuests.id("unlock"), RecordCodecBuilder.mapCodec(i -> i.group(
            RegistryMatcher.ITEM.listOf().fieldOf("items").forGetter(UnlockReward::items)
    ).apply(i, UnlockReward::new)));

    @Override
    public RewardType<?> type() {
        return TYPE;
    }

    @Override
    public void validate(ValidationContext ctx) {
        items.forEach(ctx::ref);
    }
}
