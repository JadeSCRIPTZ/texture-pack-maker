package com.jadescriptz.tpm.client.ui;

record Rect(int x, int y, int w, int h) {
    boolean has(double mx, double my) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    int right() {
        return x + w;
    }

    int bottom() {
        return y + h;
    }

    Rect inset(int d) {
        return new Rect(x + d, y + d, w - 2 * d, h - 2 * d);
    }
}
