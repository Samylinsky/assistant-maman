package android.graphics;
import java.awt.font.*;
import java.util.*;
public class Paint {
    public static final int ANTI_ALIAS_FLAG = 1, SUBPIXEL_TEXT_FLAG = 128;
    public enum Align { LEFT, CENTER, RIGHT }
    public static class FontMetrics { public float ascent, descent; }
    Typeface f; float taille = 12, mots = 0, rayon = 0; int couleur, ombre; Align align = Align.LEFT;
    static final FontRenderContext FRC = new FontRenderContext(null, true, true);
    public Paint(int d) { }
    public Typeface setTypeface(Typeface t) { f = t; return t; }
    public void setTextAlign(Align a) { align = a; }
    public void setTextSize(float t) { taille = t; }
    public void setWordSpacing(float m) { mots = m; }
    public void setColor(int c) { couleur = c; }
    public void setShadowLayer(float r, float x, float y, int c) { rayon = r; ombre = c; }
    java.awt.Font police() { return f.f.deriveFont(taille); }
    public float measureText(String s) { float l = 0; for (char c : s.toCharArray()) if (c == ' ') l += mots; return l + (float) police().getStringBounds(s, FRC).getWidth(); }
    public FontMetrics getFontMetrics() { LineMetrics m = police().getLineMetrics("A", FRC); FontMetrics r = new FontMetrics(); r.ascent = -m.getAscent(); r.descent = m.getDescent(); return r; }
}
