package com.cirserver.createciraddition.mixin;

import com.cirserver.createciraddition.compat.FunnelScan;
import com.simibubi.create.content.logistics.funnel.FunnelBlockEntity;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(value = FunnelBlockEntity.class, remap = false)
public abstract class MixinFunnelBlockEntity implements FunnelScan.Fixed {
    @Override
    public boolean cir$fixedFunnel() {
        var funnel = (FunnelBlockEntity) (Object) this;
        if (funnel.isRemoved() || funnel.isVirtual() || funnel.isChunkUnloaded()
                || !(funnel.getLevel() instanceof ServerLevel server) || !server.getServer().isSameThread()) return false;
        var pos = funnel.getBlockPos();
        var chunk = server.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk != null && chunk.getBlockEntities().get(pos) == funnel;
    }
}
