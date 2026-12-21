package com.cirserver.createciraddition.mixin;

import com.cirserver.createciraddition.config.CirConfig;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.simibubi.create.content.redstone.link.LinkBehaviour;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import net.minecraft.server.level.ServerLevel;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(value = LinkBehaviour.class, remap = false)
abstract class MixinLinkBehaviour {
    @Unique private long cir$aliveTick = Long.MIN_VALUE;
    @Unique private ServerLevel cir$aliveWorld;

    @WrapMethod(method = "isAlive", require = 1)
    private boolean cir$checkLink(Operation<Boolean> original) {
        SmartBlockEntity owner = ((LinkBehaviour) (Object) this).blockEntity;
        if (!CirConfig.isRedstoneLinkOptimizationEnabled() || !(owner.getLevel() instanceof ServerLevel world)
                || owner.isVirtual()) return original.call();
        // A link can be broken or unloaded between two changes in one tick.
        if (owner.isRemoved() || owner.isChunkUnloaded()) {
            cir$aliveWorld = null;
            return false;
        }
        long tick = world.getGameTime();
        if (cir$aliveWorld == world && cir$aliveTick == tick) return true;
        boolean alive = original.call();
        cir$aliveWorld = alive ? world : null;
        cir$aliveTick = tick;
        return alive;
    }
}
