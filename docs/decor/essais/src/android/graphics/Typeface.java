package android.graphics;
import android.content.res.AssetManager;
public class Typeface { public java.awt.Font f; public static Typeface createFromAsset(AssetManager a, String n) { try { Typeface t = new Typeface(); t.f = java.awt.Font.createFont(java.awt.Font.TRUETYPE_FONT, new java.io.File(AssetManager.DOSSIER, n)); return t; } catch (Exception e) { throw new RuntimeException(e); } } }
