package android.graphics;
import java.io.*;
public class BitmapFactory {
    public static class Options { public boolean inScaled = true, inPremultiplied = true; public Bitmap.Config inPreferredConfig = Bitmap.Config.ARGB_8888; }
    /** Les images sont déjà décodées par Python : « RGBA », largeur, hauteur, puis les points. */
    public static Bitmap decodeStream(InputStream i, Rect r, Options o) {
        try {
            DataInputStream d = new DataInputStream(new BufferedInputStream(i, 1 << 20)); if (d.readInt() != 0x52474241) return null;
            Bitmap b = new Bitmap(d.readInt(), d.readInt()); byte[] z = new byte[b.l * b.h * 4]; d.readFully(z);
            for (int k = 0; k < b.p.length; k++) {
                int R = z[4 * k] & 255, V = z[4 * k + 1] & 255, B = z[4 * k + 2] & 255, A = z[4 * k + 3] & 255;
                if (o.inPremultiplied && A < 255) { R = (R * A + 127) / 255; V = (V * A + 127) / 255; B = (B * A + 127) / 255; }
                b.p[k] = A << 24 | R << 16 | V << 8 | B;
            }
            return b;
        } catch (IOException e) { return null; }
    }
}
