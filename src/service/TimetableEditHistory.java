package service;

import datastructures.Stack;
import model.EditSnapshot;

public final class TimetableEditHistory {
    private final Stack<EditSnapshot> undoStack = new Stack<>();
    private final Stack<EditSnapshot> redoStack = new Stack<>();
    private EditSnapshot current;

    public void reset(EditSnapshot snapshot) {
        undoStack.clear();
        redoStack.clear();
        current = snapshot;
    }

    public void push(EditSnapshot snapshot) {
        if (current != null) {
            undoStack.push(current);
        }
        redoStack.clear();
        current = snapshot;
    }

    public EditSnapshot undo() {
        if (!canUndo()) {
            return null;
        }
        redoStack.push(current);
        current = undoStack.pop();
        return current;
    }

    public EditSnapshot redo() {
        if (!canRedo()) {
            return null;
        }
        undoStack.push(current);
        current = redoStack.pop();
        return current;
    }

    public boolean canUndo() {
        return !undoStack.isEmpty();
    }

    public boolean canRedo() {
        return !redoStack.isEmpty();
    }
}
