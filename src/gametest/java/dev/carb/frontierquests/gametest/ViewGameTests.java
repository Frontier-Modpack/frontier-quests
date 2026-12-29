package dev.carb.frontierquests.gametest;

import com.mojang.authlib.GameProfile;
import dev.carb.frontierquests.FrontierQuests;
import dev.carb.frontierquests.api.FrontierQuestsApi;
import dev.carb.frontierquests.api.GiverInfo;
import dev.carb.frontierquests.api.match.ItemMatcher;
import dev.carb.frontierquests.api.match.RegistryMatcher;
import dev.carb.frontierquests.net.JournalPackets;
import dev.carb.frontierquests.net.JournalSync;
import dev.carb.frontierquests.net.OfferedToasts;
import dev.carb.frontierquests.net.QuestNet;
import dev.carb.frontierquests.progress.QuestProgress;
import dev.carb.frontierquests.progress.QuestStates;
import dev.carb.frontierquests.api.quest.QuestStatus;
import dev.carb.frontierquests.api.quest.Quest;
import dev.carb.frontierquests.quest.Quests;
import dev.carb.frontierquests.registry.QuestItems;
import dev.carb.frontierquests.runtime.QuestRuntime;
import dev.carb.frontierquests.api.text.Markup;
import dev.carb.frontierquests.view.JournalView;
import dev.carb.frontierquests.view.Pins;
import dev.carb.frontierquests.api.view.QuestDyn;
import dev.carb.frontierquests.api.view.QuestInfo;
import dev.carb.frontierquests.api.view.QuestRef;
import dev.carb.frontierquests.api.view.QuestView;
import dev.carb.frontierquests.view.QuestViews;
import dev.carb.frontierquests.api.view.RewardInfo;
import dev.carb.frontierquests.api.view.TaskInfo;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.KeybindContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;
import dev.carb.frontierquests.api.quest.AcceptResult;
import dev.carb.frontierquests.api.quest.GiveResult;

/**
 * The quest screens' server side (F2.3): the markup parser, the pages and the journal built for a player, the
 * diff the sync sends, pins and auto-pin, the Quest Journal item. Quests are in test_views.json. The screens
 * themselves are client code and are only compiled here, not run.
 */
@GameTestHolder(FrontierQuests.MODID)
@PrefixGameTestTemplate(false)
public class ViewGameTests {
    private static final String V = "test_views/";
    private static final String NPC = "test_vw_npc";

