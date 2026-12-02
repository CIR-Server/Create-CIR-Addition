package com.cirserver.createciraddition.compat;

import java.util.Map;
import java.util.function.Supplier;

/** Per-bridge immutable snapshots. Published state is independent of read-cache invalidation. */
public final class StockBridgeSnapshots<K> {
    private Object source;
    private Map<K, Long> cached;
    private Map<K, Long> published;

    public Map<K, Long> available(Object currentSource, Supplier<Map<K, Long>> reader) {
        if (cached == null || source != currentSource) {
            cached = Map.copyOf(reader.get());
            source = currentSource;
        }
        return cached;
    }

    /** Always resample on the upstream 20-tick poll, even if a summary identity is reused. */
    public boolean refresh(Object currentSource, Supplier<Map<K, Long>> reader) {
        Map<K, Long> next = Map.copyOf(reader.get());
        boolean changed = published == null || !published.equals(next);
        source = currentSource;
        cached = next;
        published = next;
        return changed;
    }

    public void invalidate() {
        cached = null;
        source = null;
    }

    public void clear() {
        invalidate();
        published = null;
    }
}
