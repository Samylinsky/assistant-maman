// Un vrai doigt : écrit dans l'écran tactile du téléphone simulé, comme le matériel (« input swipe » ne passe pas par le même chemin dans Android).
// doigt /dev/input/eventN maxX maxY largeur hauteur  < lignes « attente_ms doigt posé x y »
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <fcntl.h>
#include <unistd.h>
#include <time.h>
#include <linux/input.h>
static int fd;
static void ev(int t, int c, int v) { struct input_event e; memset(&e, 0, sizeof e); e.type = t; e.code = c; e.value = v; if (write(fd, &e, sizeof e) != sizeof e) perror("ecrire"); }
static double heure(void) { struct timespec t; clock_gettime(CLOCK_MONOTONIC, &t); return t.tv_sec * 1000.0 + t.tv_nsec / 1e6; }
int main(int n, char **a) {
    if (n < 6 || (fd = open(a[1], O_RDWR)) < 0) { perror("ouvrir"); return 1; }
    double mx = atof(a[2]), my = atof(a[3]), l = atof(a[4]), h = atof(a[5]), t0 = heure(), t = 0, w, x, y; int s, b, pose[10] = {0}, id = (int) (heure()) & 0x3fff, k;
    while (scanf("%lf %d %d %lf %lf", &w, &s, &b, &x, &y) == 5) {
        t += w; double r = t0 + t - heure(); if (r > 0) usleep((useconds_t) (r * 1000));
        ev(EV_ABS, ABS_MT_SLOT, s);
        if (b) { if (!pose[s]) { ev(EV_ABS, ABS_MT_TRACKING_ID, ++id); pose[s] = 1; } ev(EV_ABS, ABS_MT_POSITION_X, (int) (x / l * mx)); ev(EV_ABS, ABS_MT_POSITION_Y, (int) (y / h * my)); ev(EV_ABS, ABS_MT_PRESSURE, 0x400); }
        else { ev(EV_ABS, ABS_MT_PRESSURE, 0); ev(EV_ABS, ABS_MT_TRACKING_ID, -1); pose[s] = 0; }
        int un = 0; for (k = 0; k < 10; k++) un |= pose[k];
        ev(EV_KEY, BTN_TOUCH, un); ev(EV_SYN, SYN_REPORT, 0);
    }
    return 0;
}
