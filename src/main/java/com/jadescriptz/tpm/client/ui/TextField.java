package com.jadescriptz.tpm.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.lwjgl.glfw.GLFW;

import java.util.function.Consumer;
import java.util.function.IntPredicate;

/** A single-line text input with caret, selection, clipboard and an accent focus ring. */
final class TextField {
    static final IntPredicate ANY = cp -> cp >= 32 && cp != 127;
    static final IntPredicate DIGITS = cp -> cp >= '0' && cp <= '9';
    static final IntPredicate HEX = cp -> cp == '#' || Character.digit(cp, 16) >= 0;

    private final String hint;
    private final int maxLength;
    private final IntPredicate allowed;
    private final Consumer<String> onChange;
    private String value = "";
    private int cursor, anchor, scroll;

    TextField(String hint, int maxLength, IntPredicate allowed, Consumer<String> onChange) {
        this.hint = hint;
        this.maxLength = maxLength;
        this.allowed = allowed;
        this.onChange = onChange;
    }

    String value() {
        return value;
    }

    /** Programmatic change: does not call the listener. */
    void set(String v) {
        value = v;
        cursor = anchor = 0;
        scroll = 0;
    }

    private boolean hasSelection() {
        return cursor != anchor;
    }

    void draw(Ui ui, GuiGraphicsExtractor g, int x, int y, int w, int h, Icon lead) {
        boolean focus = ui.focused == this, hov = ui.hovered(x, y, w, h);
        Theme.box(g, x, y, w, h, Theme.BG, focus ? Theme.ACCENT : hov ? Theme.HOVER : Theme.BORDER);
        int pad = lead != null ? 17 : 5, tx = x + pad, tw = w - pad - 5, ty = y + (h - 8) / 2;
        if (lead != null) lead.draw(g, x + 5, y + (h - 9) / 2, focus ? Theme.ACCENT : Theme.FAINT);

        int caretX = ui.font.width(value.substring(0, cursor));
        if (caretX - scroll > tw) scroll = caretX - tw;
        if (caretX - scroll < 0) scroll = caretX;
        if (ui.font.width(value) <= tw) scroll = 0;

        g.enableScissor(tx, y + 1, tx + tw + 1, y + h - 1);
        if (focus && hasSelection()) {
            int a = ui.font.width(value.substring(0, Math.min(cursor, anchor))) - scroll;
            int b = ui.font.width(value.substring(0, Math.max(cursor, anchor))) - scroll;
            g.fill(tx + a, y + 2, tx + b, y + h - 2, 0x663C8FD6);
        }
        if (value.isEmpty() && !focus) g.text(ui.font, hint, tx, ty, Theme.FAINT, false);
        else g.text(ui.font, value, tx - scroll, ty, Theme.TEXT, false);
        if (focus && (System.currentTimeMillis() / 500) % 2 == 0) g.fill(tx + caretX - scroll, y + 3, tx + caretX - scroll + 1, y + h - 3, Theme.ACCENT_HI);
        g.disableScissor();

        ui.area(x, y, w, h, (mx, my, pressed) -> {
            int i = indexAt(ui, mx - tx + scroll);
            if (pressed) {
                ui.focused = this;
                anchor = i;
            }
            cursor = i;
        });
    }

    private int indexAt(Ui ui, double px) {
        int best = 0;
        for (int i = 1; i <= value.length(); i++) {
            if (ui.font.width(value.substring(0, i)) - ui.font.width(value.substring(i - 1, i)) / 2.0 <= px) best = i;
        }
        return best;
    }

    private void replaceSelection(String insert) {
        int from = Math.min(cursor, anchor), to = Math.max(cursor, anchor);
        String next = value.substring(0, from) + insert + value.substring(to);
        if (next.length() > maxLength) return;
        value = next;
        cursor = anchor = from + insert.length();
        onChange.accept(value);
    }

    private void move(int to, boolean extend) {
        cursor = Math.max(0, Math.min(value.length(), to));
        if (!extend) anchor = cursor;
    }

    /** Returns true for every key: a focused field swallows the keyboard. */
    boolean key(Ui ui, int key, int mods) {
        boolean ctrl = (mods & (GLFW.GLFW_MOD_CONTROL | GLFW.GLFW_MOD_SUPER)) != 0, shift = (mods & GLFW.GLFW_MOD_SHIFT) != 0;
        long window = Minecraft.getInstance().getWindow().handle();
        switch (key) {
            case GLFW.GLFW_KEY_BACKSPACE -> {
                if (!hasSelection() && cursor > 0) anchor = cursor - 1;
                replaceSelection("");
            }
            case GLFW.GLFW_KEY_DELETE -> {
                if (!hasSelection() && cursor < value.length()) anchor = cursor + 1;
                replaceSelection("");
            }
            case GLFW.GLFW_KEY_LEFT -> move(hasSelection() && !shift ? Math.min(cursor, anchor) : cursor - 1, shift);
            case GLFW.GLFW_KEY_RIGHT -> move(hasSelection() && !shift ? Math.max(cursor, anchor) : cursor + 1, shift);
            case GLFW.GLFW_KEY_HOME -> move(0, shift);
            case GLFW.GLFW_KEY_END -> move(value.length(), shift);
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> ui.focused = null;
            case GLFW.GLFW_KEY_A -> {
                if (ctrl) {
                    anchor = 0;
                    cursor = value.length();
                }
            }
            case GLFW.GLFW_KEY_C, GLFW.GLFW_KEY_X -> {
                if (ctrl && hasSelection()) {
                    GLFW.glfwSetClipboardString(window, value.substring(Math.min(cursor, anchor), Math.max(cursor, anchor)));
                    if (key == GLFW.GLFW_KEY_X) replaceSelection("");
                }
            }
            case GLFW.GLFW_KEY_V -> {
                if (ctrl) {
                    String clip = GLFW.glfwGetClipboardString(window);
                    if (clip != null) replaceSelection(clip.codePoints().filter(allowed).collect(StringBuilder::new,
                            StringBuilder::appendCodePoint, StringBuilder::append).toString());
                }
            }
            default -> {
            }
        }
        return true;
    }

    boolean chars(int codepoint) {
        if (!allowed.test(codepoint)) return false;
        replaceSelection(new String(Character.toChars(codepoint)));
        return true;
    }
}
