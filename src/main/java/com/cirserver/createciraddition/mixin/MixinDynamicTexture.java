package com.cirserver.createciraddition.mixin;

import com.cirserver.createciraddition.CreateCIRAddition;
import com.mojang.blaze3d.platform.NativeImage;
import java.util.HashSet;
import java.util.Set;
import net.minecraft.client.renderer.texture.DynamicTexture;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DynamicTexture.class)
public abstract class MixinDynamicTexture {
    @Shadow private NativeImage pixels;
    @Unique private static final Set<String> cir$reported = new HashSet<>();

    // Check the argument on the creating thread, before either constructor path reads its size.
    @ModifyVariable(method = "<init>(Lcom/mojang/blaze3d/platform/NativeImage;)V",
        at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 1)
    private static NativeImage cir$validateImage(NativeImage image) {
        if (image != null) return image;
        Throwable origin = new Throwable("null DynamicTexture origin");
        StackTraceElement[] frames = origin.getStackTrace();
        String caller = "unknown";
        for (StackTraceElement frame : frames) {
            if (!frame.getClassName().equals(DynamicTexture.class.getName())) {
                caller = frame.toString();
                break;
            }
        }
        boolean report;
        synchronized (cir$reported) {
            report = cir$reported.size() < 64 && cir$reported.add(caller);
        }
        if (report) CreateCIRAddition.LOGGER.warn(
            "null DynamicTexture origin at {}. Using a transparent 1x1 image.", caller, origin);
        return new NativeImage(1, 1, true);
    }

    // close() clears pixels. A queued callback must not allocate a new GL id after disposal.
    @Inject(method = "lambda$new$0", at = @At("HEAD"), cancellable = true, require = 1)
    private void cir$skipDisposedUpload(CallbackInfo ci) {
        if (pixels == null) ci.cancel();
    }

    // Retain the 3.5.4 guards if the image disappears between the initial check and either read.
    @Redirect(method = "lambda$new$0",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/NativeImage;getWidth()I"),
        require = 1)
    private static int cir$safeWidth(NativeImage image) {
        return image == null ? 1 : image.getWidth();
    }

    @Redirect(method = "lambda$new$0",
        at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/NativeImage;getHeight()I"),
        require = 1)
    private static int cir$safeHeight(NativeImage image) {
        return image == null ? 1 : image.getHeight();
    }
}
