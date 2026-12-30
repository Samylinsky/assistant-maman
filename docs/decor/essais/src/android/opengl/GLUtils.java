package android.opengl;
import android.graphics.Bitmap;
import java.nio.*;
public class GLUtils {
    public static void texImage2D(int cible, int niveau, Bitmap b, int bord) {
        if (b.mort) throw new IllegalStateException("bitmap recyclé");
        ByteBuffer d = ByteBuffer.allocateDirect(b.p.length * 4); byte[] z = new byte[b.p.length * 4];
        for (int i = 0; i < b.p.length; i++) { int c = b.p[i]; z[4 * i] = (byte) (c >> 16); z[4 * i + 1] = (byte) (c >> 8); z[4 * i + 2] = (byte) c; z[4 * i + 3] = (byte) (c >>> 24); }
        d.put(z).position(0); GLES20.glTexImage2D(cible, niveau, GLES20.GL_RGBA, b.l, b.h, bord, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, d);
    }
}
