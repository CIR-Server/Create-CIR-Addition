package com.cirserver.createciraddition.mixin.worldgen;

import com.cirserver.createciraddition.config.CirConfig;
import com.cirserver.createciraddition.worldgen.BlankSections;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import net.minecraft.core.Registry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ChunkMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.levelgen.blending.BlendingData;
import net.minecraft.world.ticks.ProtoChunkTicks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = ChunkMap.class, remap = false)
abstract class BlankChunkMixin {
    @Unique private volatile BlankSections cir$blank;

    // Reuse the existing continuation. Never enqueue work, wait on a future, or process saved NBT here.
    @WrapOperation(method = "scheduleChunkLoad", at = @At(value = "INVOKE",
        target = "Ljava/util/concurrent/CompletableFuture;thenApply(Ljava/util/function/Function;)Ljava/util/concurrent/CompletableFuture;"))
    private CompletableFuture<Optional<CompoundTag>> cir$prepare(CompletableFuture<Optional<CompoundTag>> read,
            Function<Optional<CompoundTag>, Optional<CompoundTag>> validate, Operation<CompletableFuture<Optional<CompoundTag>>> original) {
        BlankSections blank = cir$blank;
        if (blank != null && CirConfig.SPEC.isLoaded() && CirConfig.PREPARE_CHUNK_SECTIONS.get()) {
            validate = validate.andThen(blank);
        }
        return original.call(read, validate);
    }

    @WrapOperation(method = "createEmptyChunk", at = @At(value = "NEW",
        target = "net/minecraft/world/level/chunk/ProtoChunk"))
    private ProtoChunk cir$empty(ChunkPos pos, UpgradeData upgrade, LevelHeightAccessor height,
            Registry<Biome> registry, BlendingData blending, Operation<ProtoChunk> original) {
        if (height instanceof ServerLevel level && CirConfig.SPEC.isLoaded() && CirConfig.PREPARE_CHUNK_SECTIONS.get()) {
            int count = height.getSectionsCount();
            BlankSections blank = cir$blank;
            if (blank == null || !blank.compatible(registry, count)) {
                cir$blank = new BlankSections(level.getServer(), registry, count);
            } else {
                var prepared = blank.take();
                if (prepared != null) {
                    return new ProtoChunk(pos, upgrade, prepared, new ProtoChunkTicks<>(), new ProtoChunkTicks<>(),
                        height, registry, blending);
                }
            }
        } else {
            cir$blank = null;
        }
        return original.call(pos, upgrade, height, registry, blending);
    }
}
