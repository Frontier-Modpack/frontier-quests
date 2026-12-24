package dev.carb.frontierquests.quest;

public final class Quests {
    private static volatile QuestBook book = QuestBook.EMPTY;

    private Quests() {}

    public static QuestBook book() {
        return book;
    }

    public static void set(QuestBook newBook) {
        book = newBook;
    }
}
