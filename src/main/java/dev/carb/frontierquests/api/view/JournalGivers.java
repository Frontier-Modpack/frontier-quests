package dev.carb.frontierquests.api.view;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

/**
 * The givers whose quests are taken and handed in on the journal itself
 * ({@link dev.carb.frontierquests.api.GiverInfo#inJournal}).
 *
 * @param icons the id of each, with the item drawn for it (empty: none)
 * @param ready their quests under way with every task done and nobody to wait for: only handing in is left
 */
public record JournalGivers(Map<String, ItemStack> icons, List<String> ready) {
    public static final JournalGivers NONE = new JournalGivers(Map.of(), List.of());
    public static final StreamCodec<RegistryFriendlyByteBuf, JournalGivers> CODEC = StreamCodec.composite(
            ByteBufCodecs.map(HashMap::new, ByteBufCodecs.STRING_UTF8, ItemStack.OPTIONAL_STREAM_CODEC), JournalGivers::icons,
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), JournalGivers::ready,
            JournalGivers::new);

    public boolean has(String giver) {
        return icons.containsKey(giver);
    }

    /** Item stacks have no equality of their own: compared by what they are, so an unchanged list is not sent again. */
    public boolean same(JournalGivers other) {
        return other != null && ready.equals(other.ready) && icons.keySet().equals(other.icons.keySet())
                && icons.entrySet().stream().allMatch(e -> ItemStack.matches(e.getValue(), other.icons.get(e.getKey())));
    }
}
