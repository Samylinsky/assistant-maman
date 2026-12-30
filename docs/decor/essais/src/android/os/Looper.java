package android.os;
import java.util.concurrent.*;
public class Looper {
    static final class T implements Delayed { final Runnable r; final long a, n; static long N = 0; T(Runnable r, long ms) { this.r = r; a = System.nanoTime() + ms * 1000000L; synchronized (T.class) { n = N++; } } public long getDelay(TimeUnit u) { return u.convert(a - System.nanoTime(), TimeUnit.NANOSECONDS); } public int compareTo(Delayed o) { T t = (T) o; return a != t.a ? Long.compare(a, t.a) : Long.compare(n, t.n); } }
    final DelayQueue<T> file = new DelayQueue<>(); volatile boolean fini = false; public static volatile Throwable grave = null; static final Looper PRINCIPAL = new Looper(); static final ThreadLocal<Looper> MOI = new ThreadLocal<>();
    static { Thread t = new Thread(PRINCIPAL::tourner, "main-faux"); t.setDaemon(true); t.start(); }
    public static Looper getMainLooper() { return PRINCIPAL; } public static Looper myLooper() { return MOI.get(); }
    void tourner() { MOI.set(this); while (true) { T t; try { t = fini ? file.poll() : file.poll(50, TimeUnit.MILLISECONDS); } catch (InterruptedException e) { return; } if (t == null) { if (fini) return; continue; } try { t.r.run(); } catch (Throwable e) { grave = e; e.printStackTrace(); } } }
}
