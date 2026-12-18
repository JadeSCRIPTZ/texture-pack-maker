package com.jadescriptz.tpm.core;

import java.util.ArrayDeque;
import java.util.BitSet;

/** ARGB pixel buffer with the editing operations. Rows outside the clip are never touched (animation frames). */
public final class PixelCanvas {
    public final int width, height;
    public final int[] px;
    private int top, bottom;

    public PixelCanvas(int width, int height, int[] px) {
        if (width <= 0 || height <= 0 || px.length != width * height) throw new IllegalArgumentException("bad image size");
        this.width = width;
        this.height = height;
        this.px = px;
        this.bottom = height;
    }

    public void clip(int top, int bottom) {
        this.top = Math.max(0, top);
        this.bottom = Math.min(height, bottom);
    }

    public boolean inside(int x, int y) {
        return x >= 0 && x < width && y >= top && y < bottom;
    }

    public int get(int x, int y) {
        return px[y * width + x];
    }

    /** Source-over blend of src (scaled by opacity) onto dst. */
    public static int blend(int dst, int src, float opacity) {
        float sa = (src >>> 24) / 255f * opacity, da = (dst >>> 24) / 255f;
        float oa = sa + da * (1 - sa);
        if (oa <= 0) return 0;
        int out = Math.round(oa * 255) << 24;
        for (int shift = 0; shift <= 16; shift += 8) {
            float c = (((src >> shift) & 255) * sa + ((dst >> shift) & 255) * da * (1 - sa)) / oa;
            out |= Math.round(c) << shift;
        }
        return out;
    }

    private static int erase(int dst, float opacity) {
        int a = Math.round((dst >>> 24) * (1 - opacity));
        return a == 0 ? 0 : (dst & 0xFFFFFF) | (a << 24);
    }

    private void apply(int i, int argb, float opacity, boolean eraser) {
        px[i] = eraser ? erase(px[i], opacity) : blend(px[i], argb, opacity);
    }

    /** Square brush. {@code touched} stops one stroke from blending the same pixel twice. */
    public void stamp(int x, int y, int size, int argb, float opacity, boolean eraser, BitSet touched) {
        for (int dy = 0; dy < size; dy++) {
            for (int dx = 0; dx < size; dx++) {
                int tx = x - (size - 1) / 2 + dx, ty = y - (size - 1) / 2 + dy;
                if (!inside(tx, ty) || touched.get(ty * width + tx)) continue;
                touched.set(ty * width + tx);
                apply(ty * width + tx, argb, opacity, eraser);
            }
        }
    }

    /** Bresenham line so fast mouse movement leaves no gaps. */
    public void line(int x0, int y0, int x1, int y1, int size, int argb, float opacity, boolean eraser, BitSet touched) {
        int dx = Math.abs(x1 - x0), dy = -Math.abs(y1 - y0), sx = x0 < x1 ? 1 : -1, sy = y0 < y1 ? 1 : -1, err = dx + dy;
        while (true) {
            stamp(x0, y0, size, argb, opacity, eraser, touched);
            if (x0 == x1 && y0 == y1) return;
            int e2 = 2 * err;
            if (e2 >= dy) { err += dy; x0 += sx; }
            if (e2 <= dx) { err += dx; y0 += sy; }
        }
    }

    /** 4-way flood fill of the colour under (x, y). All fully transparent pixels count as one colour. */
    public void fill(int x, int y, int argb, float opacity) {
        if (!inside(x, y)) return;
        int seed = get(x, y);
        BitSet seen = new BitSet(px.length);
        ArrayDeque<int[]> todo = new ArrayDeque<>();
        todo.push(new int[]{x, y});
        while (!todo.isEmpty()) {
            int[] p = todo.pop();
            if (!inside(p[0], p[1])) continue;
            int i = p[1] * width + p[0];
            if (seen.get(i) || !(px[i] == seed || (px[i] >>> 24) == 0 && (seed >>> 24) == 0)) continue;
            seen.set(i);
            apply(i, argb, opacity, false);
            todo.push(new int[]{p[0] + 1, p[1]});
            todo.push(new int[]{p[0] - 1, p[1]});
            todo.push(new int[]{p[0], p[1] + 1});
            todo.push(new int[]{p[0], p[1] - 1});
        }
    }

    /** Rectangle between two corners. The outline is as thick as the brush. */
    public void rect(int x0, int y0, int x1, int y1, boolean filled, int size, int argb, float opacity, BitSet touched) {
        int l = Math.min(x0, x1), r = Math.max(x0, x1), t = Math.min(y0, y1), b = Math.max(y0, y1);
        if (filled) {
            for (int y = t; y <= b; y++) {
                for (int x = l; x <= r; x++) stamp(x, y, 1, argb, opacity, false, touched);
            }
            return;
        }
        line(l, t, r, t, size, argb, opacity, false, touched);
        line(r, t, r, b, size, argb, opacity, false, touched);
        line(r, b, l, b, size, argb, opacity, false, touched);
        line(l, b, l, t, size, argb, opacity, false, touched);
    }

    public void flipHorizontal() {
        for (int y = top; y < bottom; y++) {
            for (int x = 0; x < width / 2; x++) swap(y * width + x, y * width + width - 1 - x);
        }
    }

    public void flipVertical() {
        for (int y = 0; y < (bottom - top) / 2; y++) {
            for (int x = 0; x < width; x++) swap((top + y) * width + x, (bottom - 1 - y) * width + x);
        }
    }

    /** Only a square area (the current frame) can turn in place. */
    public boolean canRotate() {
        return bottom - top == width;
    }

    public void rotateClockwise() {
        if (!canRotate()) return;
        int n = width;
        int[] old = new int[n * n];
        for (int y = 0; y < n; y++) System.arraycopy(px, (top + y) * width, old, y * n, n);
        for (int y = 0; y < n; y++) {
            for (int x = 0; x < n; x++) px[(top + y) * width + x] = old[(n - 1 - x) * n + y];
        }
    }

    private void swap(int a, int b) {
        int t = px[a];
        px[a] = px[b];
        px[b] = t;
    }
}
