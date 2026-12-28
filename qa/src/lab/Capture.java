package lab.mixin; import lab.Lab;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.Screenshot;
import java.nio.file.Path;
@Mixin(GameRenderer.class)
class Capture {
 @Inject(method="render",at=@At("TAIL"))
 private void capture(CallbackInfo ci){
    lab.Recorder.run((GameRenderer)(Object)this);
    if(Lab.snap){
        Lab.snap=false;
        Screenshot.takeScreenshot(((GameRenderer)(Object)this).mainRenderTarget(), image->{
            try(image){image.writeToFile(Path.of("snap.png"));}catch(Exception e){throw new RuntimeException(e);}
        });
    }
 }
}
