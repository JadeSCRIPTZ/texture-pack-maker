package com.jadescriptz.tpm.core;

/** Opaque ARGB colour helpers. Hue, saturation and value are all 0..1. */
public final class ColorUtil {
    public static int hsv(float h, float s, float v) {
        float h6 = (h - (float) Math.floor(h)) * 6;
        int i = (int) h6;
        float f = h6 - i, p = v * (1 - s), q = v * (1 - s * f), t = v * (1 - s * (1 - f));
        return switch (i % 6) {
            case 0 -> rgb(v, t, p);
            case 1 -> rgb(q, v, p);
            case 2 -> rgb(p, v, t);
            case 3 -> rgb(p, q, v);
            case 4 -> rgb(t, p, v);
            default -> rgb(v, p, q);
        };
    }

    private static int rgb(float r, float g, float b) {
        return 0xFF000000 | Math.round(r * 255) << 16 | Math.round(g * 255) << 8 | Math.round(b * 255);
    }

    public static float[] toHsv(int argb) {
        float r = ((argb >> 16) & 255) / 255f, g = ((argb >> 8) & 255) / 255f, b = (argb & 255) / 255f;
        float max = Math.max(r, Math.max(g, b)), d = max - Math.min(r, Math.min(g, b)), h = 0;
        if (d > 0) {
            if (max == r) h = ((g - b) / d + 6) % 6;
            else if (max == g) h = (b - r) / d + 2;
            else h = (r - g) / d + 4;
        }
        return new float[]{h / 6, max == 0 ? 0 : d / max, max};
    }

    /** "#RRGGBB" or "RRGGBB", otherwise null. */
    public static Integer parseHex(String text) {
        String s = text.startsWith("#") ? text.substring(1) : text;
        return s.matches("[0-9a-fA-F]{6}") ? 0xFF000000 | Integer.parseInt(s, 16) : null;
    }

    public static String hex(int argb) {
        return String.format("#%06X", argb & 0xFFFFFF);
    }

    /** Takes hue and saturation from {@code target}, keeps the pixel's brightness and alpha. */
    public static int recolor(int argb, int target) {
        float[] t = toHsv(target);
        return (argb & 0xFF000000) | (hsv(t[0], t[1], toHsv(argb)[2]) & 0xFFFFFF);
    }
}
