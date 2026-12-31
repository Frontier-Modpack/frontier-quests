package dev.carb.frontierquests.net;

import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.view.QuestDyn;
import dev.carb.frontierquests.api.view.QuestInfo;
import dev.carb.frontierquests.api.view.QuestRef;
import dev.carb.frontierquests.api.view.QuestView;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/** The network messages of the quest screens. Protocol version {@link QuestNet#PROTOCOL}. */
public final class JournalPackets {
    private JournalPackets() {}

    /** A quest's player-specific part, by id. */
    public record DynEntry(String id, QuestDyn dyn) {
        static final StreamCodec<RegistryFriendlyByteBuf, DynEntry> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, DynEntry::id,
                QuestDyn.CODEC, DynEntry::dyn,
                DynEntry::new);
    }

    /**
     * Server → client: the journal, or what changed in it. {@code reset} starts over (login, reload, the quest
     * book changed): the client forgets everything it had; the journal of a long book arrives in several of
     * these in a row, only the first with {@code reset}. {@code infos} are pages the client does not have (or
     * that changed), {@code dyns} the quests whose status, progress or pin changed, {@code removed} quests that
     * left the journal. {@code pins}, {@code givers} (display names for {@code <npc>} and the left column), {@code skins}
     * (the givers' skin textures, for their faces),
     * {@code journalGivers} (the givers with no NPC, whose quests are taken and handed in on the journal) and
     * {@code refs} (titles for {@code <quest>} links to quests not in the journal) are sent whole when they differ.
     */
    public record Sync(boolean reset, List<QuestInfo> infos, List<DynEntry> dyns, List<String> removed,
                       Optional<List<String>> pins, Optional<Map<String, Component>> givers,
                       Optional<Map<String, ResourceLocation>> skins, List<QuestRef> refs,
                       Optional<dev.carb.frontierquests.api.view.StoryView> story,
                       Optional<dev.carb.frontierquests.api.view.AlbumView> album,
                       Optional<dev.carb.frontierquests.api.view.TradesView> trades,
                       Optional<dev.carb.frontierquests.api.view.HappeningsView> happenings,
                       Optional<dev.carb.frontierquests.api.view.JournalGivers> journalGivers) implements CustomPacketPayload {
        /** Without the story part, the Album, the trades, the happenings and the givers of the journal (unchanged). */
        public Sync(boolean reset, List<QuestInfo> infos, List<DynEntry> dyns, List<String> removed,
                    Optional<List<String>> pins, Optional<Map<String, Component>> givers,
                    Optional<Map<String, ResourceLocation>> skins, List<QuestRef> refs) {
            this(reset, infos, dyns, removed, pins, givers, skins, refs, Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());
        }

        public static final Type<Sync> TYPE = new Type<>(FrontierQuests.id("journal"));
        private static final StreamCodec<ByteBuf, List<String>> STRINGS = ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list());
        private static final StreamCodec<RegistryFriendlyByteBuf, Map<String, Component>> GIVERS =
                ByteBufCodecs.map(HashMap::new, ByteBufCodecs.STRING_UTF8, ComponentSerialization.STREAM_CODEC);
        private static final StreamCodec<RegistryFriendlyByteBuf, Map<String, ResourceLocation>> SKINS =
                ByteBufCodecs.map(HashMap::new, ByteBufCodecs.STRING_UTF8, ResourceLocation.STREAM_CODEC);
        public static final StreamCodec<RegistryFriendlyByteBuf, Sync> CODEC = StreamCodec.of(
                (buf, s) -> {
                    buf.writeBoolean(s.reset);
                    QuestInfo.CODEC.apply(ByteBufCodecs.list()).encode(buf, s.infos);
                    DynEntry.CODEC.apply(ByteBufCodecs.list()).encode(buf, s.dyns);
                    STRINGS.encode(buf, s.removed);
                    ByteBufCodecs.optional(STRINGS).encode(buf, s.pins);
                    ByteBufCodecs.optional(GIVERS).encode(buf, s.givers);
                    ByteBufCodecs.optional(SKINS).encode(buf, s.skins);
                    QuestRef.CODEC.apply(ByteBufCodecs.list()).encode(buf, s.refs);
                    ByteBufCodecs.optional(dev.carb.frontierquests.api.view.StoryView.CODEC).encode(buf, s.story);
                    ByteBufCodecs.optional(dev.carb.frontierquests.api.view.AlbumView.CODEC).encode(buf, s.album);
                    ByteBufCodecs.optional(dev.carb.frontierquests.api.view.TradesView.CODEC).encode(buf, s.trades);
                    ByteBufCodecs.optional(dev.carb.frontierquests.api.view.HappeningsView.CODEC).encode(buf, s.happenings);
                    ByteBufCodecs.optional(dev.carb.frontierquests.api.view.JournalGivers.CODEC).encode(buf, s.journalGivers);
                },
                buf -> new Sync(buf.readBoolean(), QuestInfo.CODEC.apply(ByteBufCodecs.list()).decode(buf),
                        DynEntry.CODEC.apply(ByteBufCodecs.list()).decode(buf), STRINGS.decode(buf),
                        ByteBufCodecs.optional(STRINGS).decode(buf), ByteBufCodecs.optional(GIVERS).decode(buf),
                        ByteBufCodecs.optional(SKINS).decode(buf), QuestRef.CODEC.apply(ByteBufCodecs.list()).decode(buf),
                        ByteBufCodecs.optional(dev.carb.frontierquests.api.view.StoryView.CODEC).decode(buf),
                        ByteBufCodecs.optional(dev.carb.frontierquests.api.view.AlbumView.CODEC).decode(buf),
                        ByteBufCodecs.optional(dev.carb.frontierquests.api.view.TradesView.CODEC).decode(buf),
                        ByteBufCodecs.optional(dev.carb.frontierquests.api.view.HappeningsView.CODEC).decode(buf),
                        ByteBufCodecs.optional(dev.carb.frontierquests.api.view.JournalGivers.CODEC).decode(buf)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** What a toast announces. */
    public enum ToastKind { ACCEPTED, COMPLETED, FOUND, PLACE, TASK, JOIN }

    /**
     * Server → client: a quest or task toast, with the body's full translation key and English fallback.
     * {@code companion}: for {@link ToastKind#JOIN}, the name of who took the quest; "" otherwise.
     */
    public record Toast(ToastKind kind, ItemStack icon, String textKey, String title, boolean main, String companion)
            implements CustomPacketPayload {
        public static final Type<Toast> TYPE = new Type<>(FrontierQuests.id("toast"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Toast> CODEC = StreamCodec.composite(
                ByteBufCodecs.idMapper(i -> ToastKind.values()[i], ToastKind::ordinal), Toast::kind,
                ItemStack.OPTIONAL_STREAM_CODEC, Toast::icon,
                ByteBufCodecs.STRING_UTF8, Toast::textKey,
                ByteBufCodecs.STRING_UTF8, Toast::title,
                ByteBufCodecs.BOOL, Toast::main,
                ByteBufCodecs.STRING_UTF8, Toast::companion,
                Toast::new);

        public Toast(ToastKind kind, ItemStack icon, String textKey, String title, boolean main) {
            this(kind, icon, textKey, title, main, "");
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Server → client: "{giver} has work for you". {@code count} quests were offered at once by {@code giver} (id, "" for
     * none) and {@code giverName} is its name; {@code title}/{@code keyBase}/{@code icon} are those of the first.
     */
    /** Who the player is still waiting for at a place everyone must reach; an empty quest id clears it. */
    public record GatherWait(String quest, List<String> names) implements CustomPacketPayload {
        public static final Type<GatherWait> TYPE = new Type<>(FrontierQuests.id("gather_wait"));
        public static final StreamCodec<RegistryFriendlyByteBuf, GatherWait> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, GatherWait::quest,
                ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), GatherWait::names,
                GatherWait::new);

        @Override
        public Type<GatherWait> type() {
            return TYPE;
        }
    }

    public record OfferedToast(String giver, Component giverName, int count, ItemStack icon, String keyBase, String title) implements CustomPacketPayload {
        public static final Type<OfferedToast> TYPE = new Type<>(FrontierQuests.id("toast_offered"));
        public static final StreamCodec<RegistryFriendlyByteBuf, OfferedToast> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, OfferedToast::giver,
                ComponentSerialization.STREAM_CODEC, OfferedToast::giverName,
                ByteBufCodecs.VAR_INT, OfferedToast::count,
                ItemStack.OPTIONAL_STREAM_CODEC, OfferedToast::icon,
                ByteBufCodecs.STRING_UTF8, OfferedToast::keyBase,
                ByteBufCodecs.STRING_UTF8, OfferedToast::title,
                OfferedToast::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /**
     * Server → client: the player reached a new chapter of the story: its number and
     * its title, as a translation key with the English of the story file; shown as the chapter card
     * ({@code client.ChapterCard}). {@code moreToCome}: he closed the last chapter written and the story goes on with an
     * update; there is no title then.
     */
    public record ChapterToast(int number, String key, String title, boolean moreToCome) implements CustomPacketPayload {
        public static final Type<ChapterToast> TYPE = new Type<>(FrontierQuests.id("toast_chapter"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ChapterToast> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, ChapterToast::number,
                ByteBufCodecs.STRING_UTF8, ChapterToast::key,
                ByteBufCodecs.STRING_UTF8, ChapterToast::title,
                ByteBufCodecs.BOOL, ChapterToast::moreToCome,
                ChapterToast::new);

        static ChapterToast moreToCome(int number) {
            return new ChapterToast(number, "", "", true);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** Server → client: a read-only snapshot of a quest another player shared in chat. */
    public record SharedQuest(Component sender, QuestView view, Component giverName) implements CustomPacketPayload {
        public static final Type<SharedQuest> TYPE = new Type<>(FrontierQuests.id("shared_quest"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SharedQuest> CODEC = StreamCodec.composite(
                ComponentSerialization.STREAM_CODEC, SharedQuest::sender,
                QuestView.CODEC, SharedQuest::view,
                ComponentSerialization.STREAM_CODEC, SharedQuest::giverName,
                SharedQuest::new);

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** What the journal asks the server to do. {@code ACCEPT}, {@code DELIVER}: a quest of a giver with no NPC. {@code GO_AHEAD}: go on without the players a shared quest waits for. {@code REFRESH}, of no quest: it was opened, send what changed (the days of the events). */
    public enum ActionKind { PIN, UNPIN, ABANDON, CHECKMARK, SHARE, REFRESH, ACCEPT, DELIVER, JOIN, GO_AHEAD }

    /** Client → server: a journal button on a quest. */
    public record Action(ActionKind kind, String quest, int task) implements CustomPacketPayload {
        public static final Type<Action> TYPE = new Type<>(FrontierQuests.id("journal_action"));
        public static final StreamCodec<FriendlyByteBuf, Action> CODEC = StreamCodec.composite(
                ByteBufCodecs.idMapper(i -> ActionKind.values()[Math.floorMod(i, ActionKind.values().length)], ActionKind::ordinal), Action::kind,
                ByteBufCodecs.STRING_UTF8, Action::quest,
                ByteBufCodecs.VAR_INT, Action::task,
                Action::new);

        public Action(ActionKind kind, String quest) {
            this(kind, quest, -1);
        }

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
