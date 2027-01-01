package fr.maman.vocal;

import android.app.Notification;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.Cursor;
import android.net.Uri;
import android.os.SystemClock;
import android.provider.ContactsContract;
import android.service.notification.StatusBarNotification;
import android.telephony.TelephonyManager;

/**
 * Qui appelle, ou qui on appelle : le nom tel qu'il est écrit dans le répertoire (Samy, 1er janvier 2027). Jamais deviné : sans nom sûr, on montre le numéro, ou rien.
 * Tout reste dans le téléphone : ni Google, ni le journal ne reçoivent ce nom.
 */
final class QuiAppelle {
    private QuiAppelle() { }

    private static final long OUBLI_MS = 2500;              // entre la sonnerie et l'appel décroché, l'état passe parfois par « rien »
    private static String courant = null, numero = null, nomDuNumero = null, demande = null;
    private static long demandeA = 0, rienA = 0, luA = 0;
    private static int avant = AppelVue.RIEN;
    private static long debutA = 0;                         // le début de cet appel, pour le journal
    private static int appelNo = 0;
    private static String surEcran = null;                  // lu sur l'écran d'appel, à part : une autre application peut être lente à répondre
    private static boolean lit = false;
    private static final java.util.concurrent.ExecutorService lecteur = java.util.concurrent.Executors.newSingleThreadExecutor();
    private static BroadcastReceiver recepteur = null;

    /** Le nom de l'appel en ce moment est déjà trouvé. */
    static boolean connu() { return courant != null && avant != AppelVue.RIEN; }
    private static void autreAppel() { courant = null; surEcran = null; appelNo++; luA = 0; debutA = SystemClock.uptimeMillis(); }
    static boolean telephone(String p) { return p.contains("incallui") || p.contains("dialer") || p.contains("telecom"); }

    /** Nour lance un appel vers cette personne : son nom est déjà connu. */
    static void onAppelle(String nom) { demande = propre(nom); demandeA = SystemClock.uptimeMillis(); courant = null; numero = nomDuNumero = null; luA = 0; }

