package dev.carb.frontierquests.progress;

import java.util.Map;
import net.minecraft.core.HolderLookup;

final class ProgressMigrations {
    private static final Map<String, String> MOVED = Map.of(
            "farmer/bee_box", "beekeeper/novice",
            "farmer/bee_lining", "beekeeper/the_bee_line");

    private static final String THE_QUESTION = "smith/the_question";
    private static final java.util.List<String> OTTO_FAVOURS =
            java.util.List.of("smith/hattie_errand", "smith/keep_kate_busy", "smith/steady_hands");

    private static final String CHEESE_FOR_KATE = "rancher/cheese_for_kate", CHEESE_LESSON = "cooking/cheese_recipe";

    private static final String MAIL_CALL = "landing/mail_call", SPECIAL_DELIVERY = "mail/special_delivery";
    private static final java.util.List<String> MAIL_LETTERS = java.util.List.of("mail/kate", "mail/jeb", "mail/rosa",
            "mail/otto", "mail/gus", "mail/pike", "mail/hattie", "mail/cornelius", "mail/silas", "mail/cole", "mail/hank",
            "mail/nabil");

    record Merge(String kept, int keptTasks, int keptStays, java.util.List<Part> parts) {
        Merge(String kept, int keptTasks, java.util.List<Part> parts) {
            this(kept, keptTasks, keptTasks, parts);
        }

        int total() {
            int total = keptStays;
            for (Part part : parts)
                total += part.tasks();
            return total;
        }
    }

    record Part(String id, int tasks, boolean stays) {
        Part(String id, int tasks) {
            this(id, tasks, false);
        }
    }

