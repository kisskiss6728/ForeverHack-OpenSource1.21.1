package hoprc.asm.mixins;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import net.minecraft.util.hit.HitResult;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.world.ClientWorld;

@Environment(EnvType.CLIENT)
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientLeakFixMixin {

    @Shadow @Nullable public Entity targetedEntity;
    @Shadow @Nullable public HitResult crosshairTarget;

    @Inject(method = {"setWorld", "method_1584"}, at = @At("HEAD"))
    private void memoryLeakFix$resetTargetOnWorldChange(@Nullable ClientWorld world, CallbackInfo ci) {
        this.targetedEntity = null;
        this.crosshairTarget = null;
    }
}