    /** Le téléphone dit quel numéro appelle (ou est appelé). Il faut l'accès au journal d'appels. */
    static void ecouter(Context c) {
        if (recepteur != null) return;
        recepteur = new BroadcastReceiver() {
            @SuppressWarnings("deprecation")
            @Override public void onReceive(Context x, Intent i) {
                String e = i.getStringExtra(TelephonyManager.EXTRA_STATE), n = i.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER);
                if (TelephonyManager.EXTRA_STATE_IDLE.equals(e)) { numero = nomDuNumero = null; return; }
                if (n != null && !n.isEmpty() && !n.equals(numero)) {          // Android l'envoie deux fois, dont une sans le numéro
                    numero = n;
                    nomDuNumero = repertoire(x, n);
                    luA = 0;
                }
                AppuiWhatsApp.appelArrive();
            }
        };
        IntentFilter f = new IntentFilter(TelephonyManager.ACTION_PHONE_STATE_CHANGED);
        try {
            if (android.os.Build.VERSION.SDK_INT >= 33) c.registerReceiver(recepteur, f, Context.RECEIVER_EXPORTED);
            else c.registerReceiver(recepteur, f);
        } catch (Exception e) { recepteur = null; }
    }
    static void arreter(Context c) {
        if (recepteur != null) try { c.unregisterReceiver(recepteur); } catch (Exception ignored) { }
        recepteur = null;
    }

    /** Le nom à montrer en ce moment, ou null. etat : AppelVue.SONNE, APPEL ou RIEN. */
    static String nom(AppuiWhatsApp s, int etat) {
        long now = SystemClock.uptimeMillis();
        if (etat == AppelVue.RIEN) {
            if (rienA == 0) rienA = now;
            if (now - rienA > OUBLI_MS) { courant = null; surEcran = null; if (now - demandeA > 30_000) demande = null; }
            avant = etat;
            return null;
        }
        if (rienA != 0 && now - rienA > OUBLI_MS || debutA == 0) autreAppel();
        rienA = 0;
        if (etat == AppelVue.SONNE) {
            demande = null;                                 // c'est l'autre qui appelle
            if (avant != AppelVue.SONNE) autreAppel();      // une sonnerie qui commence : jamais le nom d'avant
        }
        if (etat != avant) luA = 0;
        avant = etat;
        if (luA != 0 && now - luA < (courant == null ? 100 : 2000)) return courant;
        luA = now;
        String n = chercher(s);
        if (n != null) { if (courant == null) Journal.note(s, "appel : nom trouvé en " + (now - debutA) + " ms (" + source + ")"); courant = n; }
        return courant;
    }

    private static String source = "";                     // pour le journal : d'où vient le nom, jamais le nom
    private static String chercher(AppuiWhatsApp s) {
        source = "demandé à Nour";
        if (demande != null) return demande;
        source = "notification WhatsApp";
        if (Notifs.whatsapp() != Notifs.RIEN) { String n = notification(s, true); if (n != null) return n; }
        source = "numéro et répertoire";
        if (nomDuNumero != null) return nomDuNumero;
        source = "notification du téléphone";
        String n = notification(s, false);
        if (n != null) return n;
        source = "écran d'appel";
        if (surEcran != null) return surEcran;
        lireEcran(s);
        source = "numéro seul";
        return numero == null ? null : joli(numero);
    }

    private static void lireEcran(final AppuiWhatsApp s) {
        if (lit) return;
        lit = true;
        final int no = appelNo;
        lecteur.execute(() -> {
            final String n = s.nomSurEcranAppel();
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                lit = false;
                if (n == null || no != appelNo || avant == AppelVue.RIEN) return;
                surEcran = n;
                luA = 0;
                AppuiWhatsApp.appelArrive();
            });
        });
    }

    /** Le nom dans la notification de l'appel : Android le range à part (« callPerson ») ; sinon, son titre. */
    @SuppressWarnings("deprecation")
    private static String notification(Context c, boolean whatsapp) {
        for (StatusBarNotification s : Notifs.actives()) {
            if (s == null) continue;
            String p = s.getPackageName();
            Notification x = s.getNotification();
            if (x == null || x.extras == null || p.startsWith("com.whatsapp") != whatsapp) continue;
            if (whatsapp ? !Notifs.appel(s) : !telephone(p)) continue;
            if (!whatsapp && !s.isOngoing()) continue;                       // « appel manqué » n'est pas un appel
            try {
                if (android.os.Build.VERSION.SDK_INT >= 28) {
                    Object q = x.extras.getParcelable("android.callPerson");
                    if (q instanceof android.app.Person) { String n = propre(((android.app.Person) q).getName()); if (n != null) return n; }
                }
            } catch (Exception ignored) { }
            String n = propre(x.extras.getCharSequence(Notification.EXTRA_TITLE));
            if (n != null) return n;
        }
        return null;
    }

    private static String repertoire(Context c, String n) {
        try (Cursor q = c.getContentResolver().query(Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(n)), new String[]{ContactsContract.PhoneLookup.DISPLAY_NAME}, null, null, null)) {
            return q != null && q.moveToFirst() ? propre(q.getString(0)) : null;
        } catch (Exception e) { return null; }
    }

    private static final java.util.regex.Pattern PAS_UN_NOM = java.util.regex.Pattern.compile(
            "(whatsapp|telephone|phone|appel|appels|call|appelle|appel (vocal|video|entrant|sortant|en cours|whatsapp|audio|en attente).*|(incoming|outgoing|ongoing|voice|video) .*call.*|en cours.*|ca sonne.*|sonnerie.*|numerotation.*|connexion.*|reconnexion.*|haut parleur.*|\\d{1,2} \\d{2}( \\d{2})?)");
    /** Le texte tel quel, ou null si c'est un mot de l'application (« Appel entrant », « 02:13 »). */
    static String propre(CharSequence t) {
        if (t == null) return null;
        String s = t.toString().replaceAll("[\\u200B-\\u200F\\u202A-\\u202E\\u2066-\\u2069\\n\\r]", "").trim();
        if (s.isEmpty() || s.length() > 60) return null;
        String n = MainActivity.norm(s).trim();
        if (PAS_UN_NOM.matcher(n).matches() || s.matches("\\d{1,2}:\\d{2}(:\\d{2})?")) return null;
        return s.matches("\\+?[\\d ().-]{6,}") ? joli(s) : s;
    }

    /** L'écran d'appel de WhatsApp (« …VoipActivityV2 »), pas ses discussions. */
    static boolean ecranAppel(CharSequence classe) { String c = classe == null ? "" : classe.toString().toLowerCase(java.util.Locale.ROOT); return c.contains("voip") || c.contains(".calling") || c.contains("incomingcall"); }

    /** La case du nom, sur l'écran d'appel de WhatsApp ou de Samsung. */
    static boolean caseDuNom(String id) {
        if (id == null) return false;
        String n = id.substring(id.indexOf('/') + 1).toLowerCase(java.util.Locale.ROOT);
        return n.equals("name") || n.equals("title") || n.contains("contact_name") || n.contains("contactname") || n.contains("caller_name") || n.contains("callername") || n.contains("participant_name") || n.contains("peer_name");
    }

    /** « +33612345678 » → « 06 12 34 56 78 ». Un numéro d'un autre pays reste comme il est. */
    static String joli(String n) {
        String c = n.replaceAll("[^0-9+]", "");
        if (c.startsWith("+33") && c.length() == 12) c = "0" + c.substring(3);
        else if (c.startsWith("0033") && c.length() == 13) c = "0" + c.substring(4);
        return c.matches("0\\d{9}") ? c.replaceAll("(\\d{2})(?=\\d)", "$1 ") : n.trim();
    }
}
