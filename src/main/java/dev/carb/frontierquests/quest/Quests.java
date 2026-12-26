package dev.carb.frontierquests.quest;

/** The loaded quests: one volatile reference, swapped whole on every reload. */
public final class Quests {
    private static volatile QuestBook book = QuestBook.EMPTY;

    private Quests() {}

    public static QuestBook book() {
        return book;
    }

    /** Swaps the book: the loader on every reload, and the game tests of other modules that need an isolated book. */
    public static void set(QuestBook newBook) {
        book = newBook;
    }
}
