package dev.carb.frontierquests.api.view;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

public record JournalGivers(Map<String, ItemStack> icons, List<String> ready) {
    public static final JournalGivers NONE = new JournalGivers(Map.of(), List.of());
    public static final StreamCodec<RegistryFriendlyByteBuf, JournalGivers> CODEC = StreamCodec.composite(
            ByteBufCodecs.map(HashMap::new, ByteBufCodecs.STRING_UTF8, ItemStack.OPTIONAL_STREAM_CODEC), JournalGivers::icons,
            ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), JournalGivers::ready,
            JournalGivers::new);

    public boolean has(String giver) {
        return icons.containsKey(giver);
    }

    public boolean same(JournalGivers other) {
        return other != null && ready.equals(other.ready) && icons.keySet().equals(other.icons.keySet())
                && icons.entrySet().stream().allMatch(e -> ItemStack.matches(e.getValue(), other.icons.get(e.getKey())));
    }
}
