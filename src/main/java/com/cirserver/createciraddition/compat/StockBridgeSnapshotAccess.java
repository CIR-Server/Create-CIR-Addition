package com.cirserver.createciraddition.compat;

import appeng.api.stacks.KeyCounter;

/** Implemented only on the optional Stock Bridge target by its gated mixin. */
public interface StockBridgeSnapshotAccess {
    boolean cir$stockBridgeOptimizationEnabled();
    void cir$copyStockBridgeSnapshot(KeyCounter out);
    void cir$invalidateStockBridgeSnapshot();
}