    static final java.util.List<Merge> MERGED = java.util.List.of(
            new Merge("isaac/the_carrier", 1, java.util.List.of(new Part("isaac/a_letter_that_stays_shut", 3))),
            new Merge("ezra/a_game_by_post", 3, java.util.List.of(new Part("ezra/the_second_move", 3))),
            new Merge("saloon/a_line_to_st_louis", 2, java.util.List.of(new Part("saloon/a_letter_from_st_louis", 4))),
            new Merge("stores/copies_for_nobody", 2, java.util.List.of(new Part("stores/nobody_to_give_it_to", 3))),
            new Merge("engineering/wheels_under_it", 1, java.util.List.of(new Part("engineering/a_train_of_your_own", 1))),
            new Merge("engineering/loading_the_car", 2, java.util.List.of(new Part("engineering/water_on_the_rails", 2))),
            new Merge("farmer/wrong_dirt", 2, java.util.List.of(new Part("farmer/right_dirt", 1))),
            new Merge("livery/home_station", 2, java.util.List.of(new Part("livery/blood_lines", 1))),
            new Merge("town/hanks_tab", 1, java.util.List.of(new Part("town/hanks_reward", 1))),
            new Merge("carpenter/tin_roofs_terne", 1, java.util.List.of(new Part("carpenter/tin_roofs", 2),
                    new Part("carpenter/tin_roof_bank", 2), new Part("carpenter/tin_roof_assay", 2))),
            new Merge("cooking/natillas_recipe", 2, java.util.List.of(new Part("cooking/natillas", 1))),
            new Merge("cooking/potato_pancakes_recipe", 2, java.util.List.of(new Part("cooking/potato_pancakes", 1))),
            new Merge("cooking/biscuits_and_gravy_recipe", 2, java.util.List.of(new Part("cooking/biscuits_and_gravy", 1))),
            new Merge("cooking/shortbread_recipe", 2, java.util.List.of(new Part("cooking/shortbread", 1))),
            new Merge("cooking/labneh_recipe", 2, java.util.List.of(new Part("cooking/labneh", 1))),
            new Merge("cooking/cajeta_recipe", 2, java.util.List.of(new Part("cooking/cajeta", 1))),
            new Merge("cooking/beef_hash_recipe", 2, java.util.List.of(new Part("cooking/beef_hash", 1))),
            new Merge("cooking/jerky_recipe", 2, java.util.List.of(new Part("cooking/jerky", 1))),
            new Merge("cooking/ham_and_eggs_lesson", 2, java.util.List.of(new Part("cooking/ham_and_eggs", 1))),
            new Merge("cooking/carne_adovada_recipe", 2, java.util.List.of(new Part("cooking/carne_adovada", 1))),
            new Merge("cooking/pork_and_beans_recipe", 2, java.util.List.of(new Part("cooking/pork_and_beans", 1))),
            new Merge("cooking/cornbread_recipe", 2, java.util.List.of(new Part("cooking/cornbread", 1))),
            new Merge("cooking/tortillas_recipe", 2, java.util.List.of(new Part("cooking/tortillas", 1))),
            new Merge("cooking/tamales_recipe", 2, java.util.List.of(new Part("cooking/tamales", 1))),
            new Merge("cooking/posole_recipe", 2, java.util.List.of(new Part("cooking/posole", 1))),
            new Merge("cooking/caldo_de_pescado_recipe", 2, 1, java.util.List.of(new Part("cooking/caldo_de_pescado", 2))),
            new Merge("cooking/steamed_rice_and_fish_recipe", 2, 1, java.util.List.of(new Part("cooking/steamed_rice_and_fish", 2))),
            new Merge("carpenter/colcannon_recipe", 2, 1, java.util.List.of(new Part("cooking/colcannon", 2))),
            new Merge("cooking/potato_pasty_recipe", 2, 1, java.util.List.of(new Part("cooking/potato_pasty", 2))),
            new Merge("cooking/bizcochitos_recipe", 2, 1, java.util.List.of(new Part("cooking/bizcochitos", 2))),
            new Merge("cooking/apple_pie_recipe", 2, 1, java.util.List.of(new Part("cooking/apple_pie", 2))),
            new Merge("cooking/bone_broth_recipe", 2, 1, java.util.List.of(new Part("cooking/bone_broth", 2))),
            new Merge("cooking/stuffed_cabbage_recipe", 2, 1, java.util.List.of(new Part("cooking/stuffed_cabbage", 2))),
            new Merge("cooking/chuckwagon_stew_recipe", 2, 1, java.util.List.of(new Part("cooking/chuckwagon_stew", 2))),
            new Merge("cooking/golabki_recipe", 2, 1, java.util.List.of(new Part("cooking/golabki", 2))),
            new Merge("cooking/barszcz_recipe", 2, 1, java.util.List.of(new Part("cooking/barszcz", 2))),
            new Merge("cooking/pierogi_recipe", 2, 1, java.util.List.of(new Part("cooking/pierogi", 2))),
            new Merge("cooking/chili_con_carne_recipe", 2, 1, java.util.List.of(new Part("cooking/chili_con_carne", 2))),
            new Merge("cooking/biscuits_and_sorghum_recipe", 2, 1, java.util.List.of(new Part("cooking/biscuits_and_sorghum", 2))),
            new Merge("cooking/pemmican_recipe", 2, 1, java.util.List.of(new Part("cooking/pemmican", 2))),
            new Merge("cooking/ristra_lesson", 1, java.util.List.of(new Part("cooking/ristra", 2))),
            new Merge("cooking/barbacoa_lesson", 1, java.util.List.of(new Part("cooking/barbacoa", 2))),
            new Merge("smith/caviar_recipe", 1, java.util.List.of(new Part("cooking/caviar", 2))));

    static final java.util.List<Merge> MERGED_2 = java.util.List.of(
            new Merge("cooking/root_hash_lesson", 1, 0, java.util.List.of(new Part("cooking/root_hash", 2))),
            new Merge("cooking/vegetable_soup_lesson", 1, 0, java.util.List.of(new Part("cooking/vegetable_soup", 2))),
            new Merge("cooking/pumpkin_soup_lesson", 1, 0, java.util.List.of(new Part("cooking/pumpkin_soup", 2))),
            new Merge("cooking/fruit_salad_lesson", 1, 0, java.util.List.of(new Part("cooking/fruit_salad", 2))),
            new Merge("cooking/pumpkin_pie_lesson", 1, 0, java.util.List.of(new Part("cooking/pumpkin_pie", 2))),
            new Merge("cooking/johnnycakes_recipe", 1, 1, java.util.List.of(new Part("cooking/johnnycakes", 1))));