    private static ServerPlayer player(GameTestHelper helper, String name) {
        return FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "vw-" + name));
    }

    private static void registerGivers() {
        for (String id : List.of(NPC, "test_vw_target", "test_vw_stranger", "test_vw_bulk")) {
            String name = id.equals(NPC) ? "Old Tobin" : id;
            FrontierQuestsApi.get().registerGiver(new GiverInfo() {
                @Override
                public String id() {
                    return id;
                }

                @Override
                public Component displayName() {
                    return Component.literal(name);
                }
            });
        }
    }


    private static Quest quest(String id) {
        Quest quest = Quests.book().quest(V + id);
        if (quest == null)
            throw new GameTestAssertException("quest " + id + " did not load");
        return quest;
    }

    private static void give(GameTestHelper helper, ServerPlayer p, String id) {
        helper.assertValueEqual(QuestStates.give(p, V + id, true), GiveResult.OK, "give " + id);
    }

    private static void accept(GameTestHelper helper, ServerPlayer p, String id) {
        helper.assertValueEqual(QuestStates.accept(p, V + id), AcceptResult.OK, "accept " + id);
    }

    @Nullable
    private static QuestView inJournal(ServerPlayer p, String id) {
        for (QuestView view : JournalView.of(p).quests())
            if (view.id().equals(V + id))
                return view;
        return null;
    }

    /** All the packets one flush produces. */
    private static List<JournalPackets.Sync> flush(ServerPlayer p) {
        List<JournalPackets.Sync> out = new ArrayList<>();
        JournalSync.flush(p, out::add);
        return out;
    }

    private static int count(List<JournalPackets.Sync> packets, java.util.function.Function<JournalPackets.Sync, Integer> part) {
        return packets.stream().mapToInt(part::apply).sum();
    }

    private static String plain(Component c) {
        return c.getString();
    }

    private static List<Component> flat(Component c) {
        List<Component> out = new ArrayList<>();
        collect(c, out);
        return out;
    }

    private static void collect(Component c, List<Component> out) {
        out.add(c);
        c.getSiblings().forEach(s -> collect(s, out));
    }

    /** The first component in the tree whose own style satisfies the test. */
    @Nullable
    private static Component find(Component root, java.util.function.Predicate<Style> test) {
        for (Component c : flat(root))
            if (test.test(c.getStyle()))
                return c;
        return null;
    }

    // --- the markup ---

    @GameTest(template = "empty")
    public static void diaryWeightsKeepNumericUnitsUntilTheClientReadsThem(GameTestHelper helper) {
        Component parsed = Markup.parse("<weight:25>");
        Component weight = parsed.getSiblings().get(0).getSiblings().get(0);
        helper.assertTrue(weight.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents,
                "weight stays a translatable component rather than a server-formatted string");
        var contents = (net.minecraft.network.chat.contents.TranslatableContents) weight.getContents();
        helper.assertValueEqual(contents.getKey(), "measurement.frontier.weight", "shared client measurement marker");
        helper.assertValueEqual(contents.getArgs()[0], 25, "whole ounces survive markup");
        for (String invalid : List.of("<weight:bad>", "<weight:-1>", "<weight:2147483648>"))
            helper.assertValueEqual(plain(Markup.parse(invalid)), invalid, "invalid weights remain readable");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void markupIllustrations(GameTestHelper helper) {
        String image = "<image:frontier:textures/quests/panning.png>";
        Markup.Context page = new Markup.Context() {
            @Override
            public boolean images() { return true; }
        };
        Component parsed = Markup.parse("<b>Before" + image + "after</b>", page);
        Component marker = find(parsed, style -> (Markup.IMAGE_MARKER + "frontier:textures/quests/panning.png")
                .equals(style.getInsertion()));
        helper.assertTrue(marker != null, "page receives an image marker");
        helper.assertValueEqual(plain(parsed), "Before\uFFFCafter", "image stays between paragraphs");
        helper.assertTrue(find(parsed, style -> style.isBold()) != null, "text formatting survives");
        helper.assertValueEqual(Markup.strip("Before" + image + "after"), "Beforeafter", "chat and logs omit images");
        for (String invalid : List.of("<image:https://example.com/image.png>", "<image:frontier:../image.png>",
                "<image:frontier:textures/../image.png>", "<image:frontier:textures/quests/image.jpg>", "<image:>"))
            helper.assertValueEqual(plain(Markup.parse(invalid, page)), invalid, "invalid image stays plain");
        helper.assertValueEqual(plain(Markup.parse(image + image, page)), "\uFFFC\uFFFC", "consecutive images");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void markupPlainAndFormatting(GameTestHelper helper) {
        helper.assertValueEqual(plain(Markup.parse("just text")), "just text", "plain");
        helper.assertValueEqual(plain(Markup.parse("")), "", "empty");
        helper.assertValueEqual(plain(Markup.parse("a <hl>gold</hl> word")), "a gold word", "tags are not in the text");
        Component hl = find(Markup.parse("a <hl>gold</hl> word"), s -> s.getColor() != null && s.getColor().getValue() == Markup.HIGHLIGHT);
        helper.assertTrue(hl != null && plain(hl).equals("gold"), "hl colours only its text");
        Component nested = Markup.parse("<b>bold <i>both</i></b> <u>under</u> <color:#336699>blue</color>");
        helper.assertValueEqual(plain(nested), "bold both under blue", "nested text");
        Component both = find(nested, s -> s.isBold() && s.isItalic());
        helper.assertTrue(both != null && plain(both).equals("both"), "bold and italic add up");
        helper.assertTrue(find(nested, s -> s.isUnderlined()) != null, "underline");
        helper.assertTrue(find(nested, s -> s.getColor() != null && s.getColor().getValue() == 0x336699) != null, "colour tag");
        helper.assertValueEqual(plain(Markup.parse("<hl>never closed")), "never closed", "an open tag is closed at the end");
        helper.assertValueEqual(plain(Markup.parse("line one\nline two")), "line one\nline two", "newlines stay");
        helper.assertValueEqual(Markup.strip("<hl>Seed</hl> <item:minecraft:wheat_seeds*8>"), "Seed 8 Wheat Seeds", "strip");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void markupBrokenTagsStayPlain(GameTestHelper helper) {
        String[] samples = {"a < b > c", "<foo>bar</foo>", "</hl>stray", "<hl", "<>", "<item:>", "<item:minecraft:no_such_item>",
                "<item:minecraft:stone*0>", "<item:minecraft:stone*x>", "<tag:#minecraft:no_such_tag>", "<pos:1,2>", "<pos:a,b,c>",
                "<color:notacolor>x</color>", "<hl:oops>x</hl>", "<<hl>>x", "<npc:>", "<quest:>", "<item:minecraft:stone", "x<"};
        for (String s : samples) {
            String shown = plain(Markup.parse(s));
            helper.assertTrue(!shown.isEmpty() || s.isEmpty(), "'" + s + "' is shown, not eaten");
        }
        helper.assertValueEqual(plain(Markup.parse("a < b > c")), "a < b > c", "comparison signs");
        helper.assertValueEqual(plain(Markup.parse("<foo>bar</foo>")), "<foo>bar</foo>", "unknown tag");
        helper.assertValueEqual(plain(Markup.parse("</hl>stray")), "</hl>stray", "stray closing tag");
        helper.assertValueEqual(plain(Markup.parse("<item:minecraft:no_such_item>")), "<item:minecraft:no_such_item>", "unknown item");
        helper.assertValueEqual(plain(Markup.parse("<pos:1,2>")), "<pos:1,2>", "short position");
        // never throws, whatever the garbage
        Random random = new Random(42);
        String alphabet = "<>/:*#,hlbiuitemnpcoskey ab12\n";
        for (int n = 0; n < 2000; n++) {
            StringBuilder sb = new StringBuilder();
            for (int i = random.nextInt(40); i > 0; i--)
                sb.append(alphabet.charAt(random.nextInt(alphabet.length())));
            Markup.parse(sb.toString());
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void markupPlayerName(GameTestHelper helper) {
        Markup.Context reader = new Markup.Context() {
            @Override
            public Component player() {
                return Component.literal("Robin");
            }
        };
        helper.assertValueEqual(plain(Markup.parse("Morning, <player>!", reader)), "Morning, Robin!", "the reader's name");
        helper.assertValueEqual(plain(Markup.parse("Morning, <player>!")), "Morning, friend!", "a kind word when the name is unknown");
        helper.assertValueEqual(plain(Markup.parse("<player:x>", reader)), "<player:x>", "an argument is not the tag");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void markupLeafTags(GameTestHelper helper) {
        Markup.Context ctx = new Markup.Context() {
            @Override
            public Component npc(String id) {
                return id.equals("tobin") ? Component.literal("Old Tobin") : null;
            }

            @Override
            public Component questTitle(String id) {
                return id.equals("farmer/x") ? Component.literal("Seed Hunting") : null;
            }
        };
        Component item = Markup.parse("<item:minecraft:wheat_seeds*8>", ctx);
        helper.assertValueEqual(plain(item), "8 Wheat Seeds", "item with a count");
        Component hover = find(item, s -> s.getHoverEvent() != null);
        helper.assertTrue(hover != null && hover.getStyle().getHoverEvent().getAction() == HoverEvent.Action.SHOW_ITEM, "item hover shows the item");
        HoverEvent.ItemStackInfo info = hover.getStyle().getHoverEvent().getValue(HoverEvent.Action.SHOW_ITEM);
        helper.assertTrue(info.getItemStack().is(Items.WHEAT_SEEDS), "the hover item is the one named");
        helper.assertValueEqual(plain(Markup.parse("<item:minecraft:wheat_seeds>", ctx)), "Wheat Seeds", "item without a count");
        helper.assertValueEqual(plain(Markup.parse("<tag:#minecraft:planks>", ctx)).isEmpty(), false, "tag shows its first item");
        helper.assertTrue(find(Markup.parse("<tag:minecraft:planks>", ctx), s -> s.getHoverEvent() != null) != null, "tag works without the #");
        helper.assertValueEqual(plain(Markup.parse("see <npc:tobin>", ctx)), "see Old Tobin", "npc name");
        helper.assertValueEqual(plain(Markup.parse("see <npc:nobody>", ctx)), "see nobody", "unknown npc falls back to the id");
        Component pos = Markup.parse("at <pos:353, 71,-18>", ctx);
        helper.assertValueEqual(plain(pos), "at 353, 71, -18", "position");
        Component posPart = find(pos, s -> s.getClickEvent() != null);
        helper.assertTrue(posPart != null && posPart.getStyle().getClickEvent().getAction() == ClickEvent.Action.COPY_TO_CLIPBOARD
                && posPart.getStyle().getClickEvent().getValue().equals("353 71 -18"), "position click copies");
        Component key = find(Markup.parse("<key:key.sneak>", ctx), s -> false);
        boolean keybind = false;
        for (Component c : flat(Markup.parse("<key:key.sneak>", ctx)))
            keybind |= c.getContents() instanceof KeybindContents k && k.getName().equals("key.sneak");
        helper.assertTrue(keybind, "keybind component");
        Component quest = Markup.parse("go to <quest:farmer/x>", ctx);
        helper.assertValueEqual(plain(quest), "go to Seed Hunting", "quest title");
        Component link = find(quest, s -> s.getClickEvent() != null);
        helper.assertTrue(link != null && link.getStyle().getClickEvent().getAction() == ClickEvent.Action.CHANGE_PAGE
                && link.getStyle().getClickEvent().getValue().equals(Markup.QUEST_LINK + "farmer/x"), "quest link click");
        helper.assertValueEqual(plain(Markup.parse("<quest:unknown/q>", ctx)), "unknown/q", "unknown quest shows its id");
        helper.succeed();
    }

    // --- pages ---

    @GameTest(template = "empty")
    public static void markupCanonicalNarrativeItems(GameTestHelper helper) {
        Markup.Context narrative = new Markup.Context() {
            @Override
            public Component itemName(ItemStack stack) {
                return Component.literal("English Carrot");
            }

            @Override
            public boolean icons() {
                return true;
            }
        };
        Component reference = Markup.parse("<item:minecraft:carrot|carote>", narrative);
        helper.assertValueEqual(plain(reference), Markup.ICON_GLYPH + "English Carrot", "client name replaces words of another language");
        Markup.Context sameLanguage = new Markup.Context() {
            @Override
            public Component itemName(ItemStack stack) {
                return Component.literal("Carota");
            }

            @Override
            public boolean authoredWords() {
                return true;
            }
        };
        helper.assertValueEqual(plain(Markup.parse("<item:minecraft:carrot|carote>", sameLanguage)), "carote", "words win when Minecraft reads the story language");
        helper.assertValueEqual(plain(Markup.parse("<item:minecraft:carrot>", sameLanguage)), "Carota", "client name without words");
        helper.assertTrue(Markup.hasIcon(reference), "narrative reference reserves an icon");
        Component hover = find(reference, s -> s.getHoverEvent() != null);
        helper.assertTrue(hover != null && hover.getStyle().getHoverEvent().getValue(HoverEvent.Action.SHOW_ITEM)
                .getItemStack().is(Items.CARROT), "canonical name keeps the actual item hover");
        helper.assertValueEqual(plain(Markup.parse("<item:missing:fish|fallback>", narrative)), "fallback", "missing mod preserves readable alias");
        helper.assertValueEqual(plain(Markup.parse("<item:minecraft:carrot|carote>")), "carote", "ordinary server context remains independent of client policy");
        Component dialogue = Component.translatableWithFallback("frontier.test.inline", "Bring %s", "<item:minecraft:carrot|carote>")
                .withStyle(net.minecraft.ChatFormatting.BOLD);
        Component parsed = Markup.parse(dialogue, narrative);
        helper.assertValueEqual(plain(parsed), "Bring " + Markup.ICON_GLYPH + "English Carrot", "dialogue parses markup after translation arguments");
        helper.assertTrue(find(parsed, Style::isBold) != null, "dialogue preserves inherited formatting");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void pageStructure(GameTestHelper helper) {
        registerGivers();
        ServerPlayer p = player(helper, "page");
        QuestView seeds = QuestViews.page(p, quest("seeds"));
        QuestInfo info = seeds.info();
        helper.assertValueEqual(info.id(), V + "seeds", "id");
        helper.assertValueEqual(info.giver(), Optional.of(NPC), "giver inherited from the line");
        helper.assertTrue(info.main() && !info.abandonable() && !info.teaser(), "flags");
        helper.assertTrue(info.icon().is(Items.WHEAT_SEEDS), "icon");
        helper.assertValueEqual(info.keyBase(), "quest.frontier_quests.test_views.seeds", "translation key base");
        helper.assertValueEqual(plain(info.titleText(Markup.Context.NONE)), "Seeds for Tobin", "title text with markup");
        helper.assertValueEqual(seeds.dyn().status(), QuestStatus.OFFERED, "a page of an offered quest says OFFERED");
        helper.assertValueEqual(info.tasks().size(), 1, "one task");
        TaskInfo task = info.tasks().get(0);
        helper.assertTrue(task.kind() == TaskInfo.Kind.DELIVER && task.target() == 8 && task.mode() == TaskInfo.DeliverMode.TAKEN
                && task.npc().equals(NPC), "an item task of a delivery quest is a delivery, taken by the giver");
        helper.assertTrue(task.icon().is(Items.WHEAT_SEEDS), "task icon");
        Component label = task.autoLabel(Markup.Context.NONE);
        helper.assertTrue(label.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
                && t.getKey().equals("frontier_quests.task.deliver"), "automatic label is a translation key");
        // rewards: item, two xp lines, loot and unlock are shown; command and trigger are not
        List<RewardInfo> rewards = info.rewards();
        helper.assertValueEqual(rewards.size(), 5, "shown rewards");
        helper.assertTrue(rewards.get(0).isItem() && rewards.get(0).stack().is(Items.COPPER_INGOT) && rewards.get(0).stack().getCount() == 3, "item reward");
        helper.assertTrue(rewards.stream().filter(r -> !r.isItem()).count() == 4, "text rewards");
        // the description is in the record as written, markup untouched
        helper.assertTrue(info.description().contains("<item:minecraft:wheat_seeds*8>"), "raw description");
        String shown = plain(info.descriptionText(Markup.Context.NONE));
        helper.assertTrue(shown.contains("8 Wheat Seeds") && shown.contains("353, 71, -18") && !shown.contains("<"), "markup applied: " + shown);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void taskKinds(GameTestHelper helper) {
        registerGivers();
        ServerPlayer p = player(helper, "kinds");
        QuestInfo info = QuestViews.page(p, quest("tasks")).info();
        TaskInfo.Kind[] expected = {TaskInfo.Kind.TALK, TaskInfo.Kind.LOCATION, TaskInfo.Kind.ITEM, TaskInfo.Kind.DELIVER, TaskInfo.Kind.DELIVER,
                TaskInfo.Kind.TRIGGER, TaskInfo.Kind.COUNTER, TaskInfo.Kind.KILL, TaskInfo.Kind.BREAK_BLOCK, TaskInfo.Kind.PLACE_BLOCK,
                TaskInfo.Kind.CRAFT, TaskInfo.Kind.USE_BLOCK, TaskInfo.Kind.QUESTS, TaskInfo.Kind.JOIN, TaskInfo.Kind.CHECKMARK,
                TaskInfo.Kind.REGION, TaskInfo.Kind.ENTITY_AT, TaskInfo.Kind.BUY, TaskInfo.Kind.SELL};
        helper.assertValueEqual(info.tasks().size(), expected.length, "task count");
        for (int i = 0; i < expected.length; i++)
            helper.assertValueEqual(info.tasks().get(i).kind(), expected[i], "kind of task " + i);
        helper.assertTrue(info.tasks().get(1).pos().isPresent() && info.tasks().get(1).pos().get().getX() == 100, "location position");
        helper.assertValueEqual(info.tasks().get(0).npc(), "test_vw_target", "talk names the npc");
        helper.assertTrue(info.tasks().get(2).title().isPresent(), "custom title kept");
        helper.assertValueEqual(plain(info.taskLabel(2, Markup.Context.NONE)), "Four planks of any wood", "custom title with markup");
        helper.assertTrue(info.tasks().get(2).icon().is(net.minecraft.tags.ItemTags.PLANKS), "a tag task shows the first item of the tag");
        helper.assertTrue(info.tasks().get(3).mode() == TaskInfo.DeliverMode.SHOWN, "consume false: only shown");
        helper.assertTrue(info.tasks().get(4).mode() == TaskInfo.DeliverMode.TAKEN, "a deliver task takes by default");
        helper.assertValueEqual(info.tasks().get(6).target(), 1000L, "counter target");
        helper.assertTrue(info.tasks().get(7).subject().getString().equals("Zombie"), "kill subject");
        helper.assertTrue(info.tasks().get(11).pos().isPresent(), "use_block position");
        helper.assertTrue(info.tasks().get(16).pos().isPresent(), "entity_at middle");
        helper.assertTrue(info.tasks().get(18).icon().isEmpty() && info.tasks().get(18).subject().getString().contains("missing_mod"), "a missing item still has a label");
        // every label is built without throwing, and says something
        for (int i = 0; i < expected.length; i++)
            helper.assertTrue(!plain(info.taskLabel(i, Markup.Context.NONE)).isEmpty(), "label " + i);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void viewCodecsRoundTrip(GameTestHelper helper) {
        registerGivers();
        ServerPlayer p = player(helper, "codec");
        give(helper, p, "tasks");
        QuestStates.setProgress(helper.getLevel().getServer(), p.getUUID(), quest("tasks"), 6, 640);
        MinecraftServer server = helper.getLevel().getServer();
        for (String id : List.of("seeds", "tasks", "other")) {
            QuestView view = QuestViews.page(p, quest(id));
            RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), server.registryAccess());
            QuestView.CODEC.encode(buf, view);
            QuestView back = QuestView.CODEC.decode(buf);
            helper.assertValueEqual(buf.readableBytes(), 0, id + ": everything read");
            helper.assertValueEqual(back.id(), view.id(), id + " id");
            helper.assertValueEqual(back.info().title(), view.info().title(), id + " title");
            helper.assertValueEqual(back.info().description(), view.info().description(), id + " description");
            helper.assertValueEqual(back.info().tasks().size(), view.info().tasks().size(), id + " tasks");
            helper.assertTrue(back.dyn().equals(view.dyn()), id + " dyn");
            for (int i = 0; i < view.info().tasks().size(); i++) {
                helper.assertValueEqual(back.info().tasks().get(i).kind(), view.info().tasks().get(i).kind(), id + " kind " + i);
                helper.assertValueEqual(plain(back.info().tasks().get(i).subject()), plain(view.info().tasks().get(i).subject()), id + " subject " + i);
                helper.assertValueEqual(back.info().tasks().get(i).pos(), view.info().tasks().get(i).pos(), id + " pos " + i);
            }
            helper.assertValueEqual(back.info().rewards().size(), view.info().rewards().size(), id + " rewards");
            helper.assertTrue(ItemStack.matches(back.info().icon(), view.info().icon()), id + " icon");
        }
        QuestView tasks = QuestViews.page(p, quest("tasks"));
        helper.assertTrue(tasks.dyn().progress(6) == 640 && tasks.dyn().status() == QuestStatus.ACTIVE, "progress in the dyn");
        // the list codec is what Frontier Core sends
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), server.registryAccess());
        QuestView.LIST_CODEC.encode(buf, List.of(tasks, QuestViews.page(p, quest("seeds"))));
        helper.assertValueEqual(QuestView.LIST_CODEC.decode(buf).size(), 2, "list codec");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void checkmarkEligibilityFollowsTaskModeAndSurvivesSync(GameTestHelper helper) {
        ServerPlayer p = player(helper, "checkmark-eligibility");
        String sequenceId = "test_checkmark_ui/sequence";
        String allId = "test_checkmark_ui/all";
        String anyId = "test_checkmark_ui/any";
        try {
            helper.assertValueEqual(QuestStates.give(p, sequenceId, true), GiveResult.OK, "give sequence quest");
            helper.assertValueEqual(QuestStates.give(p, allId, true), GiveResult.OK, "give all-task quest");
            helper.assertValueEqual(QuestStates.give(p, anyId, true), GiveResult.OK, "give any-task quest");

            QuestView sequence = QuestViews.page(p, Quests.book().quest(sequenceId));
            helper.assertTrue(sequence.info().sequence(), "sequence metadata is present");
            helper.assertValueEqual(sequence.info().availableCheckmark(sequence.dyn()), -1,
                    "sequence checkmark is hidden until preceding task is done");

            QuestView all = QuestViews.page(p, Quests.book().quest(allId));
            helper.assertTrue(!all.info().sequence(), "all-task metadata is present");
            helper.assertValueEqual(all.info().availableCheckmark(all.dyn()), 1,
                    "all-task quest can check off its task while an earlier task remains");
            QuestView any = QuestViews.page(p, Quests.book().quest(anyId));
            helper.assertTrue(!any.info().sequence(), "any-task metadata is present");
            helper.assertValueEqual(any.info().availableCheckmark(any.dyn()), 1,
                    "any-task quest can check off its task while an earlier task remains");

            RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), p.server.registryAccess());
            QuestView.CODEC.encode(buf, sequence);
            QuestView synced = QuestView.CODEC.decode(buf);
            helper.assertValueEqual(buf.readableBytes(), 0, "sequence codec consumes the whole payload");
            helper.assertTrue(synced.info().sequence(), "sequence flag survives the journal codec");
            helper.assertValueEqual(synced.info().availableCheckmark(synced.dyn()), -1, "sync keeps button hidden");

            QuestRuntime.trigger(p, ResourceLocation.parse("test_checkmark_ui:ready"));
            sequence = QuestViews.page(p, Quests.book().quest(sequenceId));
            helper.assertValueEqual(sequence.info().availableCheckmark(sequence.dyn()), 1,
                    "sequence checkmark appears when it becomes the current step");
        } finally {
            p.server.getPlayerList().remove(p);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void dynEquality(GameTestHelper helper) {
        QuestDyn a = new QuestDyn(QuestStatus.COMPLETED, 1, 12000, false, new long[]{1});
        QuestDyn b = new QuestDyn(QuestStatus.COMPLETED, 1, 11000, false, new long[]{1});
        helper.assertTrue(a.equals(b) && a.hashCode() == b.hashCode(), "a ticking wait is the same value");
        helper.assertTrue(!a.equals(new QuestDyn(QuestStatus.COMPLETED, 1, 0, false, new long[]{1})), "wait over is a change");
        helper.assertTrue(!a.equals(new QuestDyn(QuestStatus.COMPLETED, 1, QuestDyn.NEVER, false, new long[]{1})), "never is a change");
        helper.assertTrue(!a.equals(new QuestDyn(QuestStatus.COMPLETED, 1, 12000, true, new long[]{1})), "pin is a change");
        helper.assertTrue(!a.equals(new QuestDyn(QuestStatus.COMPLETED, 1, 12000, false, new long[]{2})), "progress is a change");
        // what a townsfolk answered when asked: a change, found by its task
        dev.carb.frontierquests.api.view.QuestAnswer said = new dev.carb.frontierquests.api.view.QuestAnswer(1,
                net.minecraft.network.chat.Component.literal("Wren"), net.minecraft.network.chat.Component.translatable("x.y"));
        QuestDyn c = new QuestDyn(QuestStatus.ACTIVE, 0, 0, false, new long[]{1, 0}, List.of(), List.of(), -1, false, List.of(said));
        helper.assertTrue(!c.equals(new QuestDyn(QuestStatus.ACTIVE, 0, 0, false, new long[]{1, 0})), "an answer is a change");
        helper.assertTrue(c.answer(1) == said && c.answer(0) == null, "the answer is found by its task");
        // what a site's crate still asks for: a change, found by its task, and it crosses the wire
        dev.carb.frontierquests.api.view.QuestNeed planks = new dev.carb.frontierquests.api.view.QuestNeed(1,
                net.minecraft.resources.ResourceLocation.withDefaultNamespace("oak_planks"), 12);
        QuestDyn n = new QuestDyn(QuestStatus.ACTIVE, 0, 0, false, new long[]{1, 0}, List.of(), List.of(), -1, false, List.of(), List.of(planks));
        helper.assertTrue(!n.equals(new QuestDyn(QuestStatus.ACTIVE, 0, 0, false, new long[]{1, 0})), "a need is a change");
        helper.assertTrue(!n.equals(new QuestDyn(QuestStatus.ACTIVE, 0, 0, false, new long[]{1, 0}, List.of(), List.of(), -1, false,
                List.of(), List.of(new dev.carb.frontierquests.api.view.QuestNeed(1, planks.item(), 11)))), "a count brought is a change");
        helper.assertTrue(n.needs(1).equals(List.of(planks)) && n.needs(0).isEmpty(), "the needs are found by their task");
        var buf = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), helper.getLevel().registryAccess());
        QuestDyn.CODEC.encode(buf, n);
        helper.assertTrue(QuestDyn.CODEC.decode(buf).equals(n), "the needs cross the wire");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void forGiverListsOfferedAndActive(GameTestHelper helper) {
        registerGivers();
        ServerPlayer p = player(helper, "giver");
        List<QuestView> before = QuestViews.forGiver(p, NPC);
        List<String> ids = before.stream().map(QuestView::id).toList();
        helper.assertTrue(ids.contains(V + "seeds") && ids.contains(V + "tasks") && ids.contains(V + "other"), "offered quests: " + ids);
        helper.assertTrue(!ids.contains(V + "pre") && !ids.contains(V + "hidden"), "locked quests are not listed");
        helper.assertTrue(before.stream().allMatch(v -> v.dyn().status() == QuestStatus.OFFERED), "all offered");
        accept(helper, p, "seeds");
        List<QuestView> after = QuestViews.forGiver(p, NPC);
        QuestView seeds = after.stream().filter(v -> v.id().equals(V + "seeds")).findFirst().orElseThrow();
        helper.assertValueEqual(seeds.dyn().status(), QuestStatus.ACTIVE, "now active");
        helper.assertTrue(seeds.dyn().pinned(), "auto-pinned on accept");
        // seeds under way holds the new offers of its line: tasks goes, the repeatable stays
        List<String> afterIds = after.stream().map(QuestView::id).toList();
        helper.assertTrue(afterIds.contains(V + "other") && !afterIds.contains(V + "tasks"),
                "the line waits for seeds: " + afterIds);
        helper.assertTrue(QuestViews.waitingForGiver(p, NPC).isEmpty(), "held offers do not wait behind either");
        helper.assertTrue(QuestViews.forGiver(p, "nobody").isEmpty(), "unknown giver");
        helper.succeed();
    }

    // --- the journal ---

    @GameTest(template = "empty")
    public static void journalHoldsActiveAndCompleted(GameTestHelper helper) {
        registerGivers();
        ServerPlayer p = player(helper, "journal");
        helper.assertTrue(inJournal(p, "seeds") == null && inJournal(p, "other") == null, "offered quests are not in the journal");
        accept(helper, p, "seeds");
        accept(helper, p, "other");
        QuestView seeds = inJournal(p, "seeds");
        helper.assertTrue(seeds != null && seeds.dyn().status() == QuestStatus.ACTIVE && !seeds.info().teaser(), "active quest");
        helper.assertTrue(JournalView.of(p).pins().contains(V + "seeds") && !JournalView.of(p).pins().contains(V + "other"),
                "only the main quest pins itself");
        helper.assertValueEqual(JournalView.of(p).givers().get(NPC).getString(), "Old Tobin", "giver names travel with the journal");

        QuestStates.complete(p, V + "other");
        QuestView other = inJournal(p, "other");
        helper.assertTrue(other != null && other.dyn().status() == QuestStatus.COMPLETED && other.dyn().completions() == 1, "completed quest stays");
        helper.assertTrue(other.dyn().repeatWait() > 0, "a repeatable carries the wait: " + other.dyn().repeatWait());
        helper.assertTrue(other.dyn().progress(0) == 1, "completed shows full progress");
        helper.assertTrue(!JournalView.of(p).pins().contains(V + "other"), "a completed quest leaves the pins");

        QuestStates.give(p, V + "never_repeat", true);
        QuestStates.complete(p, V + "never_repeat");
        helper.assertValueEqual(inJournal(p, "never_repeat").dyn().repeatWait(), QuestDyn.NEVER, "not repeatable");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void previewsOnlyForKnownGivers(GameTestHelper helper) {
        registerGivers();
        ServerPlayer p = player(helper, "preview");
        helper.assertTrue(inJournal(p, "pre") == null, "no preview before the giver is known");
        helper.assertTrue(inJournal(p, "hidden") == null, "no preview flag, no entry");
        accept(helper, p, "seeds");
        QuestView locked = inJournal(p, "pre");
        helper.assertTrue(locked != null && locked.dyn().status() == QuestStatus.LOCKED && locked.info().teaser(),
                "giver known now, requirements not met: a locked preview");
        helper.assertTrue(locked.info().description().isEmpty() && locked.info().tasks().isEmpty() && locked.info().rewards().isEmpty(),
                "a preview carries no secrets");
        QuestStates.complete(p, V + "seeds");
        QuestView pre = inJournal(p, "pre");
        helper.assertTrue(QuestStates.status(p, V + "pre") == QuestStatus.OFFERED, "its requirements are met, so it is offered");
        // an offer is not in the journal, not even as a preview: it is read and taken from its giver
        helper.assertTrue(pre == null, "an offer is not in the journal");
        helper.assertTrue(inJournal(p, "hidden") == null, "nor the one waiting behind it");
        helper.assertTrue(inJournal(p, "stranger") == null, "a stranger's preview stays hidden");
        accept(helper, p, "pre");
        QuestView full = inJournal(p, "pre");
        helper.assertTrue(!full.info().teaser() && !full.info().description().isEmpty(), "accepted: the whole page");
        helper.succeed();
    }

    // --- the sync ---

    @GameTest(template = "empty")
    public static void giverSkinTravelsInTheSync(GameTestHelper helper) {
        registerGivers();
        ResourceLocation skin = ResourceLocation.fromNamespaceAndPath("test", "textures/entity/tobin.png");
        FrontierQuestsApi.get().registerGiver(new GiverInfo() {
            @Override
            public String id() {
                return NPC;
            }

            @Override
            public Component displayName() {
                return Component.literal("Old Tobin");
            }

            @Override
            public Optional<ResourceLocation> skin() {
                return Optional.of(skin);
            }
        });
        ServerPlayer p = player(helper, "skin");
        helper.assertValueEqual(JournalView.of(p).skins().get(NPC), skin, "the view has the skin");
        helper.assertTrue(!JournalView.of(p).skins().containsKey("test_vw_target"), "a giver without a skin has none");
        JournalSync.onLogin(p);
        List<JournalPackets.Sync> first = flush(p);
        helper.assertValueEqual(first.get(0).skins().orElseThrow().get(NPC), skin, "the first sync carries it");
        helper.assertTrue(flush(p).isEmpty(), "unchanged: not sent again");
        FrontierQuestsApi.get().registerGiver(new GiverInfo() {
            @Override
            public String id() {
                return NPC;
            }

            @Override
            public Component displayName() {
                return Component.literal("Old Tobin");
            }
        });
        List<JournalPackets.Sync> changed = flush(p);
        helper.assertTrue(changed.size() == 1 && changed.get(0).skins().isPresent() && !changed.get(0).skins().get().containsKey(NPC),
                "a giver that lost its skin: the new map is sent");
        // the packet survives the wire
        var buf = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), helper.getLevel().registryAccess());
        JournalPackets.Sync.CODEC.encode(buf, first.get(0));
        helper.assertValueEqual(JournalPackets.Sync.CODEC.decode(buf).skins().orElseThrow().get(NPC), skin, "skin codec round trip");
        helper.succeed();
    }

    /** A burst of offers is one toast per player and giver. */
    @GameTest(template = "empty")
    public static void offeredToastsBatchABurst(GameTestHelper helper) {
        registerGivers();
        OfferedToasts.drain((id, batch) -> {});
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        OfferedToasts.add(a, quest("seeds"));
        OfferedToasts.add(a, quest("never_repeat"));
        OfferedToasts.add(a, quest("seeds")); // the same offer twice counts once
        OfferedToasts.add(a, quest("other"));
        OfferedToasts.add(b, quest("seeds"));
        Map<UUID, List<OfferedToasts.Batch>> got = new LinkedHashMap<>();
        OfferedToasts.drain((id, batch) -> got.computeIfAbsent(id, k -> new ArrayList<>()).add(batch));
        helper.assertValueEqual(got.get(a).size(), 1, "three quests of one giver: one batch");
        helper.assertValueEqual(got.get(a).get(0).quests().size(), 3, "all three in it");
        helper.assertValueEqual(got.get(b).get(0).quests().size(), 1, "the other player has their own");
        JournalPackets.OfferedToast many = OfferedToasts.packet(got.get(a).get(0));
        helper.assertTrue(many.count() == 3 && many.giver().equals(NPC) && many.giverName().getString().equals("Old Tobin")
                && many.title().equals(quest("seeds").title()), "the toast names the giver, counts, and shows the first title");
        var buf = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), helper.getLevel().registryAccess());
        JournalPackets.OfferedToast.CODEC.encode(buf, many);
        helper.assertValueEqual(JournalPackets.OfferedToast.CODEC.decode(buf).count(), 3, "codec round trip");
        boolean[] again = {false};
        OfferedToasts.drain((id, batch) -> again[0] = true);
        helper.assertTrue(!again[0], "drained: nothing left");

        // players that cannot receive packets (fake players) are not queued at all
        ServerPlayer fake = player(helper, "toast");
        OfferedToasts.onOffered(helper.getLevel().getServer(), fake.getUUID(), quest("seeds"));
        OfferedToasts.drain((id, batch) -> again[0] = true);
        helper.assertTrue(!again[0], "a fake player is not told");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void syncSendsOnlyWhatChanged(GameTestHelper helper) {
        registerGivers();
        ServerPlayer p = player(helper, "sync");
        JournalSync.onLogin(p);
        List<JournalPackets.Sync> first = flush(p);
        helper.assertValueEqual(first.size(), 1, "an empty journal is one packet");
        helper.assertTrue(first.get(0).reset(), "the first one resets the client");
        helper.assertTrue(first.get(0).givers().isPresent() && first.get(0).pins().isPresent(), "givers and pins come with it");
        helper.assertTrue(flush(p).isEmpty(), "nothing changed, nothing sent");

        accept(helper, p, "seeds");
        List<JournalPackets.Sync> accepted = flush(p);
        helper.assertValueEqual(accepted.size(), 1, "one packet");
        JournalPackets.Sync sync = accepted.get(0);
        helper.assertTrue(!sync.reset(), "not a reset");
        // the page of the accepted quest, and the locked preview of the quest that waits for it
        helper.assertValueEqual(sync.infos().size(), 2, "the new pages");
        helper.assertValueEqual(sync.dyns().size(), 2, "their states");
        helper.assertTrue(sync.givers().isEmpty(), "givers unchanged: not sent again");
        helper.assertValueEqual(sync.pins().orElseThrow(), List.of(V + "seeds"), "the pin it got");
        helper.assertTrue(flush(p).isEmpty(), "quiet again");

        // progress: only the state of that quest, no page
        MinecraftServer server = helper.getLevel().getServer();
        QuestStates.addProgress(server, p.getUUID(), quest("seeds"), 0, 3);
        List<JournalPackets.Sync> progress = flush(p);
        helper.assertValueEqual(progress.size(), 1, "one packet for progress");
        helper.assertTrue(progress.get(0).infos().isEmpty() && progress.get(0).dyns().size() == 1 && progress.get(0).pins().isEmpty(), "only the dyn");
        helper.assertValueEqual(progress.get(0).dyns().get(0).dyn().progress(0), 3L, "the new value");

        // a completed quest changes status; the pin goes
        QuestStates.complete(p, V + "seeds");
        Pins.unpin(p, quest("seeds"));
        List<JournalPackets.Sync> done = flush(p);
        // the status change is a dyn; the new pages are only those of the offers the quest opened, readable in the journal
        java.util.Set<String> offers = new java.util.HashSet<>();
        for (JournalPackets.DynEntry entry : done.get(0).dyns())
            if (entry.dyn().status() == QuestStatus.OFFERED)
                offers.add(entry.id());
        helper.assertTrue(done.size() == 1 && done.get(0).infos().stream().allMatch(info -> offers.contains(info.id()))
                && done.get(0).dyns().size() >= 1, "status change is a dyn");
        helper.assertTrue(done.get(0).pins().isPresent() && done.get(0).pins().get().isEmpty(), "the pin list shrank");

        // a quest that leaves the journal is removed on the client
        QuestStates.reset(server, p.getUUID(), V + "seeds");
        List<JournalPackets.Sync> gone = flush(p);
        helper.assertTrue(gone.size() == 1 && gone.get(0).removed().contains(V + "seeds"), "removal reported");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void syncTickingWaitIsNotAChange(GameTestHelper helper) {
        registerGivers();
        ServerPlayer p = player(helper, "wait");
        accept(helper, p, "other");
        QuestStates.complete(p, V + "other");
        flush(p);
        helper.assertTrue(flush(p).isEmpty(), "a repeat waiting is quiet between changes");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void syncBatchesBigJournals(GameTestHelper helper) {
        registerGivers();
        ServerPlayer p = player(helper, "bulk");
        for (int i = 0; i < 30; i++)
            helper.assertValueEqual(QuestStates.give(p, String.format("test_views/bulk_%02d", i), true), GiveResult.OK, "give bulk " + i);
        JournalSync.onLogin(p);
        List<JournalPackets.Sync> packets = flush(p);
        helper.assertTrue(packets.size() >= 2, "30 pages do not fit one batch: " + packets.size());
        helper.assertTrue(packets.get(0).reset() && packets.stream().filter(JournalPackets.Sync::reset).count() == 1, "only the first resets");
        // the test's own pages: the journal may also hold quests to join from players of other tests
        var pages = packets.stream().flatMap(s -> s.infos().stream()).map(QuestInfo::id)
                .filter(id -> id.startsWith("test_views/bulk_")).toList();
        helper.assertValueEqual(pages.size(), 30, "every page once");
        helper.assertValueEqual((int) pages.stream().distinct().count(), 30, "no page twice");
        helper.assertValueEqual(count(packets, s -> s.dyns().size()), count(packets, s -> s.infos().size()), "a state each");
        helper.assertTrue(packets.get(packets.size() - 1).pins().isPresent(), "pins ride with the last batch");
        for (JournalPackets.Sync s : packets) {
            RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().getServer().registryAccess());
            JournalPackets.Sync.CODEC.encode(buf, s);
            JournalPackets.Sync back = JournalPackets.Sync.CODEC.decode(buf);
            helper.assertValueEqual(back.infos().size(), s.infos().size(), "sync codec infos");
            helper.assertValueEqual(back.dyns().size(), s.dyns().size(), "sync codec dyns");
            helper.assertValueEqual(buf.readableBytes(), 0, "sync fully read");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void syncCarriesQuestLinkTitles(GameTestHelper helper) {
        registerGivers();
        ServerPlayer p = player(helper, "refs");
        JournalSync.onLogin(p);
        accept(helper, p, "seeds"); // its description links to test_views/other, which the player has no page for
        List<JournalPackets.Sync> packets = flush(p);
        List<QuestRef> refs = packets.stream().flatMap(s -> s.refs().stream()).toList();
        helper.assertTrue(refs.size() == 1 && refs.get(0).id().equals(V + "other") && refs.get(0).title().equals("Optional <b>chore</b>"), "the linked title: " + refs);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "frontier_quests_integration")
    public static void syncRestartsAfterReload(GameTestHelper helper) {
        registerGivers();
        ServerPlayer p = player(helper, "book");
        accept(helper, p, "seeds");
        JournalSync.onLogin(p);
        flush(p);
        helper.assertTrue(flush(p).isEmpty(), "settled");
        // a reload makes a new quest book; the next flush starts over
        dev.carb.frontierquests.quest.QuestBook old = Quests.book();
        MinecraftServer server = helper.getLevel().getServer();
        var reload = server.reloadResources(server.getPackRepository().getSelectedIds());
        helper.succeedWhen(() -> {
            helper.assertTrue(reload.isDone() && Quests.book() != old, "reloaded");
            List<JournalPackets.Sync> after = flush(p);
            helper.assertTrue(!after.isEmpty() && after.get(0).reset(), "a new book is a reset");
            helper.assertTrue(after.get(0).infos().stream().anyMatch(i -> i.id().equals(V + "seeds")), "pages again");
        });
    }

    // --- pins ---

    @GameTest(template = "empty")
    public static void autoPinHoldsFiveAndLetsGo(GameTestHelper helper) {
        registerGivers();
        ServerPlayer p = player(helper, "pins");
        QuestProgress progress = QuestProgress.get(helper.getLevel().getServer());
        for (String id : new String[]{"seeds", "tasks", "other", "never_repeat", "team_q", "personal_q"})
            give(helper, p, id);
        helper.assertValueEqual(progress.pins(p.getUUID()), List.of(V + "seeds"), "only the main quest pins itself");
        for (String id : new String[]{"tasks", "other", "never_repeat", "team_q"})
            helper.assertTrue(Pins.pin(p, V + id), "pin by hand: " + id);
        helper.assertValueEqual(progress.pins(p.getUUID()).size(), 5, "five pinned at most");
        helper.assertTrue(!Pins.pin(p, V + "personal_q"), "the sixth finds no room");
        QuestStates.complete(p, V + "seeds");
        Pins.unpin(p, quest("seeds"));
        helper.assertTrue(!progress.pins(p.getUUID()).contains(V + "seeds"), "completed quests are unpinned");
        helper.assertTrue(Pins.pin(p, V + "personal_q"), "room again: pin by hand");
        helper.assertTrue(!Pins.pin(p, V + "personal_q"), "already pinned");
        helper.assertTrue(!Pins.pin(p, V + "hidden"), "only active quests can be pinned");
        helper.assertTrue(Pins.unpin(p, V + "personal_q") && !Pins.unpin(p, V + "personal_q"), "unpin once");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void pinNeverAndStalePins(GameTestHelper helper) {
        registerGivers();
        ServerPlayer p = player(helper, "never");
        QuestProgress progress = QuestProgress.get(helper.getLevel().getServer());
        give(helper, p, "never_pin");
        helper.assertTrue(progress.pins(p.getUUID()).isEmpty(), "pin: never is not pinned by itself");
        helper.assertTrue(Pins.pin(p, V + "never_pin"), "but can be pinned by hand");
        QuestStates.abandon(p, V + "never_pin"); // active quests of a found/optional kind go back; the pin is stale now
        helper.assertTrue(Pins.valid(p).isEmpty(), "stale pins are dropped");
        helper.assertTrue(progress.pins(p.getUUID()).isEmpty(), "and forgotten");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void onlyThePlayerGetsThePin(GameTestHelper helper) {
        registerGivers();
        ServerPlayer a = player(helper, "ta");
        ServerPlayer b = player(helper, "tb");
        helper.assertValueEqual(QuestStates.accept(a, V + "seeds"), AcceptResult.OK, "accept");
        QuestProgress progress = QuestProgress.get(helper.getLevel().getServer());
        helper.assertTrue(progress.pins(a.getUUID()).contains(V + "seeds"), "the one who accepted");
        helper.assertTrue(!progress.pins(b.getUUID()).contains(V + "seeds"), "not another player");
        QuestStates.complete(a, V + "seeds");
        Pins.unpin(a, quest("seeds"));
        helper.assertTrue(!progress.pins(a.getUUID()).contains(V + "seeds"), "completed: off the tracker");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void journalActions(GameTestHelper helper) {
        registerGivers();
        ServerPlayer p = player(helper, "actions");
        QuestProgress progress = QuestProgress.get(helper.getLevel().getServer());
        give(helper, p, "other");
        QuestNet.onAction(p, new JournalPackets.Action(JournalPackets.ActionKind.UNPIN, V + "other"));
        helper.assertTrue(!progress.pins(p.getUUID()).contains(V + "other"), "unpin from the journal");
        QuestNet.onAction(p, new JournalPackets.Action(JournalPackets.ActionKind.PIN, V + "other"));
        helper.assertTrue(progress.pins(p.getUUID()).contains(V + "other"), "pin from the journal");
        QuestNet.onAction(p, new JournalPackets.Action(JournalPackets.ActionKind.PIN, "no/such_quest"));
        QuestNet.onAction(p, new JournalPackets.Action(JournalPackets.ActionKind.ABANDON, "no/such_quest"));
        give(helper, p, "seeds");
        QuestNet.onAction(p, new JournalPackets.Action(JournalPackets.ActionKind.ABANDON, V + "seeds"));
        helper.assertValueEqual(QuestStates.status(p, V + "seeds"), QuestStatus.ACTIVE, "a main quest cannot be abandoned");
        QuestNet.onAction(p, new JournalPackets.Action(JournalPackets.ActionKind.ABANDON, V + "other"));
        helper.assertValueEqual(QuestStates.status(p, V + "other"), QuestStatus.OFFERED, "an optional one can");
        helper.assertTrue(!progress.pins(p.getUUID()).contains(V + "other"), "and leaves the pins");
        // the action packet survives the wire
        net.minecraft.network.FriendlyByteBuf buf = new net.minecraft.network.FriendlyByteBuf(Unpooled.buffer());
        JournalPackets.Action.CODEC.encode(buf, new JournalPackets.Action(JournalPackets.ActionKind.ABANDON, V + "x"));
        JournalPackets.Action back = JournalPackets.Action.CODEC.decode(buf);
        helper.assertTrue(back.kind() == JournalPackets.ActionKind.ABANDON && back.quest().equals(V + "x"), "action codec");
        helper.succeed();
    }

    // --- the item ---

    @GameTest(template = "empty")
    public static void journalItemAndRecipe(GameTestHelper helper) {
        ResourceLocation id = ResourceLocation.fromNamespaceAndPath(FrontierQuests.MODID, "quest_journal");
        helper.assertTrue(BuiltInRegistries.ITEM.containsKey(id), "the item exists");
        helper.assertTrue(QuestItems.QUEST_JOURNAL.get().getDefaultInstance().getMaxStackSize() == 1, "one at a time");
        var recipe = helper.getLevel().getServer().getRecipeManager().byKey(id);
        helper.assertTrue(recipe.isPresent(), "the recipe is loaded");
        var ingredients = recipe.get().value().getIngredients();
        helper.assertValueEqual(ingredients.size(), 4, "four ingredients");
        helper.assertTrue(ingredients.stream().filter(i -> i.test(new ItemStack(Items.PAPER))).count() == 3
                && ingredients.stream().anyMatch(i -> i.test(new ItemStack(Items.CHARCOAL))), "three paper and charcoal");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void firstLoginGivesTheJournal(GameTestHelper helper) {
        ServerPlayer p = player(helper, "first");
        QuestRuntime.onLogin(p);
        helper.assertValueEqual(p.getInventory().countItem(QuestItems.QUEST_JOURNAL.get()), 1, "the journal on the first login");
        QuestRuntime.onLogin(p);
        helper.assertValueEqual(p.getInventory().countItem(QuestItems.QUEST_JOURNAL.get()), 1, "not again");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void journalGiftFollowsTheConfig(GameTestHelper helper) {
        ServerPlayer p = player(helper, "nogift");
        var config = dev.carb.frontierquests.config.QuestsConfig.GIVE_JOURNAL_ON_FIRST_JOIN;
        boolean before = config.get();
        try {
            config.set(false);
            QuestRuntime.onLogin(p);
            helper.assertValueEqual(p.getInventory().countItem(QuestItems.QUEST_JOURNAL.get()), 0, "no journal when the config says no");
        } finally {
            config.set(before);
        }
        helper.succeed();
    }

    /** The real login path: the item comes with the first real login and the sync starts from nothing. */
    @GameTest(template = "empty", batch = "frontier_quests_integration")
    public static void realLoginGivesJournalAndStartsSync(GameTestHelper helper) {
        ServerPlayer p = helper.makeMockServerPlayerInLevel();
        helper.assertValueEqual(p.getInventory().countItem(QuestItems.QUEST_JOURNAL.get()), 0, "no journal at once: the first login waits");
        dev.carb.frontierquests.runtime.QuestRuntime.welcomeNow(p);
        helper.assertValueEqual(p.getInventory().countItem(QuestItems.QUEST_JOURNAL.get()), 1, "journal after a real login");
        List<JournalPackets.Sync> packets = flush(p);
        helper.assertTrue(!packets.isEmpty() && packets.get(0).reset(), "the journal of a new login starts with a reset");
        helper.assertTrue(JournalView.of(p).quests().stream().anyMatch(v -> v.id().equals("test_runtime/eotl")), "End of the Line is in it, already accepted");
        p.server.getPlayerList().remove(p);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void pagesAreBuiltOncePerBook(GameTestHelper helper) {
        registerGivers();
        ServerPlayer p = player(helper, "cache");
        QuestInfo one = QuestViews.page(p, quest("seeds")).info();
        QuestInfo two = QuestViews.page(p, quest("seeds")).info();
        helper.assertTrue(one == two, "built once per book");
        helper.succeed();
    }

    /** The item matcher of an item task travels with its tag and components, and the server builds it for item and deliver tasks only. */
    @GameTest(template = "empty")
    public static void taskItemMatchRoundTrip(GameTestHelper helper) {
        registerGivers();
        ServerPlayer p = player(helper, "match");
        List<TaskInfo> tasks = QuestViews.page(p, quest("tasks")).info().tasks();
        helper.assertTrue(tasks.get(2).match().isPresent() && tasks.get(2).kind() == TaskInfo.Kind.ITEM, "item task has its matcher");
        helper.assertTrue(tasks.get(4).match().isPresent() && tasks.get(4).kind() == TaskInfo.Kind.DELIVER, "deliver task has its matcher");
        helper.assertTrue(tasks.get(0).match().isEmpty() && tasks.get(0).kind() == TaskInfo.Kind.TALK, "talk task has none");
        helper.assertTrue(tasks.get(2).match().get().matches(new ItemStack(Items.OAK_PLANKS)), "tag matcher matches a plank");
        helper.assertTrue(!tasks.get(2).match().get().matches(new ItemStack(Items.COBBLESTONE)), "tag matcher refuses a stone");

        MinecraftServer server = helper.getLevel().getServer();
        ItemMatcher named = new ItemMatcher(RegistryMatcher.of(Registries.ITEM, ResourceLocation.withDefaultNamespace("paper")),
                DataComponentPatch.builder().set(DataComponents.CUSTOM_NAME, Component.literal("Receipt")).build());
        TaskInfo[] samples = {
                new TaskInfo(TaskInfo.Kind.ITEM, 8, Optional.empty(), ItemStack.EMPTY, Component.literal("Planks"), "",
                        Optional.empty(), TaskInfo.DeliverMode.NONE, Optional.of(new ItemMatcher(RegistryMatcher.ofTag(Registries.ITEM,
                        ResourceLocation.withDefaultNamespace("planks")), DataComponentPatch.EMPTY))),
                new TaskInfo(TaskInfo.Kind.DELIVER, 1, Optional.empty(), ItemStack.EMPTY, Component.literal("Receipt"), "test_vw_npc",
                        Optional.empty(), TaskInfo.DeliverMode.TAKEN, Optional.of(named)),
                new TaskInfo(TaskInfo.Kind.TALK, 1, Optional.empty(), ItemStack.EMPTY, Component.empty(), "test_vw_npc",
                        Optional.empty(), TaskInfo.DeliverMode.NONE, Optional.empty())};
        for (int i = 0; i < samples.length; i++) {
            RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), server.registryAccess());
            TaskInfo.CODEC.encode(buf, samples[i]);
            TaskInfo back = TaskInfo.CODEC.decode(buf);
            helper.assertValueEqual(buf.readableBytes(), 0, "sample " + i + ": everything read");
            helper.assertValueEqual(back.match().isPresent(), samples[i].match().isPresent(), "sample " + i + " has a matcher");
            if (samples[i].match().isPresent()) {
                ItemMatcher want = samples[i].match().get();
                ItemMatcher got = back.match().get();
                helper.assertValueEqual(got.item().toString(), want.item().toString(), "sample " + i + " id or tag");
                helper.assertTrue(got.item().isTag() == want.item().isTag(), "sample " + i + " tag flag");
                helper.assertTrue(got.components().equals(want.components()), "sample " + i + " components");
            }
        }
        // the named receipt matches only the stack with the same name, as on the server
        ItemStack receipt = new ItemStack(Items.PAPER);
        receipt.set(DataComponents.CUSTOM_NAME, Component.literal("Receipt"));
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), server.registryAccess());
        TaskInfo.CODEC.encode(buf, samples[1]);
        ItemMatcher decoded = TaskInfo.CODEC.decode(buf).match().orElseThrow();
        helper.assertTrue(decoded.matches(receipt), "named receipt matches");
        helper.assertTrue(!decoded.matches(new ItemStack(Items.PAPER)), "plain paper does not");
        helper.succeed();
    }
    /** Live diary notes stay private and use the existing journal diff; unchanged notes send nothing. */
    @GameTest(template = "empty")
    public static void liveNotesArePrivateAndDiffed(GameTestHelper helper) {
        registerGivers();
        ServerPlayer a = player(helper, "notes-a"), b = player(helper, "notes-b");
        Quest q = quest("seeds");
        QuestInfo base = QuestViews.page(a, q).info();
        Map<UUID, QuestInfo> notes = new java.util.HashMap<>();
        QuestViews.registerNotes(q.id(), (p, original) -> notes.getOrDefault(p.getUUID(), original));
        try {
            accept(helper, a, "seeds");
            flush(a);
            QuestInfo live = new QuestInfo(base.id(), base.keyBase(), base.giver(), base.main(), base.found(), base.repeatable(),
                    base.teaser(), base.title(), base.subtitle(), base.description() + "\nA fish at dawn.", base.icon(),
                    base.tasks(), base.rewards(), base.sequence(), base.hud(), base.together());
            notes.put(a.getUUID(), live);
            helper.assertTrue(QuestViews.page(a, q).info() == live, "NPC page reads private notes");
            helper.assertTrue(QuestViews.page(b, q).info() == base, "another player keeps the base page");
            helper.assertTrue(inJournal(a, "seeds").info() == live, "journal uses the same notes");
            List<JournalPackets.Sync> changed = flush(a);
            helper.assertValueEqual(count(changed, packet -> packet.infos().size()), 1, "only the diary page changes");
            helper.assertTrue(flush(a).isEmpty(), "same cached notes send nothing");
        } finally {
            notes.clear(); // all other fixture users get the unchanged cached base
            JournalSync.onLogout(a);
        }
        helper.succeed();
    }

    /**
     * A sequence shows only the tasks reached; show_all_tasks shows them all; the flag survives the trip to the
     * client and the JSON field is read.
     */
    @GameTest(template = "empty")
    public static void sequenceKeepsNextTasksForTheirTurn(GameTestHelper helper) {
        List<TaskInfo> three = new ArrayList<>();
        for (int i = 0; i < 3; i++)
            three.add(new TaskInfo(TaskInfo.Kind.TALK, 1, Optional.of("Task " + i), ItemStack.EMPTY, Component.empty(), "test_vw_npc",
                    Optional.empty(), TaskInfo.DeliverMode.NONE, Optional.empty()));
        QuestInfo seq = new QuestInfo("test:seq", "test.seq", Optional.empty(), false, false, false, false, "Seq", "", "",
                ItemStack.EMPTY, three, List.of(), true, "", false);
        helper.assertValueEqual(seq.shownTasks(new QuestDyn(QuestStatus.OFFERED, 0, 0, false, new long[0])), 1, "offered: the first task");
        helper.assertValueEqual(seq.shownTasks(new QuestDyn(QuestStatus.ACTIVE, 0, 0, false, new long[]{0, 0, 0})), 1, "just taken");
        helper.assertValueEqual(seq.shownTasks(new QuestDyn(QuestStatus.ACTIVE, 0, 0, false, new long[]{1, 0, 0})), 2, "first done");
        helper.assertValueEqual(seq.shownTasks(new QuestDyn(QuestStatus.ACTIVE, 0, 0, false, new long[]{1, 1, 0})), 3, "last one open");
        helper.assertValueEqual(seq.shownTasks(new QuestDyn(QuestStatus.ACTIVE, 0, 0, false, new long[]{0, 1, 0})), 2,
                "a task reached stays readable when the one before goes down");
        helper.assertValueEqual(seq.shownTasks(new QuestDyn(QuestStatus.COMPLETED, 1, 0, false, new long[]{1, 1, 1})), 3, "completed: all");
        QuestInfo all = seq.withAllTasks(true);
        helper.assertValueEqual(all.shownTasks(new QuestDyn(QuestStatus.OFFERED, 0, 0, false, new long[0])), 3, "show_all_tasks: all");
        QuestInfo list = new QuestInfo("test:list", "test.list", Optional.empty(), false, false, false, false, "List", "", "",
                ItemStack.EMPTY, three, List.of(), false, "", false);
        helper.assertValueEqual(list.shownTasks(new QuestDyn(QuestStatus.ACTIVE, 0, 0, false, new long[]{0, 0, 0})), 3, "not a sequence: all");

        MinecraftServer server = helper.getLevel().getServer();
        for (QuestInfo page : List.of(seq, all.withCollection(true))) {
            RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), server.registryAccess());
            QuestInfo.CODEC.encode(buf, page);
            QuestInfo back = QuestInfo.CODEC.decode(buf);
            helper.assertValueEqual(back.allTasks(), page.allTasks(), "show_all_tasks sent to the client");
            helper.assertValueEqual(back.collection(), page.collection(), "the other flags with it");
            helper.assertTrue(back.sequence(), "still a sequence");
        }
        var json = com.google.gson.JsonParser.parseString("""
                {"id": "test/show_all", "title": "T", "task_mode": "sequence", "show_all_tasks": true,
                 "tasks": [{"type": "checkmark"}, {"type": "checkmark"}]}""");
        Quest parsed = Quest.CODEC.parse(net.minecraft.resources.RegistryOps.create(com.mojang.serialization.JsonOps.INSTANCE,
                server.registryAccess()), json).getOrThrow();
        helper.assertTrue(parsed.showAllTasks(), "show_all_tasks read from the JSON");
        helper.succeed();
    }


    /**
     * A finale (any order, the last task after the others) keeps its last task for its turn, as a sequence does;
     * the flag survives the trip to the client.
     */
    @GameTest(template = "empty")
    public static void finaleKeepsLastTaskForItsTurn(GameTestHelper helper) {
        List<TaskInfo> three = new ArrayList<>();
        for (int i = 0; i < 3; i++)
            three.add(new TaskInfo(TaskInfo.Kind.TALK, 1, Optional.of("Task " + i), ItemStack.EMPTY, Component.empty(), "test_vw_npc",
                    Optional.empty(), TaskInfo.DeliverMode.NONE, Optional.empty()));
        QuestInfo fin = new QuestInfo("test:fin", "test.fin", Optional.empty(), false, false, false, false, "Fin", "", "",
                ItemStack.EMPTY, three, List.of(), false, "", false).withFinale(true);
        helper.assertValueEqual(fin.shownTasks(new QuestDyn(QuestStatus.OFFERED, 0, 0, false, new long[0])), 2, "offered: all but the last");
        helper.assertValueEqual(fin.shownTasks(new QuestDyn(QuestStatus.ACTIVE, 0, 0, false, new long[]{0, 1, 0})), 2, "any order: the second done first");
        helper.assertValueEqual(fin.shownTasks(new QuestDyn(QuestStatus.ACTIVE, 0, 0, false, new long[]{1, 1, 0})), 3, "the others done: the last one's turn");
        helper.assertValueEqual(fin.shownTasks(new QuestDyn(QuestStatus.ACTIVE, 0, 0, false, new long[]{0, 1, 1})), 3,
                "a last task begun stays readable");
        helper.assertValueEqual(fin.shownTasks(new QuestDyn(QuestStatus.COMPLETED, 1, 0, false, new long[]{1, 1, 1})), 3, "completed: all");
        RegistryFriendlyByteBuf buf = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().getServer().registryAccess());
        QuestInfo.CODEC.encode(buf, fin.withAllTasks(true).withCollection(true));
        QuestInfo back = QuestInfo.CODEC.decode(buf);
        helper.assertTrue(back.finale() && back.allTasks() && back.collection() && !back.sequence(), "finale sent to the client with the other flags");
        helper.succeed();
    }

}
