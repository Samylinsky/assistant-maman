package fr.maman.vocal;
import java.nio.ByteBuffer;
/** Un écran qui n'existe pas : une image à la place. */
final class Ecran {
    static { System.load("/home/claude/gl/libgles.so"); }
    static native String ouvrir(String egl, String gles, boolean angle, int l, int h);
    static String ouvrir(int l, int h) {
        boolean mesa = true; String a = "/opt/pw-browsers/chromium-1243/chrome-linux64/";
        String s = mesa ? ouvrir("/usr/lib/x86_64-linux-gnu/libEGL.so.1", "/usr/lib/x86_64-linux-gnu/libGLESv2.so.2", false, l, h) : ouvrir(a + "libEGL.so", a + "libGLESv2.so", true, l, h);
        if (s == null) throw new RuntimeException("pas de dessin"); return s;
    }
    static java.awt.image.BufferedImage lire(int l, int h) {
        ByteBuffer d = ByteBuffer.allocateDirect(l * h * 4); android.opengl.GLES20.glReadPixels(0, 0, l, h, 0x1908, 0x1401, d); java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(l, h, 1);
        for (int y = 0; y < h; y++) for (int x = 0; x < l; x++) { int k = ((h - 1 - y) * l + x) * 4; im.setRGB(x, y, (d.get(k) & 255) << 16 | (d.get(k + 1) & 255) << 8 | d.get(k + 2) & 255); } return im;
    }
}
