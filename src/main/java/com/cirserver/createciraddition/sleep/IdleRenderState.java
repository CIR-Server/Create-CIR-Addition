package com.cirserver.createciraddition.sleep;

/** One hint per connection. The clock is monotonic and independent of server TPS. */
public final class IdleRenderState {
    private long belowSince = -1;
    private boolean prompted;

    public boolean sample(long millis, int fps, boolean enabled) {
        if (enabled || fps >= 60 || fps <= 0 || prompted) {
            belowSince = -1;
            return false;
        }
        if (belowSince < 0) belowSince = millis;
        if (millis - belowSince <= 5000) return false;
        prompted = true;
        return true;
    }

    public static boolean far(int x, int z, int playerX, int playerZ) {
        return Math.max(Math.abs(x - playerX), Math.abs(z - playerZ)) > 3;
    }
}
