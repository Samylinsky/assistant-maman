package android.content.res;
import java.io.*;
public class AssetManager {
    public static final String DOSSIER = "/home/claude/samylinsky/assistant-maman/app/src/essai/assets", DECODEES = "/home/claude/gl/images";
    public static volatile String abimer = null, absent = null;
    public InputStream open(String n) throws IOException { if (n.equals(absent)) throw new FileNotFoundException(n); if (n.equals(abimer)) return new ByteArrayInputStream("precision mediump float; void main() { gl_FragColor = vec4(faux); }".getBytes()); File f = new File(DECODEES, n + ".rgba"); return new FileInputStream(f.exists() ? f : new File(DOSSIER, n)); }
}
