package fr.maman.vocal;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/** Appli de test : prête à WhatsApp le message vocal qui vient d'être enregistré, et rien d'autre. Fermé à toutes les autres applications. */
public class VocalProvider extends ContentProvider {
    /** WhatsApp a-t-il vraiment ouvert l'enregistrement ? */
    static volatile boolean pris = false;
    static File dossier(Context c) { File d = new File(c.getCacheDir(), "vocal"); d.mkdirs(); return d; }
    static Uri uri(Context c, File f) { return Uri.parse("content://" + c.getPackageName() + ".vocal/" + f.getName()); }
    static String type(String nom) { return nom.endsWith(".ogg") ? "audio/ogg" : "audio/mp4"; }

    private File fichier(Uri u) throws FileNotFoundException {
        String n = u.getLastPathSegment();
        if (n == null || !n.matches("vocal-[0-9]+\\.(ogg|m4a)")) throw new FileNotFoundException();
        return new File(dossier(getContext()), n);
    }

    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri u) { return type(String.valueOf(u.getLastPathSegment())); }
    @Override public ParcelFileDescriptor openFile(Uri u, String mode) throws FileNotFoundException {
        ParcelFileDescriptor f = ParcelFileDescriptor.open(fichier(u), ParcelFileDescriptor.MODE_READ_ONLY);
        pris = true;
        return f;
    }
    @Override public Cursor query(Uri u, String[] colonnes, String s, String[] a, String tri) {
        String[] k = colonnes == null ? new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE} : colonnes;
        MatrixCursor c = new MatrixCursor(k);
        try {
            File f = fichier(u);
            Object[] l = new Object[k.length];
            for (int i = 0; i < k.length; i++) l[i] = OpenableColumns.DISPLAY_NAME.equals(k[i]) ? f.getName() : OpenableColumns.SIZE.equals(k[i]) ? (Object) f.length() : null;
            c.addRow(l);
        } catch (FileNotFoundException ignored) { }
        return c;
    }
    @Override public Uri insert(Uri u, ContentValues v) { return null; }
    @Override public int delete(Uri u, String s, String[] a) { return 0; }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { return 0; }
}
