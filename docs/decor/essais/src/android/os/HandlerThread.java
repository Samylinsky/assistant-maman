package android.os;
public class HandlerThread extends Thread { final Looper l = new Looper(); public HandlerThread(String n) { super(n); setDaemon(true); } @Override public void run() { l.tourner(); } public Looper getLooper() { return l; } public boolean quitSafely() { l.fini = true; return true; } }
