package com.jadescriptz.tpm.client.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** A tab of the right sidebar. A new tool (layers, animation, 3D) is one more class in EditorScreen.tabs. */
interface SidePanel {
    String title();

    Icon icon();

    void draw(EditorScreen screen, GuiGraphicsExtractor g, Rect area);

    /** Release GPU images when the editor closes. */
    default void close() {}
}
