package com.jadescriptz.tpm.client.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** A tab of the right sidebar. Add layers, animation or 3D tools by adding one to EditorScreen.tabs. */
interface SidePanel {
    String title();

    /** Create text boxes here; called again after a resize or tab switch. */
    default void init(EditorScreen screen, Rect area) {}

    void draw(EditorScreen screen, GuiGraphicsExtractor g, Rect area);
}
