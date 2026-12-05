package fyi.mllab.metronome;

import org.junit.Test;

import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class LyricsLibraryTest {
    @Test
    public void createsSelectsAndEditsSheets() {
        var library = new LyricsLibrary(Collections.emptyList(), null);
        library.add("one", " First song ");
        library.add("two", "Second song");

        assertEquals("two", library.selected().id);
        assertTrue(library.select("one"));
        assertTrue(library.update("one", "Renamed", "First verse"));
        assertEquals("Renamed", library.selected().title);
        assertEquals("First verse", library.selected().lyrics);
        assertFalse(library.select("missing"));
        assertFalse(library.update("missing", "Missing", ""));
    }

    @Test
    public void deletingSelectedSheetSelectsNeighborAndEmptyLibraryHasNoSelection() {
        var library = new LyricsLibrary(Collections.emptyList(), null);
        library.add("one", "First");
        library.add("two", "Second");
        library.add("three", "Third");
        library.select("two");

        assertTrue(library.delete("two"));
        assertEquals("three", library.selected().id);
        assertTrue(library.delete("three"));
        assertEquals("one", library.selected().id);
        assertTrue(library.delete("one"));
        assertNull(library.selected());
        assertFalse(library.delete("missing"));
    }

    @Test
    public void restoresOnlyAnExistingSelectionAndSuppliesTitleForBlankInput() {
        var library = new LyricsLibrary(
                Collections.singletonList(new LyricsLibrary.Sheet("one", "  ", "Verse")), "missing");

        assertEquals("one", library.selected().id);
        assertEquals("Untitled lyrics", library.selected().title);
        assertEquals("Verse", library.selected().lyrics);
    }
}
