package android.graphics;
import java.awt.image.BufferedImage;
public class Bitmap {
    public enum Config { ALPHA_8, RGB_565, ARGB_8888 }
    public final int l, h; public final int[] p; public boolean mort = false;     // ARGB, déjà multipliés
    Bitmap(int l, int h) { this.l = l; this.h = h; p = new int[l * h]; }
    public static Bitmap createBitmap(int l, int h, Config c) { return new Bitmap(l, h); }
    public int getWidth() { return l; }
    public int getHeight() { return h; }
    public void getPixels(int[] r, int o, int pas, int x, int y, int l, int h) { for (int j = 0; j < h; j++) System.arraycopy(p, (y + j) * this.l + x, r, o + j * pas, l); }
    public void recycle() { mort = true; }
}
