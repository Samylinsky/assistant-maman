package android.os;
public class SystemClock { public static volatile long plus = 0; public static long elapsedRealtime() { return System.nanoTime() / 1000000 + plus; } public static long uptimeMillis() { return elapsedRealtime(); } }
