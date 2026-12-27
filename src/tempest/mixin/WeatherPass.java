package tempest.mixin;

import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import tempest.WeatherView;

@Mixin(GameRenderer.class)
abstract class WeatherPass {
    @Inject(method="renderLevel",at=@At(value="INVOKE",target="Lnet/minecraft/client/renderer/GameRenderer;render3dHud(Lnet/minecraft/client/renderer/state/level/CameraRenderState;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;Lnet/minecraft/client/renderer/state/OptionsRenderState;Z)V"))
    private void tempest$weather(CallbackInfo ci){
        GameRenderer renderer=(GameRenderer)(Object)this;
        WeatherView.draw(renderer.mainRenderTarget(),renderer.gameRenderState().levelRenderState);
    }
}
