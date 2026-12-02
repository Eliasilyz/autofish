package id.my.farelhanafi.autofish.mixin;

import id.my.farelhanafi.autofish.AutoFishManager;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.function.BooleanSupplier;

@Mixin(MinecraftServer.class)
public abstract class MinecraftServerMixin {
    @Inject(method = "tickServer", at = @At("TAIL"))
    private void autofish$tick(BooleanSupplier hasTimeLeft, CallbackInfo ci) {
        AutoFishManager.tick((MinecraftServer) (Object) this);
    }
}
