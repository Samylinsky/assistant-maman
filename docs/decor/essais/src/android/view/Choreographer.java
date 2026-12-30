package android.view;
import android.os.*;
/** L'écran bat 60 fois par seconde. */
public class Choreographer { public interface FrameCallback { void doFrame(long ns); } static final ThreadLocal<Choreographer> MOI = ThreadLocal.withInitial(Choreographer::new); final Handler h = new Handler(Looper.myLooper()); public static volatile double vite = 1; static final long T0 = System.nanoTime(); static double faux = 0; static long reel = T0;
    public static Choreographer getInstance() { return MOI.get(); }
    static synchronized long maintenant() { long n = System.nanoTime(); faux += (n - reel) * vite; reel = n; return T0 + (long) faux; }
    public void postFrameCallback(FrameCallback c) { h.postDelayed(() -> c.doFrame(maintenant()), 2); } }
