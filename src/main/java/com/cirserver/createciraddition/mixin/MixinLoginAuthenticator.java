package com.cirserver.createciraddition.mixin;

import com.cirserver.createciraddition.auth.SessionVerification;
import com.cirserver.createciraddition.config.CirConfig;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.authlib.exceptions.AuthenticationUnavailableException;
import com.mojang.authlib.minecraft.MinecraftSessionService;
import com.mojang.authlib.yggdrasil.ProfileResult;
import java.net.InetAddress;
import net.minecraft.server.network.ServerLoginPacketListenerImpl;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Server-only. Keep the original verifier, arguments and vanilla failure handling. */
@Mixin(targets = "net.minecraft.server.network.ServerLoginPacketListenerImpl$1", remap = false)
public abstract class MixinLoginAuthenticator {
    @Shadow @Final private ServerLoginPacketListenerImpl this$0;

    @WrapOperation(
        method = "run()V",
        at = @At(value = "INVOKE", target = "Lcom/mojang/authlib/minecraft/MinecraftSessionService;hasJoinedServer(Ljava/lang/String;Ljava/lang/String;Ljava/net/InetAddress;)Lcom/mojang/authlib/yggdrasil/ProfileResult;"),
        require = 1, allow = 1
    )
    private ProfileResult cir$verifySession(MinecraftSessionService service, String name, String digest,
            InetAddress address, Operation<ProfileResult> original) throws AuthenticationUnavailableException {
        if (!CirConfig.SPEC.isLoaded() || !CirConfig.AUTH_RETRY_ENABLED.get()) {
            return original.call(service, name, digest, address);
        }
        var policy = new SessionVerification.Policy(CirConfig.AUTH_TIMEOUT_MS.get(),
                CirConfig.AUTH_RETRIES.get(), CirConfig.AUTH_BACKOFF_MS.get());
        return SessionVerification.verify(policy, this$0::isAcceptingMessages,
                () -> original.call(service, name, digest, address));
    }
}
