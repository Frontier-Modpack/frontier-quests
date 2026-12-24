package dev.carb.frontierquests.api.view;

import dev.carb.frontierquests.api.match.WeekTime;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

public record HappeningsView(List<Event> calendar, List<String> events, List<String> finds) {
    public static final HappeningsView NONE = new HappeningsView(List.of(), List.of(), List.of());

    public HappeningsView {
        calendar = List.copyOf(calendar);
        events = List.copyOf(events);
        finds = List.copyOf(finds);
    }

    public record Event(String id, Component name, long day, Component date) {
        private static final int WEEK = 7;

        public static final StreamCodec<RegistryFriendlyByteBuf, Event> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Event::id,
                ComponentSerialization.STREAM_CODEC, Event::name,
                ByteBufCodecs.VAR_LONG, Event::day,
                ComponentSerialization.STREAM_CODEC, Event::date,
                Event::new);

        public boolean past(long today) {
            return day < today;
        }

        public Component label(long today) {
            long days = day - today;
            Component weekday = Component.translatable("frontier_quests.gui.weekday." + WeekTime.weekday(day * 24000));
            Component when = days <= 0 ? Component.translatable("frontier_quests.gui.event.today")
                    : days == 1 ? Component.translatable("frontier_quests.gui.event.tomorrow") : days < WEEK ? weekday
                    : Component.translatable("frontier_quests.gui.event.date", weekday, date);
            return Component.translatable("frontier_quests.gui.event.on", name, when);
        }
    }

    private static final StreamCodec<io.netty.buffer.ByteBuf, List<String>> IDS = ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(1024));

    public static final StreamCodec<RegistryFriendlyByteBuf, HappeningsView> CODEC = StreamCodec.composite(
            Event.CODEC.apply(ByteBufCodecs.list(64)), HappeningsView::calendar,
            IDS, HappeningsView::events,
            IDS, HappeningsView::finds,
            HappeningsView::new);
}
