package com.lowdragmc.lowdraglib2.gui.ui.elements;

import com.lowdragmc.lowdraglib2.utils.LocalizationUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.stream.Stream;
import net.minecraft.resources.ResourceLocation;

/**
 * What typed text finds in an {@link ItemLibraryPanel}, the best first. Every word has to be found somewhere: in
 * the name, in the {@linkplain ILibraryItem#getKeywords() keywords} or in the name of the folder.
 */
public final class LibrarySearch {
    /** How well a word fits; the sum over all words orders the results. */
    private static final int SAME = 0, STARTS = 1, STARTS_A_WORD = 2, IN_NAME = 3, KEYWORD = 4, IN_KEYWORDS = 5, FOLDER = 7;
    private static final int NOT_FOUND = -1;

    private record Found<T>(T item, int rank, int length) {
    }

    private LibrarySearch() {
    }

    /** @param folder the name of the folder an item is in, or empty */
    public static <T extends ILibraryItem> List<T> find(String text, Stream<T> items, Function<T, String> folder) {
        var words = text.toLowerCase(Locale.ROOT).trim().split("\\s+");
        var found = new ArrayList<Found<T>>();
        items.forEach(item -> {
            var name = LocalizationUtils.format(item.getDisplayName().getString().replace("%", "%%")).toLowerCase(Locale.ROOT);
            var keywords = (item.getKeywords().getString() + "," + item.getSearchableName()).toLowerCase(Locale.ROOT);
            int rank = rank(words, name, keywords, folder.apply(item).toLowerCase(Locale.ROOT));
            if (rank != NOT_FOUND) found.add(new Found<>(item, rank, name.length()));
        });
        found.sort(Comparator.<Found<T>>comparingInt(Found::rank).thenComparingInt(Found::length));
        return found.stream().map(Found::item).toList();
    }

    /** How well something with an id fits a word, in lower case, that somebody looks for: the lower the better, negative for not at all. */
    public static int rank(String word, String name, ResourceLocation id) {
        return word.equals(id.getPath()) || word.equals(id.toString()) ? SAME : rank(word.split("\\s+"), name.toLowerCase(Locale.ROOT), id.toString(), "");
    }

    static int rank(String[] words, String name, String keywords, String folder) {
        int sum = 0;
        for (var word : words) {
            int rank = rank(word, name, keywords, folder);
            if (rank == NOT_FOUND) return NOT_FOUND;
            sum += rank;
        }
        // several words as they are written beat the same words here and there
        return words.length > 1 && name.startsWith(String.join(" ", words)) ? SAME : sum;
    }

    private static int rank(String word, String name, String keywords, String folder) {
        if (name.equals(word)) return SAME;
        if (name.startsWith(word)) return STARTS;
        if (startsAWord(name, word)) return STARTS_A_WORD;
        if (name.contains(word)) return IN_NAME;
        if (startsAWord(keywords, word)) return KEYWORD;
        if (keywords.contains(word)) return IN_KEYWORDS;
        return folder.contains(word) ? FOLDER : NOT_FOUND;
    }

    private static boolean startsAWord(String text, String word) {
        for (int at = text.indexOf(word); at >= 0; at = text.indexOf(word, at + 1)) {
            if (at == 0 || !Character.isLetterOrDigit(text.charAt(at - 1))) return true;
        }
        return false;
    }
}
