package com.cirserver.createciraddition.mixin;

import com.cirserver.createciraddition.config.CirConfig;
import com.cirserver.createciraddition.config.ModuleManager;
import com.simibubi.create.content.contraptions.MountedStorageManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

@Mixin(value = MountedStorageManager.class, remap = false)
abstract class MixinMountedStorageManager {
    // Create schedules the next cooldown only AFTER it sent a dirty snapshot.
    // Rewriting the counter at tick entry would lock it in a cooldown forever.
    @ModifyConstant(method = "tick", constant = @Constant(intValue = 8), require = 0)
    private int cir$cooldownAfterSync(int original) {
        return ModuleManager.isEnabled("create") ? CirConfig.MOUNTED_STORAGE_SYNC_COOLDOWN.get() : original;
    }
}
