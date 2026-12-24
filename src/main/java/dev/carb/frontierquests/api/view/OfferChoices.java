package dev.carb.frontierquests.api.view;

import dev.carb.frontierquests.api.quest.QuestStatus;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.world.item.ItemStack;

public final class OfferChoices {
    private OfferChoices() {}

    public record Group(ChoiceInfo choice, List<QuestView> answers) {
        public String id() {
            return choice.id();
        }

        public boolean has(String questId) {
            for (QuestView answer : answers)
                if (answer.id().equals(questId))
                    return true;
            return false;
        }

        public QuestView page() {
            QuestInfo first = answers.get(0).info();
            boolean main = answers.stream().anyMatch(answer -> answer.info().main());
            boolean together = answers.stream().anyMatch(answer -> answer.info().together());
            ItemStack icon = choice.icon().isEmpty() ? first.icon() : choice.icon();
            QuestInfo info = new QuestInfo(choice.id(), choice.keyBase(), first.giver(), main, false, false, false,
                    choice.title(), choice.subtitle(), choice.description(), icon, List.of(), List.of(), false, "", together);
            return new QuestView(info, answers.get(0).dyn());
        }
    }

    public static List<Group> groups(List<QuestView> views) {
        Map<String, List<QuestView>> byChoice = new LinkedHashMap<>();
        Map<String, ChoiceInfo> infos = new LinkedHashMap<>();
        for (QuestView view : views) {
            Optional<ChoiceInfo> choice = view.info().choice();
            if (choice.isPresent() && view.dyn().status() == QuestStatus.OFFERED && !view.info().teaser()) {
                byChoice.computeIfAbsent(choice.get().id(), k -> new ArrayList<>()).add(view);
                infos.putIfAbsent(choice.get().id(), choice.get());
            }
        }
        List<Group> out = new ArrayList<>();
        byChoice.forEach((id, answers) -> {
            if (answers.size() >= 2)
                out.add(new Group(infos.get(id), List.copyOf(answers)));
        });
        return out;
    }

    public static Optional<Group> of(List<QuestView> views, String questId) {
        for (Group group : groups(views))
            if (group.has(questId))
                return Optional.of(group);
        return Optional.empty();
    }
}
