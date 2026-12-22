package com.cirserver.createciraddition.worldgen;

/** One sample every ten ticks, scoped to one dimension. The normal vanilla limit is four. */
public final class TerrainPressure {
    public static final int NORMAL = 4;
    private int limit = NORMAL;
    private int overloaded;
    private int recovered;
    private boolean lastFast;

    public interface Admission {
        void cir$playerAdmission(int limit);
    }

    public int sample(int newChunks, float tickMs, float budgetMs, boolean allFast) {
        if (newChunks < 8 || !(budgetMs > 0) || !Float.isFinite(tickMs)) {
            overloaded = recovered = 0;
            lastFast = false;
            return limit = NORMAL;
        }
        if (tickMs >= budgetMs) {
            recovered = 0;
            if (overloaded < 2) overloaded++;
            if (overloaded == 2) {
                limit = (allFast && lastFast) || tickMs >= budgetMs * 1.35f ? 2 : 3;
            }
        } else {
            overloaded = 0;
            if (tickMs < budgetMs * 0.85f) {
                if (recovered < 2) recovered++;
                if (recovered == 2) limit = NORMAL;
            } else {
                recovered = 0;
            }
            if (!allFast && limit == 2) limit = 3;
        }
        lastFast = allFast;
        return limit;
    }
}
