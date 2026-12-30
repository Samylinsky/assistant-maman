package android.graphics;
import java.awt.*;
import java.awt.image.*;
public class Canvas {
    final Bitmap b; public Canvas(Bitmap b) { this.b = b; }
    public void drawText(String s, float x, float y, Paint p) {
        BufferedImage im = new BufferedImage(b.l, b.h, BufferedImage.TYPE_INT_ARGB_PRE);
        float l = p.measureText(s), X = p.align == Paint.Align.CENTER ? x - l / 2 : x;
        if (p.rayon > 0) {
            BufferedImage o = new BufferedImage(b.l, b.h, BufferedImage.TYPE_INT_ARGB_PRE); ecrire(o, s, X, y, p, p.ombre); float sig = p.rayon * 0.57735f + 0.5f; int n = (int) Math.ceil(sig * 3); float[] k = new float[2 * n + 1]; float q = 0; for (int i = -n; i <= n; i++) q += k[i + n] = (float) Math.exp(-i * i / (2 * sig * sig)); for (int i = 0; i < k.length; i++) k[i] /= q;
            o = new ConvolveOp(new Kernel(k.length, 1, k), ConvolveOp.EDGE_NO_OP, null).filter(o, null); o = new ConvolveOp(new Kernel(1, k.length, k), ConvolveOp.EDGE_NO_OP, null).filter(o, null); im.createGraphics().drawImage(o, 0, 0, null);
        }
        ecrire(im, s, X, y, p, p.couleur);
        BufferedImage t = new BufferedImage(b.l, b.h, BufferedImage.TYPE_INT_ARGB_PRE); int[] d = ((DataBufferInt) t.getRaster().getDataBuffer()).getData(); System.arraycopy(b.p, 0, d, 0, d.length); t.createGraphics().drawImage(im, 0, 0, null); System.arraycopy(d, 0, b.p, 0, d.length);
    }
    private void ecrire(BufferedImage im, String s, float x, float y, Paint p, int c) {
        Graphics2D g = im.createGraphics(); g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON); g.setColor(new Color2(c)); g.setFont(p.police());
        for (String m : s.split("(?<= )")) { g.fill(p.police().createGlyphVector(Paint.FRC, m).getOutline(x, y)); x += p.measureText(m); }
    }
    static class Color2 extends java.awt.Color { Color2(int c) { super(c, true); } }
}
