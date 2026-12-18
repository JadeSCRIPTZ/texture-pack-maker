package com.jadescriptz.tpm.client.ui;

record Rect(int x, int y, int w, int h) {
    boolean has(double mx, double my) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }
}
