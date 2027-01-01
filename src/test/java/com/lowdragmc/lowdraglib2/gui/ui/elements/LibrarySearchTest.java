package com.lowdragmc.lowdraglib2.gui.ui.elements;

import com.lowdragmc.lowdraglib2.gui.texture.IGuiTexture;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LibrarySearchTest {
    private record Item(String name, String keywords, String folder) implements ILibraryItem {
        @Override
        public IGuiTexture getIcon() {
            return IGuiTexture.EMPTY;
        }

        @Override
        public Component getDisplayName() {
            return Component.literal(name);
        }

        @Override
        public String getSearchableName() {
            return "test_" + name.toLowerCase().replace(' ', '_');
        }

        @Override
        public Component getKeywords() {
            return Component.literal(keywords);
        }
    }

    private static final List<Item> ITEMS = List.of(
            new Item("Turbulence", "curl noise, wind", "Force"),
            new Item("Size over Life", "scale, shrink", "Attribute"),
            new Item("Set Size", "scale", "Attribute"),
            new Item("Size", "", "Attribute"),
            new Item("Resize by 100%", "", "Attribute"),
            new Item("Gravity", "fall", "Force"),
            new Item("Noise", "", "Math"));

    private static List<String> found(String text) {
        return LibrarySearch.find(text, ITEMS.stream(), Item::folder).stream().map(Item::name).toList();
    }

    @Test
    void theBestIsFirst() {
        assertEquals(List.of("Size", "Size over Life", "Set Size", "Resize by 100%"), found("size"));
    }

    @Test
    void everyWordHasToBeThereInAnyOrder() {
        assertEquals(List.of("Size over Life"), found("life size"));
        assertEquals(List.of(), found("size gravity"));
    }

    @Test
    void otherNamesAreFoundBehindTheName() {
        assertEquals(List.of("Noise", "Turbulence"), found("noise"));
        assertEquals(List.of("Turbulence"), found("Curl Noise"));
        assertEquals(List.of("Set Size", "Size over Life"), found("scale"));
    }

    @Test
    void aFolderBringsWhatIsInIt() {
        assertEquals(List.of("Gravity", "Turbulence"), found("force"));
    }

    @Test
    void signsAndSpacesDoNoHarm() {
        assertEquals(List.of("Resize by 100%"), found("  100%  "));
        assertEquals(ITEMS.size(), LibrarySearch.find("test_", Stream.concat(ITEMS.stream(), Stream.empty()), Item::folder).size());
        assertEquals(List.of(), found("("));
    }
}
