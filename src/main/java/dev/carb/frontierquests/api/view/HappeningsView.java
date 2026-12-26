package dev.carb.frontierquests.api.view;

import dev.carb.frontierquests.api.match.WeekTime;
import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * What goes on in the town and what the player came upon: {@code calendar}, the next day of each event the town
 * talks about, by day; {@code events}, the event quests
 * under way; {@code finds}, the quests of the journal that began by themselves with something found or seen, under way
 * and done. The quests are ids of pages the journal has.
 */
public record HappeningsView(List<Event> calendar, List<String> events, List<String> finds) {
    /** Nothing, or a pack without a story file: the journal has neither part. */
    public static final HappeningsView NONE = new HappeningsView(List.of(), List.of(), List.of());

    public HappeningsView {
        calendar = List.copyOf(calendar);
        events = List.copyOf(events);
        finds = List.copyOf(finds);
    }

    /**
     * An event of the calendar: its name and its day, as the world's day number ({@code dayTime / 24000}) and as a date of
     * the mod's own calendar ("23 April"), read for one further off than a week. Nothing else travels.
     */
    public record Event(String id, Component name, long day, Component date) {
        private static final int WEEK = 7;

        public static final StreamCodec<RegistryFriendlyByteBuf, Event> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Event::id,
                ComponentSerialization.STREAM_CODEC, Event::name,
                ByteBufCodecs.VAR_LONG, Event::day,
                ComponentSerialization.STREAM_CODEC, Event::date,
                Event::new);

        /** Its day has gone by on day {@code today}. */
        public boolean past(long today) {
            return day < today;
        }

        /** "Harvest Fair, Saturday", as it reads on day {@code today}: today, tomorrow, a weekday, or a date past the week. */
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
