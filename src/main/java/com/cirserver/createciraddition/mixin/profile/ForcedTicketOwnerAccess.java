package com.cirserver.createciraddition.mixin.profile;

import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(targets = "net.neoforged.neoforge.common.world.chunk.ForcedChunkManager$TicketOwner", remap = false)
public interface ForcedTicketOwnerAccess {
    @Accessor("id")
    ResourceLocation cir$controllerId();

    @Accessor("owner")
    Comparable<?> cir$ticketOwner();
}
