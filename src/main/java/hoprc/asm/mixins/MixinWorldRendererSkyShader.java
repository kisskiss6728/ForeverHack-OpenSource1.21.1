package hoprc.asm.mixins;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.kissoo.Forever;
import dev.kissoo.mod.modules.impl.render.Ambience;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.WorldRenderer;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(WorldRenderer.class)
public abstract class MixinWorldRendererSkyShader {
    @Redirect(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/render/WorldRenderer;renderSky(Lorg/joml/Matrix4f;Lorg/joml/Matrix4f;FLnet/minecraft/client/render/Camera;ZLjava/lang/Runnable;)V"
            ),
            require = 0
    )
    private void skyShaderHook(
            WorldRenderer instance,
            Matrix4f viewMatrix,
            Matrix4f projectionMatrix,
            float tickDelta,
            Camera camera,
            boolean thickFog,
            Runnable runnable
    ) {
        if (Forever.SHADER != null && Ambience.INSTANCE != null && Ambience.INSTANCE.shouldRenderSkyShader()) {
            Forever.SHADER.applySky(() ->
                    instance.renderSky(viewMatrix, projectionMatrix, tickDelta, camera, thickFog, runnable)
            );
            RenderSystem.disableDepthTest();
            RenderSystem.clear(GL11.GL_DEPTH_BUFFER_BIT, MinecraftClient.IS_SYSTEM_MAC);
            RenderSystem.enableDepthTest();
            return;
        }
        instance.renderSky(viewMatrix, projectionMatrix, tickDelta, camera, thickFog, runnable);
    }
}