    static final java.util.List<Merge> MERGED_3 = java.util.List.of(
            new Merge("caravan/tollhouse", 2, java.util.List.of(new Part("caravan/bridge_house", 2))),
            new Merge("caravan/dry_well", 3, java.util.List.of(new Part("caravan/wheelwright", 3),
                    new Part("caravan/salt_tank", 2), new Part("caravan/teamsters_cross", 3))),
            new Merge("freight/church_foundation", 2, java.util.List.of(new Part("freight/church_foundation_build", 2, true),
                    new Part("freight/church_walls", 1, true), new Part("freight/church_walls_build", 1))),
            new Merge("freight/church_roof", 2, java.util.List.of(new Part("freight/church_roof_build", 1),
                    new Part("freight/church_belfry", 4, true), new Part("freight/church_belfry_build", 1))),
            new Merge("freight/church_fittings", 2, java.util.List.of(new Part("freight/church_fittings_build", 1),
                    new Part("freight/church_opening", 2))));

    private static final Map<String, Map<String, Integer>> PAID = Map.ofEntries(
            Map.entry("isaac/the_carrier", Map.of("frontier:silver_coin", 1)),
            Map.entry("isaac/a_letter_that_stays_shut", Map.of("frontier:silver_coin", 1)),
            Map.entry("ezra/a_game_by_post", Map.of("frontier:silver_coin", 1)),
            Map.entry("ezra/the_second_move", Map.of("frontier:silver_coin", 1)),
            Map.entry("saloon/a_line_to_st_louis", Map.of("frontier:silver_coin", 1)),
            Map.entry("saloon/a_letter_from_st_louis", Map.of("frontier:silver_coin", 2)),
            Map.entry("stores/copies_for_nobody", Map.of("frontier:silver_coin", 1)),
            Map.entry("stores/nobody_to_give_it_to", Map.of("frontier:silver_coin", 1)),
            Map.entry("farmer/wrong_dirt", Map.of("frontier:copper_coin", 2)),
            Map.entry("farmer/right_dirt", Map.of("minecraft:written_book", 1)),
            Map.entry("livery/home_station", Map.of("frontier:silver_coin", 1, "trigger:frontier:befriend/livery", 1)),
            Map.entry("town/hanks_reward", Map.of("frontier:copper_coin", 5)),
            Map.entry("carpenter/tin_roofs", Map.of("frontier:silver_coin", 1)),
            Map.entry("carpenter/tin_roof_bank", Map.of("frontier:silver_coin", 1)),
            Map.entry("carpenter/tin_roof_assay", Map.of("frontier:silver_coin", 1)),
            Map.entry("cooking/tortillas", Map.of("frontier:copper_coin", 2)),
            Map.entry("cooking/barbacoa", Map.of("frontier:silver_coin", 2)),
            Map.entry("freight/church_foundation", Map.of("frontier:gold_coin", 1)),
            Map.entry("freight/church_walls", Map.of("frontier:gold_coin", 2)),
            Map.entry("freight/church_roof", Map.of("frontier:gold_coin", 1)),
            Map.entry("freight/church_belfry", Map.of("frontier:gold_coin", 1)),
            Map.entry("freight/church_fittings", Map.of("frontier:gold_coin", 2)),
            Map.entry("freight/church_opening", Map.of("frontier:gold_coin", 1)),
            Map.entry("caravan/tollhouse", Map.of("frontier:copper_coin", 4)),
            Map.entry("caravan/bridge_house", Map.of("frontier:silver_coin", 1)),
            Map.entry("caravan/dry_well", Map.of("frontier:copper_coin", 4, "minecraft:hay_block", 2)),
            Map.entry("caravan/wheelwright", Map.of("frontier:silver_coin", 1, "frontier:horseshoes", 1)),
            Map.entry("caravan/salt_tank", Map.of("frontier:copper_coin", 4, "frontier:sourdough_bread", 2)),
            Map.entry("caravan/teamsters_cross", Map.of("frontier:copper_coin", 4)));

    static final int SCHEMA = 8;

    private static final String MARTHAS_WHEEL = "weaver/marthas_wheel", NABILS_DRAWING = "weaver/bils_drawing";

    private static final Map<String, String> GRADE_MOVED = Map.of(
            "courier/post_rider", "courier/the_long_round",
            "courier/star_route", "courier/the_morning_bag");

    private static final Map<String, Map.Entry<String, String>> GRADE_EARNED_AHEAD = Map.of(
            "salvager/back_to_its_owner", Map.entry("salvager/what_the_coach_left", "frontier:salvage_jacket"),
            "salvager/what_the_coach_left", Map.entry("salvager/the_lost_payroll", "frontier:canvas_work_pants"),
            "salvager/the_lost_payroll", Map.entry("salvager/the_last_line", "frontier:wreckers_boots"));

