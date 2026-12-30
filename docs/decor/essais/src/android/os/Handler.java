package android.os;
public class Handler { final Looper l; public Handler(Looper l) { this.l = l; } public boolean post(Runnable r) { return postDelayed(r, 0); } public boolean postDelayed(Runnable r, long ms) { if (l.fini) return false; l.file.add(new Looper.T(r, ms)); return true; } }
