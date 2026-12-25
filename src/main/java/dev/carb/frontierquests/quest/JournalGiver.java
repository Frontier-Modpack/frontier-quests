package dev.carb.frontierquests.quest;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.carb.frontierquests.api.GiverInfo;
import dev.carb.frontierquests.api.match.ItemSpec;
import java.util.Optional;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

public record JournalGiver(String id, Component displayName, Optional<ItemStack> icon, Optional<ResourceLocation> skin)
        implements GiverInfo {
    public static final JournalGiver DEFAULT = new JournalGiver("journal",
            Component.translatable("giver.frontier_quests.journal"), Optional.empty(), Optional.empty());

    public record Definition(String name, Optional<ItemSpec> icon, Optional<ResourceLocation> skin) {
        public static final Codec<Definition> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(Definition::name),
                ItemSpec.CODEC.optionalFieldOf("icon").forGetter(Definition::icon),
                ResourceLocation.CODEC.optionalFieldOf("skin").forGetter(Definition::skin)
        ).apply(i, Definition::new));
        static final Set<String> FIELDS = Set.of("name", "icon", "skin");

        JournalGiver at(ResourceLocation file) {
            String key = "giver." + file.getNamespace() + "." + file.getPath().replace('/', '.');
            return new JournalGiver(file.getPath(), Component.translatableWithFallback(key, name),
                    icon.map(spec -> spec.toStack(1)).filter(stack -> !stack.isEmpty()), skin);
        }
    }

    @Override
    public boolean inJournal() {
        return true;
    }
}