    static final Map<String, Integer> ADDED_FIRST = Map.of("mines/say_their_names", 2);

    static final java.util.List<String> NOT_STARTED = java.util.List.of("engineering/railway_machines");

    private static final Map<String, Integer> DROPPED_FIRST = Map.ofEntries(
            Map.entry("cooking/caldo_de_pescado_recipe", 3),
            Map.entry("cooking/steamed_rice_and_fish_recipe", 3),
            Map.entry("cooking/potato_pasty_recipe", 3),
            Map.entry("cooking/bizcochitos_recipe", 3),
            Map.entry("cooking/apple_pie_recipe", 3),
            Map.entry("cooking/bone_broth_recipe", 3),
            Map.entry("cooking/root_hash_lesson", 2),
            Map.entry("cooking/pickled_beets_lesson", 2),
            Map.entry("cooking/sourdough_bread_lesson", 2),
            Map.entry("cooking/vegetable_soup_lesson", 2),
            Map.entry("cooking/pumpkin_soup_lesson", 2),
            Map.entry("cooking/fruit_salad_lesson", 2),
            Map.entry("cooking/pumpkin_pie_lesson", 2),
            Map.entry("cooking/stuffed_cabbage_recipe", 3),
            Map.entry("cooking/fried_egg_lesson", 2),
            Map.entry("cooking/cake_lesson", 2),
            Map.entry("cooking/natillas_recipe", 3),
            Map.entry("cooking/potato_pancakes_recipe", 3),
            Map.entry("cooking/biscuits_and_gravy_recipe", 3),
            Map.entry("cooking/biscuits_and_sorghum_recipe", 3),
            Map.entry("cooking/shortbread_recipe", 3),
            Map.entry("cooking/labneh_recipe", 3),
            Map.entry("cooking/cajeta_recipe", 3),
            Map.entry("cooking/cuts_and_cures_lesson", 2),
            Map.entry("cooking/beef_hash_recipe", 3),
            Map.entry("cooking/chuckwagon_stew_recipe", 3),
            Map.entry("cooking/jerky_recipe", 3),
            Map.entry("cooking/pemmican_recipe", 3),
            Map.entry("cooking/hunters_stew_recipe", 2),
            Map.entry("cooking/golabki_recipe", 3),
            Map.entry("cooking/barszcz_recipe", 3),
            Map.entry("cooking/pierogi_recipe", 3),
            Map.entry("cooking/ham_and_eggs_lesson", 3),
            Map.entry("cooking/chili_con_carne_recipe", 3),
            Map.entry("cooking/carne_adovada_recipe", 3),
            Map.entry("cooking/pork_and_beans_recipe", 3),
            Map.entry("cooking/cornbread_recipe", 3),
            Map.entry("cooking/johnnycakes_recipe", 2),
            Map.entry("cooking/tortillas_recipe", 3),
            Map.entry("cooking/tamales_recipe", 3),
            Map.entry("cooking/posole_recipe", 3),
            Map.entry("cooking/ristra_lesson", 3),
            Map.entry("cooking/barbacoa_lesson", 3));

    private ProgressMigrations() {}

