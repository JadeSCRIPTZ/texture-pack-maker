package com.jadescriptz.tpm.client.ui;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** A confirmation dialog drawn over a dimmed screen. */
final class Modal {
    final String title, body, confirm;
    final boolean danger;
    final Runnable action;

    Modal(String title, String body, String confirm, boolean danger, Runnable action) {
        this.title = title;
        this.body = body;
        this.confirm = confirm;
        this.danger = danger;
        this.action = action;
    }

    void draw(Ui ui, GuiGraphicsExtractor g, int screenW, int screenH, Runnable close) {
        g.fill(0, 0, screenW, screenH, 0xB0000000);
        int w = Math.min(230, screenW - 20), pad = 10;
        int bodyLines = (int) Math.ceil(ui.font.width(body) / (double) (w - 2 * pad)) + 1;
        int h = 22 + bodyLines * 11 + 30, x = (screenW - w) / 2, y = (screenH - h) / 2;
        Theme.shadow(g, x, y, w, h);
        Theme.box(g, x, y, w, h, Theme.PANEL, Theme.BORDER);
        g.text(ui.font, title, x + pad, y + 9, Theme.TEXT, true);
        ui.wrapped(g, body, x + pad, y + 24, w - 2 * pad, Theme.MUTED);
        int by = y + h - 24, cw = Math.max(52, ui.buttonWidth(confirm, null)), kw = 52;
        ui.button(g, x + w - pad - cw, by, cw, 16, confirm, null, danger ? Ui.Style.DANGER : Ui.Style.PRIMARY, false, null, () -> {
            close.run();
            action.run();
        });
        ui.button(g, x + w - pad - cw - 4 - kw, by, kw, 16, "Cancel", null, Ui.Style.DEFAULT, false, null, close);
    }
}
