package dev.carb.frontierquests.client;

import dev.carb.frontierquests.api.client.NarrativeItemNames;
import dev.carb.frontierquests.net.JournalPackets;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.text.Markup;
import dev.carb.frontierquests.api.text.Texts;
import dev.carb.frontierquests.api.view.QuestDyn;
import dev.carb.frontierquests.api.view.QuestInfo;
import dev.carb.frontierquests.api.view.QuestRef;
import dev.carb.frontierquests.api.view.QuestView;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import dev.carb.frontierquests.api.view.JournalGivers;
import dev.carb.frontierquests.quest.JournalGiver;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * The client's copy of the player's journal, filled by {@link JournalPackets.Sync}: quest pages, their status
 * and progress, the pins, the giver names. Read by the journal screen and the HUD; {@link #version()} goes up
 * on every change so they rebuild only then. Client thread only.
 */
@org.jetbrains.annotations.ApiStatus.Internal
public final class ClientJournal {
    private static final Map<String, QuestInfo> INFOS = new LinkedHashMap<>();
    private static final Map<String, QuestDyn> DYNS = new HashMap<>();
    /** Game time at which a waiting repeatable is offered again, by quest id. */
    private static final Map<String, Long> READY_AT = new HashMap<>();
    private static final Map<String, QuestRef> REFS = new HashMap<>();
    private static List<String> pins = List.of();
    private static Map<String, Component> givers = Map.of();
    private static Map<String, ResourceLocation> skins = Map.of();
    private static dev.carb.frontierquests.api.view.StoryView story = dev.carb.frontierquests.api.view.StoryView.NONE;
    private static dev.carb.frontierquests.api.view.AlbumView album = dev.carb.frontierquests.api.view.AlbumView.NONE;
    private static dev.carb.frontierquests.api.view.TradesView trades = dev.carb.frontierquests.api.view.TradesView.NONE;
    private static dev.carb.frontierquests.api.view.HappeningsView happenings = dev.carb.frontierquests.api.view.HappeningsView.NONE;
    private static JournalGivers journalGivers = JournalGivers.NONE;
    private static int version;
    private static JournalPackets.GatherWait gather;
    private static List<QuestView> cached;

    private ClientJournal() {}

    /** The names and titles that {@code <npc>} and {@code <quest>} tags in the texts resolve to. */
    public static final Markup.Context CONTEXT = new Markup.Context() {
        @Override
        public Component itemName(ItemStack stack) {
            return NarrativeItemNames.name(stack);
        }

        @Override
        public boolean authoredWords() {
            return NarrativeItemNames.authoredWords();
        }

        @Override
        public @Nullable Component npc(String id) {
            return givers.get(id);
        }

        @Override
        public @Nullable Component player() {
            var player = Minecraft.getInstance().player;
            return player == null ? null : player.getName();
        }

        @Override
        public @Nullable Component questTitle(String id) {
            QuestInfo info = INFOS.get(id);
            if (info != null)
                return info.titleText(this);
            QuestRef ref = REFS.get(id);
            return ref == null ? null : Markup.parse(Texts.translate(dev.carb.frontierquests.quest.QuestText.field(ref.keyBase(), dev.carb.frontierquests.quest.QuestText.FIELD_TITLE), ref.title()), this);
        }
    };

    /** The context of the quest pages: like {@link #CONTEXT}, and the {@code <item>} tags get a small icon before the name. */
    public static final Markup.Context PAGE_CONTEXT = new Markup.Context() {
        @Override
        public Component itemName(ItemStack stack) {
            return CONTEXT.itemName(stack);
        }

        @Override
        public boolean authoredWords() {
            return CONTEXT.authoredWords();
        }

        @Override
        public @Nullable Component npc(String id) {
            return CONTEXT.npc(id);
        }

        @Override
        public @Nullable Component player() {
            var player = Minecraft.getInstance().player;
            return player == null ? null : player.getName();
        }

        @Override
        public @Nullable Component questTitle(String id) {
            return CONTEXT.questTitle(id);
        }

        @Override
        public boolean images() {
            return true;
        }

        @Override
        public boolean icons() {
            return true;
        }
    };

    public static void apply(JournalPackets.Sync sync) {
        if (sync.reset()) {
            INFOS.clear();
            DYNS.clear();
            READY_AT.clear();
            REFS.clear();
        }
        long now = gameTime();
        for (QuestInfo info : sync.infos())
            INFOS.put(info.id(), info);
        for (JournalPackets.DynEntry entry : sync.dyns()) {
            DYNS.put(entry.id(), entry.dyn());
            if (entry.dyn().repeatWait() > 0)
                READY_AT.put(entry.id(), now + entry.dyn().repeatWait());
            else
                READY_AT.remove(entry.id());
        }
        for (String id : sync.removed()) {
            INFOS.remove(id);
            DYNS.remove(id);
            READY_AT.remove(id);
        }
        sync.pins().ifPresent(p -> pins = List.copyOf(p));
        sync.givers().ifPresent(g -> givers = Map.copyOf(g));
        sync.skins().ifPresent(s -> skins = Map.copyOf(s));
        sync.story().ifPresent(s -> story = s);
        sync.album().ifPresent(a -> album = a);
        sync.trades().ifPresent(t -> trades = t);
        sync.happenings().ifPresent(h -> happenings = h);
        sync.journalGivers().ifPresent(g -> journalGivers = g);
        for (QuestRef ref : sync.refs())
            REFS.put(ref.id(), ref);
        changed();
    }

    /** Forgets everything (the player left the world). */
    /** The quest whose place the player has reached while others are still missing, and who they are. */
    public static void gatherWait(JournalPackets.GatherWait wait) {
        gather = wait;
        changed();
    }

    /** The names this player waits for at the current task of {@code quest}; empty when nobody. */
    /** The quest of the current wait, or null when nobody is waited for. */
    @Nullable
    public static String gatherQuest() {
        return gather != null && !gather.quest().isEmpty() && !gather.names().isEmpty() ? gather.quest() : null;
    }

    public static List<String> gatherNames(String quest) {
        return gather != null && gather.quest().equals(quest) ? gather.names() : List.of();
    }

    public static void clear() {
        gather = null;
        INFOS.clear();
        DYNS.clear();
        READY_AT.clear();
        REFS.clear();
        pins = List.of();
        givers = Map.of();
        skins = Map.of();
        story = dev.carb.frontierquests.api.view.StoryView.NONE;
        album = dev.carb.frontierquests.api.view.AlbumView.NONE;
        trades = dev.carb.frontierquests.api.view.TradesView.NONE;
        happenings = dev.carb.frontierquests.api.view.HappeningsView.NONE;
        journalGivers = JournalGivers.NONE;
        changed();
    }

    private static void changed() {
        version++;
        cached = null;
        QuestItemTooltips.rebuild(quests(), CONTEXT);
    }

    /** Called after a new client language is installed; progress and the server snapshot are retained. */
    public static void languageChanged() {
        changed();
        QuestHud.invalidate();
    }

    /** Goes up whenever the journal changes. */
    public static int version() {
        return version;
    }

    /** Every quest in the journal (pages with their status), in the order the server sent them. */
    public static List<QuestView> quests() {
        List<QuestView> list = cached;
        if (list == null) {
            list = new ArrayList<>(INFOS.size());
            for (QuestInfo info : INFOS.values()) {
                QuestDyn dyn = DYNS.get(info.id());
                if (dyn != null)
                    list.add(new QuestView(info, dyn));
            }
            cached = list = List.copyOf(list);
        }
        return list;
    }

    @Nullable
    public static QuestView quest(String id) {
        QuestInfo info = INFOS.get(id);
        QuestDyn dyn = DYNS.get(id);
        return info == null || dyn == null ? null : new QuestView(info, dyn);
    }

    /** The story part of the journal: the chapter reached and its missions; {@code StoryView.NONE} without a story file. */
    public static dev.carb.frontierquests.api.view.StoryView story() {
        return story;
    }

    /** The Album of the journal: the pages opened, with their pieces. */
    public static dev.carb.frontierquests.api.view.AlbumView album() {
        return album;
    }

    /** The trades the player has met, each with his grade and its next step. */
    public static dev.carb.frontierquests.api.view.TradesView trades() {
        return trades;
    }

    /** The events of the town and what the player came upon; {@code HappeningsView.NONE} without a story file. */
    public static dev.carb.frontierquests.api.view.HappeningsView happenings() {
        return happenings;
    }

    /** The pinned quests, in pin order (only those in the journal and active). */
    public static List<String> pins() {
        return pins;
    }

    public static boolean isPinned(String id) {
        return pins.contains(id);
    }

    /** The name of a giver; the id if the server did not name it. */
    public static Component giverName(String id) {
        Component name = givers.get(id);
        return name == null ? Component.literal(Texts.prettify(id)) : name;
    }

    /** The skin texture of a giver, or null if the server did not send one. */
    @Nullable
    public static ResourceLocation giverSkin(String id) {
        return skins.get(id);
    }

    /** The givers with no NPC: their quests are taken and handed in on the pages of the journal. */
    public static JournalGivers journalGivers() {
        return journalGivers;
    }

    /** The built-in giver "journal": nobody, so the texts do without its name ("Active", not "Active, from Journal"). */
    public static boolean isNobody(String giver) {
        return giver.isEmpty() || giver.equals(JournalGiver.DEFAULT.id()) && journalGivers.has(giver);
    }

    /** The item drawn for a giver of the journal; empty if it has none, or for an NPC. */
    public static ItemStack giverIcon(String id) {
        return journalGivers.icons().getOrDefault(id, ItemStack.EMPTY);
    }

    /** The name of a giver as the markup shows an {@code <npc>}: coloured. */
    public static Component npc(String id) {
        return giverName(id).copy().withStyle(style -> style.withColor(Markup.NPC_COLOR));
    }

    /** Ticks until a waiting repeatable is offered again; 0 if now or not waiting. */
    public static long waitLeft(String id) {
        Long at = READY_AT.get(id);
        return at == null ? 0 : Math.max(0, at - gameTime());
    }

    /** The quests under way: active ones, not counting the collections. */
    public static int activeCount() {
        int n = 0;
        for (QuestInfo info : INFOS.values()) {
            QuestDyn dyn = DYNS.get(info.id());
            if (dyn != null && dyn.status() == QuestStatus.ACTIVE && !info.collection())
                n++;
        }
        return n;
    }

    /** The world's day, as the events of the town count it. */
    public static long today() {
        Level level = Minecraft.getInstance().level;
        return level == null ? 0 : Math.floorDiv(level.getDayTime(), 24000L);
    }

    private static long gameTime() {
        Level level = Minecraft.getInstance().level;
        return level == null ? 0 : level.getGameTime();
    }
}