    static boolean migrateOwner(OwnerData owner, HolderLookup.Provider registries) {
        boolean changed = false;
        QuestState sugar = owner.quests.get("farmer/beet_sugar");
        if (sugar != null && sugar.migrateBeetSugarProduction())
            changed = true;
        for (var move : MOVED.entrySet()) {
            QuestState previous = owner.quests.get(move.getKey());
            if (previous != null && !owner.quests.containsKey(move.getValue())) {
                owner.quests.put(move.getValue(), QuestState.load(previous.save(registries), registries));
                changed = true;
            }
        }
        QuestState question = owner.quests.get(THE_QUESTION);
        if (question != null) {
            for (String id : OTTO_FAVOURS) {
                QuestState favour = owner.quests.get(id);
                if (favour == null) {
                    owner.quests.put(id, QuestState.migratedCompleted(-1, -1));
                    changed = true;
                } else if (favour.migrateToCompleted(-1, -1)) {
                    changed = true;
                }
            }
        }
        QuestState order = owner.quests.get(CHEESE_FOR_KATE);
        if (order != null && (order.isActive() || order.isCompleted()) && !owner.quests.containsKey(CHEESE_LESSON)) {
            owner.quests.put(CHEESE_LESSON, QuestState.migratedCompleted(-1, -1));
            changed = true;
        }
        if (migrateMailRound(owner))
            changed = true;
        if (owner.schema < 1) {
            for (Merge merge : MERGED)
                if (migrateMerged(owner, merge))
                    changed = true;
            if (dropFirstTasks(owner))
                changed = true;
        }
        if (owner.schema < 2)
            for (Merge merge : MERGED_2)
                if (migrateMerged(owner, merge))
                    changed = true;
        if (owner.schema < 3) {
            if (dropNotStarted(owner))
                changed = true;
            owner.quests.forEach((id, state) -> {
                if (state.completions() > 0)
                    owner.doneBeforeStory.add(id);
            });
            if (!owner.doneBeforeStory.isEmpty())
                changed = true;
            owner.storyCatchUp = true;
        }
        if (owner.schema < 4)
            for (Merge merge : MERGED_3)
                if (migrateMerged(owner, merge, true))
                    changed = true;
        if (owner.schema < 5 && addFirstTasks(owner))
            changed = true;
        if (owner.schema < 6 && wheelAlreadyLearned(owner))
            changed = true;
        if (owner.schema < 7 && keepMovedGrades(owner))
            changed = true;
        if (owner.schema < 8 && keepGradesAhead(owner))
            changed = true;
        owner.schema = SCHEMA;
        return changed;
    }

    private static boolean migrateMerged(OwnerData owner, Merge merge) {
        return migrateMerged(owner, merge, false);
    }

    private static boolean migrateMerged(OwnerData owner, Merge merge, boolean laterDone) {
        QuestState kept = owner.quests.get(merge.kept());
        if (kept == null || !kept.isCompleted() || kept.taskCount() != merge.keptTasks())
            return false;
        long[] progress = new long[merge.total()];
        long flags = kept.giftFlags() & (merge.keptStays() >= Long.SIZE ? -1L : (1L << merge.keptStays()) - 1);
        copyDone(kept, progress, 0, merge.keptStays());
        int offset = merge.keptStays();
        boolean reopen = false;
        for (Part part : merge.parts()) {
            QuestState state = owner.quests.get(part.id());
            if (state != null && state.isCompleted() && (!reopen || laterDone)) {
                copyDone(state, progress, offset, part.tasks());
                flags |= shifted(state.giftFlags(), offset);
            } else {
                if ((!reopen || laterDone) && state != null) {
                    for (int i = 0; i < part.tasks(); i++)
                        progress[offset + i] = state.progress(i);
                    flags |= shifted(state.giftFlags(), offset);
                }
                reopen = true;
                if (state != null && !state.isCompleted() && !part.stays())
                    owner.quests.remove(part.id());
            }
            offset += part.tasks();
        }
        if (reopen) {
            Map<String, Integer> paid = paidBefore(owner, merge);
            kept.migrateReopen(progress, flags);
            kept.setPaidRewards(paid);
        } else {
            for (int i = merge.keptStays(); i < progress.length; i++)
                kept.setProgress(i, progress[i]);
        }
        return true;
    }

    private static boolean wheelAlreadyLearned(OwnerData owner) {
        QuestState wheel = owner.quests.get(MARTHAS_WHEEL);
        if (wheel == null || !wheel.isCompleted() || owner.quests.containsKey(NABILS_DRAWING))
            return false;
        owner.quests.put(NABILS_DRAWING, QuestState.migratedCompleted(-1, -1));
        return true;
    }

    private static boolean keepMovedGrades(OwnerData owner) {
        boolean changed = false;
        for (var grade : GRADE_MOVED.entrySet()) {
            QuestState before = owner.quests.get(grade.getKey());
            if (before == null || before.completions() == 0)
                continue;
            QuestState now = owner.quests.get(grade.getValue());
            if (now == null) {
                owner.quests.put(grade.getValue(), QuestState.migratedCompleted(-1, -1));
                changed = true;
            } else if (now.migrateToCompleted(-1, -1)) {
                changed = true;
            }
        }
        return changed;
    }

