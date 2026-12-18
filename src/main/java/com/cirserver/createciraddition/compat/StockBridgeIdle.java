package com.cirserver.createciraddition.compat;

import com.simibubi.create.content.logistics.packager.InventorySummary;
import com.simibubi.create.content.logistics.packager.PackagerBlockEntity;
import com.simibubi.create.content.logistics.packagerLink.LogisticallyLinkedBehaviour;
import com.simibubi.create.content.logistics.packagerLink.PackagerLinkBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.inventory.VersionedInventoryWrapper;
import com.tom.stockbridge.ae.AbstractAEStockBridgeBlockEntity;
import java.util.Collection;
import java.util.UUID;

/** Only retain scalar revisions. No strong references to grids, levels, links or handlers. */
public final class StockBridgeIdle {
    public interface Owner {
        InventorySummary cir$unchangedStock(Collection<LogisticallyLinkedBehaviour> links);
    }

    private UUID frequency;
    private int[] stamps = new int[0];
    private boolean sleeping;

    public void wake() {
        frequency = null;
        sleeping = false;
    }

    public boolean sleeping() { return sleeping; }

    // Called with the link collection already obtained by Stock Bridge's normal 20-tick poll.
    public boolean unchanged(AbstractAEStockBridgeBlockEntity bridge, Collection<LogisticallyLinkedBehaviour> links) {
        var freq = bridge.behaviour.freqId;
        boolean same = freq.equals(frequency) && stamps.length == links.size() * 3;
        if (stamps.length != links.size() * 3) stamps = new int[links.size() * 3];
        int index = 0;
        for (var link : links) {
            int id = -1;
            int version = 0;
            if (link != bridge.behaviour) {
                // Unknown links, other ME networks and non-versioned inventories need native polling.
                if (link.getClass() != LogisticallyLinkedBehaviour.class
                        || !(link.blockEntity instanceof PackagerLinkBlockEntity station)
                        || station.getClass() != PackagerLinkBlockEntity.class) {
                    wake();
                    return false;
                }
                var packager = station.getPackager();
                if (packager == null || packager.getClass() != PackagerBlockEntity.class
                        || !(packager.targetInventory.getInventory() instanceof VersionedInventoryWrapper inv)
                        || inv.getClass() != VersionedInventoryWrapper.class) {
                    wake();
                    return false;
                }
                id = inv.getId();
                version = inv.getVersion();
            }
            if (same && (stamps[index] != link.linkId || stamps[index + 1] != id
                    || stamps[index + 2] != version)) same = false;
            stamps[index++] = link.linkId;
            stamps[index++] = id;
            stamps[index++] = version;
        }
        frequency = freq;
        sleeping = same;
        return same;
    }
}
