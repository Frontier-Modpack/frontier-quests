package dev.carb.frontierquests.api.view;

import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

public record StoryView(int number, Title chapter, List<Part> parts, List<Past> past) {
    public static final StoryView NONE = new StoryView(-1, Title.NONE, List.of(), List.of());

    public StoryView {
        parts = List.copyOf(parts);
        past = List.copyOf(past);
    }

    public boolean present() {
        return number >= 0;
    }

    public boolean beyondWritten() {
        return present() && chapter.key().isEmpty();
    }

    public record Title(int number, String key, String english) {
        public static final Title NONE = new Title(-1, "", "");
        public static final StreamCodec<RegistryFriendlyByteBuf, Title> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, t -> t.number + 1,
                ByteBufCodecs.STRING_UTF8, Title::key,
                ByteBufCodecs.STRING_UTF8, Title::english,
                (n, key, english) -> new Title(n - 1, key, english));
    }

    public record Part(Title title, boolean done, List<String> quests, List<String> givers) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Part> CODEC = StreamCodec.composite(
                Title.CODEC, Part::title,
                ByteBufCodecs.BOOL, Part::done,
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(256)), Part::quests,
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(64)), Part::givers,
                Part::new);

        public Part {
            quests = List.copyOf(quests);
            givers = List.copyOf(givers);
        }
    }

    public record Past(Title title, List<Part> missions) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Past> CODEC = StreamCodec.composite(
                Title.CODEC, Past::title,
                Part.CODEC.apply(ByteBufCodecs.list(64)), Past::missions,
                Past::new);

        public Past {
            missions = List.copyOf(missions);
        }
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, StoryView> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, v -> v.number + 1,
            Title.CODEC, StoryView::chapter,
            Part.CODEC.apply(ByteBufCodecs.list(64)), StoryView::parts,
            Past.CODEC.apply(ByteBufCodecs.list(256)), StoryView::past,
            (n, chapter, parts, past) -> new StoryView(n - 1, chapter, parts, past));
}
