package fr.audit;
import android.content.*; import android.net.Uri; import android.provider.ContactsContract.*; import java.util.*;
public class Commandes extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        String a = String.valueOf(i.getAction());
        if (a.endsWith("MICRO")) { FauxMicro.file.add(i); J.log("BANC phrase en attente"); }
        else if (a.endsWith("VOIX")) { FauxVoix.arabe = i.getBooleanExtra("arabe", true); J.log("BANC voix arabe " + FauxVoix.arabe); }
        else if (a.endsWith("VIDER")) FauxMicro.file.clear();
        else if (a.endsWith("CONTACTS")) { final PendingResult p = goAsync(); final int nb = i.getIntExtra("nombre", 0); new Thread(() -> { try { contacts(c, nb); } catch (Exception e) { J.log("BANC contacts ERREUR " + e); } p.finish(); }).start(); }
    }
    // Numéros réservés à la fiction par l'ARCEP (06 39 98 xx xx) : ils n'appartiennent à personne
    private void contacts(Context c, int nb) throws Exception {
        ArrayList<ContentProviderOperation> o = new ArrayList<>();
        if (nb > 0) { for (int k = 0; k < nb; k++) { un(o, "Personne Numero" + k, "06399" + String.format(Locale.ROOT, "%05d", 80000 + k % 10000), k % 3 == 0); if (o.size() > 350) { c.getContentResolver().applyBatch("com.android.contacts", o); o.clear(); } } }
        else {
            un(o, "Samia Test", "06 39 98 00 01", true); un(o, "Nadia Test", "0639980002", false);
            un(o, "Farid Alpha", "0639980003", true); un(o, "Farid Beta", "0639980004", true);
            un(o, "Leila", "0639980005", true); separer(o); un(o, "Leila", "0639980006", true); separer(o);
            un(o, "محمد", "0639980007", true); un(o, "عائشة", "0639980014", true);
            un(o, "Yasmina Sanstel", null, true); un(o, "Omar 😀", "0639980010", true); un(o, "Zoé-Anaïs", "+33 6 39 98 00 11", true); un(o, "Hocine Cousin", "0639980020", true); un(o, "Hocine Voisin", "0639980021", false);
        }
        if (!o.isEmpty()) c.getContentResolver().applyBatch("com.android.contacts", o);
        J.log("BANC contacts prets");
    }
    private void separer(ArrayList<ContentProviderOperation> o) { }
    private void un(ArrayList<ContentProviderOperation> o, String nom, String tel, boolean wa) {
        int r = o.size();
        o.add(ContentProviderOperation.newInsert(RawContacts.CONTENT_URI).withValue(RawContacts.ACCOUNT_TYPE, null).withValue(RawContacts.ACCOUNT_NAME, null)
                .withValue(RawContacts.AGGREGATION_MODE, RawContacts.AGGREGATION_MODE_DISABLED).build());
        o.add(ligne(r, CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE).withValue(CommonDataKinds.StructuredName.DISPLAY_NAME, nom).build());
        if (tel != null) o.add(ligne(r, CommonDataKinds.Phone.CONTENT_ITEM_TYPE).withValue(CommonDataKinds.Phone.NUMBER, tel).withValue(CommonDataKinds.Phone.TYPE, CommonDataKinds.Phone.TYPE_MOBILE).build());
        if (wa) {
            String d = tel == null ? "0639980008" : tel.replaceAll("[^0-9]", ""); String jid = (d.startsWith("33") ? d : "33" + d.substring(1)) + "@s.whatsapp.net";
            for (String m : new String[]{"voip", "video"}) o.add(ligne(r, "vnd.android.cursor.item/vnd.com.whatsapp." + m + ".call").withValue("data1", jid).withValue("data2", "WhatsApp").withValue("data3", "Appel " + jid.split("@")[0]).build());
        }
    }
    private ContentProviderOperation.Builder ligne(int r, String m) { return ContentProviderOperation.newInsert(Data.CONTENT_URI).withValueBackReference(Data.RAW_CONTACT_ID, r).withValue(Data.MIMETYPE, m); }
}
