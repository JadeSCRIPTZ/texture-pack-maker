package com.jadescriptz.tpm.core;

import java.util.ArrayDeque;

/** Snapshot undo/redo. Textures are tiny, so whole-image copies are cheap. */
public final class History {
    private static final int LIMIT = 50;
    private final ArrayDeque<int[]> undo = new ArrayDeque<>(), redo = new ArrayDeque<>();

    /** Call with the pixels as they were before a change. */
    public void record(int[] before) {
        undo.push(before.clone());
        if (undo.size() > LIMIT) undo.removeLast();
        redo.clear();
    }

    public boolean undo(int[] current) {
        return swap(undo, redo, current);
    }

    public boolean redo(int[] current) {
        return swap(redo, undo, current);
    }

    private static boolean swap(ArrayDeque<int[]> from, ArrayDeque<int[]> to, int[] current) {
        if (from.isEmpty() || from.peek().length != current.length) return false;
        to.push(current.clone());
        System.arraycopy(from.pop(), 0, current, 0, current.length);
        return true;
    }
}
