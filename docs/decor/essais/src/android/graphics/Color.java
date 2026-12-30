package android.graphics;
public class Color { public static int rgb(int r, int v, int b) { return 0xFF000000 | r << 16 | v << 8 | b; } public static int argb(int a, int r, int v, int b) { return a << 24 | r << 16 | v << 8 | b; } }
