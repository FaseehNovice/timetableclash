package service;

import model.EditSnapshot;

import java.util.ArrayList;
import java.util.List;

/** Undo/redo stack of timetable edits (timetable plus course selection). */
public final class TimetableEditHistory {
    private final List<EditSnapshot> history = new ArrayList<>();
    private int index = -1;

    public void reset(EditSnapshot snapshot) {
        history.clear();
        history.add(snapshot.copy());
        index = 0;
    }

    public void push(EditSnapshot snapshot) {
        while (history.size() > index + 1) {
            history.remove(history.size() - 1);
        }
        history.add(snapshot.copy());
        index++;
    }

    public EditSnapshot undo() {
        if (!canUndo()) {
            return null;
        }
        index--;
        return history.get(index).copy();
    }

    public EditSnapshot redo() {
        if (!canRedo()) {
            return null;
        }
        index++;
        return history.get(index).copy();
    }

    public boolean canUndo() {
        return index > 0;
    }

    public boolean canRedo() {
        return index >= 0 && index < history.size() - 1;
    }
}
