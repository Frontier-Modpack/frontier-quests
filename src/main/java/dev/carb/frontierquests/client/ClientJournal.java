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

@org.jetbrains.annotations.ApiStatus.Internal
public final class ClientJournal {
    private static final Map<String, QuestInfo> INFOS = new LinkedHashMap<>();
    private static final Map<String, QuestDyn> DYNS = new HashMap<>();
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

    public static void gatherWait(JournalPackets.GatherWait wait) {
        gather = wait;
        changed();
    }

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

    public static void languageChanged() {
        changed();
        QuestHud.invalidate();
    }

    public static int version() {
        return version;
    }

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

    public static dev.carb.frontierquests.api.view.StoryView story() {
        return story;
    }

    public static dev.carb.frontierquests.api.view.AlbumView album() {
        return album;
    }

    public static dev.carb.frontierquests.api.view.TradesView trades() {
        return trades;
    }

    public static dev.carb.frontierquests.api.view.HappeningsView happenings() {
        return happenings;
    }

    public static List<String> pins() {
        return pins;
    }

    public static boolean isPinned(String id) {
        return pins.contains(id);
    }

    public static Component giverName(String id) {
        Component name = givers.get(id);
        return name == null ? Component.literal(Texts.prettify(id)) : name;
    }

    @Nullable
    public static ResourceLocation giverSkin(String id) {
        return skins.get(id);
    }

    public static JournalGivers journalGivers() {
        return journalGivers;
    }

    public static boolean isNobody(String giver) {
        return giver.isEmpty() || giver.equals(JournalGiver.DEFAULT.id()) && journalGivers.has(giver);
    }

    public static ItemStack giverIcon(String id) {
        return journalGivers.icons().getOrDefault(id, ItemStack.EMPTY);
    }

    public static Component npc(String id) {
        return giverName(id).copy().withStyle(style -> style.withColor(Markup.NPC_COLOR));
    }

    public static long waitLeft(String id) {
        Long at = READY_AT.get(id);
        return at == null ? 0 : Math.max(0, at - gameTime());
    }

    public static int activeCount() {
        int n = 0;
        for (QuestInfo info : INFOS.values()) {
            QuestDyn dyn = DYNS.get(info.id());
            if (dyn != null && dyn.status() == QuestStatus.ACTIVE && !info.collection())
                n++;
        }
        return n;
    }

    public static long today() {
        Level level = Minecraft.getInstance().level;
        return level == null ? 0 : Math.floorDiv(level.getDayTime(), 24000L);
    }

    private static long gameTime() {
        Level level = Minecraft.getInstance().level;
        return level == null ? 0 : level.getGameTime();
    }
}
