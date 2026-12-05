package fyi.mllab.metronome;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

final class LyricsLibrary {
    private final ArrayList<Sheet> sheets = new ArrayList<>();
    private String selectedId;

    LyricsLibrary(List<Sheet> initialSheets, String selectedId) {
        for (Sheet sheet : initialSheets) {
            if (find(sheet.id) == null) sheets.add(sheet);
        }
        this.selectedId = find(selectedId) == null
                ? (sheets.isEmpty() ? null : sheets.get(0).id)
                : selectedId;
    }

    List<Sheet> sheets() {
        return Collections.unmodifiableList(new ArrayList<>(sheets));
    }

    Sheet selected() {
        return find(selectedId);
    }

    Sheet find(String id) {
        if (id == null) return null;
        for (Sheet sheet : sheets) {
            if (sheet.id.equals(id)) return sheet;
        }
        return null;
    }

    void add(String id, String title) {
        Objects.requireNonNull(id, "id");
        if (id.isEmpty() || find(id) != null) {
            throw new IllegalArgumentException("Lyrics sheet id must be unique and non-empty.");
        }
        sheets.add(new Sheet(id, title, ""));
        selectedId = id;
    }

    boolean select(String id) {
        if (find(id) == null) return false;
        selectedId = id;
        return true;
    }

    boolean update(String id, String title, String lyrics) {
        for (int i = 0; i < sheets.size(); i++) {
            Sheet sheet = sheets.get(i);
            if (sheet.id.equals(id)) {
                sheets.set(i, new Sheet(id, title, lyrics));
                return true;
            }
        }
        return false;
    }

    boolean delete(String id) {
        for (int i = 0; i < sheets.size(); i++) {
            if (sheets.get(i).id.equals(id)) {
                sheets.remove(i);
                if (id.equals(selectedId)) {
                    selectedId = sheets.isEmpty() ? null : sheets.get(Math.min(i, sheets.size() - 1)).id;
                }
                return true;
            }
        }
        return false;
    }

    static final class Sheet {
        final String id;
        final String title;
        final String lyrics;

        Sheet(String id, String title, String lyrics) {
            this.id = Objects.requireNonNull(id, "id");
            String normalizedTitle = title == null ? "" : title.trim();
            this.title = normalizedTitle.isEmpty() ? "Untitled lyrics" : normalizedTitle;
            this.lyrics = lyrics == null ? "" : lyrics;
        }
    }
}