    private static boolean keepGradesAhead(OwnerData owner) {
        boolean changed = false;
        for (var grade : GRADE_EARNED_AHEAD.entrySet()) {
            QuestState before = owner.quests.get(grade.getKey());
            String quest = grade.getValue().getKey();
            QuestState now = owner.quests.get(quest);
            if (before == null || before.completions() == 0 || now != null && now.completions() > 0)
                continue;
            Map<String, Integer> clothing = Map.of(grade.getValue().getValue(), 1);
            owner.earnedAhead.put(quest, clothing);
            if (now != null)
                now.setPaidRewards(clothing);
            changed = true;
        }
        return changed;
    }

    private static boolean dropNotStarted(OwnerData owner) {
        boolean changed = false;
        for (String id : NOT_STARTED) {
            QuestState state = owner.quests.get(id);
            if (state == null || !state.isActive() || state.completions() > 0 || state.giftFlags() != 0)
                continue;
            boolean moved = false;
            for (int i = 0; i < state.taskCount() && !moved; i++)
                moved = state.progress(i) != 0;
            if (moved)
                continue;
            owner.quests.remove(id);
            owner.dropped.add(id);
            changed = true;
        }
        return changed;
    }

    private static boolean dropFirstTasks(OwnerData owner) {
        boolean changed = false;
        for (var dropped : DROPPED_FIRST.entrySet()) {
            QuestState state = owner.quests.get(dropped.getKey());
            if (state == null || !state.migrateDropFirstTask(dropped.getValue()))
                continue;
            changed = true;
            OwnerData.Handed handed = owner.handed.get(dropped.getKey());
            if (handed != null)
                owner.handed.put(dropped.getKey(), new OwnerData.Handed(handed.run(), handed.tasks() >>> 1));
        }
        return changed;
    }

    private static boolean addFirstTasks(OwnerData owner) {
        boolean changed = false;
        for (var added : ADDED_FIRST.entrySet()) {
            QuestState state = owner.quests.get(added.getKey());
            if (state == null || !state.migrateAddFirstTask(added.getValue()))
                continue;
            changed = true;
            OwnerData.Handed handed = owner.handed.get(added.getKey());
            if (handed != null)
                owner.handed.put(added.getKey(), new OwnerData.Handed(handed.run(), handed.tasks() << 1));
        }
        return changed;
    }

    private static Map<String, Integer> paidBefore(OwnerData owner, Merge merge) {
        Map<String, Integer> paid = new java.util.HashMap<>();
        java.util.List<String> ids = new java.util.ArrayList<>();
        ids.add(merge.kept());
        for (Part part : merge.parts())
            ids.add(part.id());
        for (String id : ids) {
            QuestState state = owner.quests.get(id);
            Map<String, Integer> credit = PAID.get(id);
            if (credit != null && state != null && state.isCompleted() && state.claimed() && state.heldRewards() == 0)
                credit.forEach((key, count) -> paid.merge(key, count, Integer::sum));
        }
        return paid;
    }

    private static void copyDone(QuestState state, long[] into, int offset, int tasks) {
        for (int i = 0; i < tasks; i++)
            into[offset + i] = Math.max(1, state.progress(i));
    }

    private static long shifted(long flags, int offset) {
        return offset >= Long.SIZE ? 0 : flags << offset;
    }

    private static boolean migrateMailRound(OwnerData owner) {
        QuestState call = owner.quests.get(MAIL_CALL);
        if (call == null || !call.isCompleted() || call.taskCount() != 1)
            return false;
        QuestState round = owner.quests.get(SPECIAL_DELIVERY);
        if (round != null && round.isCompleted())
            return false;
        int signed = 0;
        boolean inOrder = true;
        for (String id : MAIL_LETTERS) {
            QuestState letter = owner.quests.get(id);
            boolean done = letter != null && (letter.isCompleted() || letter.progress(0) > 0);
            if (letter != null && !letter.isCompleted() && letter.progress(0) > 0)
                letter.migrateToCompleted(-1, -1);
            if (done && inOrder) signed++;
            else inOrder = false;
        }
        call.migrateReopen(1 + 2 * signed);
        if (round != null)
            round.clearProgress(1);
        return true;
    }

    static String pin(String saved) {
        if (saved.equals(SPECIAL_DELIVERY) || MAIL_LETTERS.contains(saved))
            return MAIL_CALL;
        for (var merges : java.util.List.of(MERGED, MERGED_2, MERGED_3))
            for (Merge merge : merges)
                for (Part part : merge.parts())
                    if (part.id().equals(saved))
                        return merge.kept();
        return MOVED.getOrDefault(saved, saved);
    }
}
