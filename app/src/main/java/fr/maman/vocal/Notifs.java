package fr.maman.vocal;

import android.service.notification.NotificationListenerService;

/**
 * Service vide : il sert seulement à obtenir l'« accès aux notifications »,
 * qui permet de commander le lecteur de Yaqin (sourate suivante / précédente, pause).
 */
public class Notifs extends NotificationListenerService { }
