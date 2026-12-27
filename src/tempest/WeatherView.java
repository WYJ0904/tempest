package tempest;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.client.networking.v1.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.state.level.LevelRenderState;
import net.minecraft.core.particles.*;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import com.mojang.blaze3d.pipeline.*;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.pipeline.*;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.textures.*;
import org.joml.Matrix4f;
import java.util.Random;

public final class WeatherView implements ClientModInitializer {
    private static final Random rng=new Random();
    private static volatile Storm storm;
    private static volatile int age;
    private static volatile boolean sheltered,reduceFlash;
    private static RenderPipeline volume,resolve;
    private static TextureTarget sky,scene;
    private static MappableRingBuffer frame;
    private static boolean failed;

    public void onInitializeClient(){
        ClientPlayNetworking.registerGlobalReceiver(Storm.TYPE,(s,context)->{
            if(s.kind()<1 || s.kind()>4){storm=null;return;}
            if(s.duration()<200||s.duration()>36000||s.age()<0||s.age()>=s.duration()||
                    s.quality()<1||s.quality()>3||s.strength()<10||s.strength()>100||
                    s.radius()<12||s.radius()>128||s.rise()<2||s.rise()>32||
                    !Double.isFinite(s.x()+s.y()+s.z())||!Float.isFinite(s.heat()))return;
            if(storm==null||s.age()==0||Math.abs(age-s.age())>4)age=s.age();
            storm=s;
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler,client)->storm=null);
        ClientTickEvents.END_CLIENT_TICK.register(WeatherView::tick);
        ClientLifecycleEvents.CLIENT_STOPPING.register(mc->release());
    }

    private static void tick(Minecraft mc){
        var s=storm;
        var l=mc.level;
        if(s==null || l==null || mc.player==null || mc.isPaused())return;
        if(++age>=s.duration()){storm=null;return;}
        if(l.dimension()!=Level.OVERWORLD)return;
        var p=mc.player;
        sheltered=!l.canSeeSky(p.blockPosition().above());
        reduceFlash=mc.options.hideLightningFlash().get();
        double t=age*.05,x=s.x()+s.driftX(t),z=s.z()+s.driftZ(t);
        if(Math.hypot(p.getX()-x,p.getZ()-z)>220)return;
        if(s.kind()==2 && age>84 && age%84==16)
            l.playLocalSound(x,s.y()+35,z,SoundEvents.LIGHTNING_BOLT_THUNDER,SoundSource.WEATHER,10f,.84f,false);
        if(sheltered)return;
        if(age%26==0 && s.kind()==2)
            l.playLocalSound(p.getX(),p.getY(),p.getZ(),SoundEvents.WEATHER_RAIN,SoundSource.WEATHER,.55f,.85f,false);
        if(age%38==0 && (s.kind()==1||s.kind()==3))
            l.playLocalSound(p.getX(),p.getY(),p.getZ(),SoundEvents.WEATHER_RAIN_ABOVE,SoundSource.WEATHER,.4f,.54f,false);
        for(int i=0;i<s.quality()*3*s.strength()/100.+1;i++){
            double a=rng.nextDouble()*6.283,d=rng.nextDouble();
            if(s.kind()==1){
                double r=5+d*13,h=rng.nextDouble()*14;
                l.addParticle(i%3==0?ParticleTypes.CLOUD:new BlockParticleOption(ParticleTypes.BLOCK,Blocks.DIRT.defaultBlockState()),
                    true,false,x+r*Math.cos(a),s.y()+h,z+r*Math.sin(a),.9*Math.sin(a),.34,-.9*Math.cos(a));
            }else if(s.kind()==3){
                l.addParticle(ParticleTypes.DUST_PLUME,p.getX()-12+d*20,p.getY()+Math.sin(a)*4,p.getZ()+Math.cos(a)*12,.7,.02,.18);
            }else if(s.kind()==2){
                l.addParticle(ParticleTypes.RAIN,p.getX()+Math.sin(a)*10,p.getY()+6*d,p.getZ()+Math.cos(a)*10,.25,-.65,.08);
            }
        }
    }
    private static RenderPipeline pipeline(String name,boolean composite){
        var layout=BindGroupLayout.builder()
            .withUniform("Depth",UniformType.COMBINED_IMAGE_SAMPLER)
            .withUniform("Atmosphere",UniformType.UNIFORM_BUFFER);
        if(composite)layout.withUniform("Scene",UniformType.COMBINED_IMAGE_SAMPLER)
                           .withUniform("Cloud",UniformType.COMBINED_IMAGE_SAMPLER);
        var id=Identifier.fromNamespaceAndPath("tempest","core/"+name);
        return RenderPipeline.builder().withLocation(id)
            .withVertexShader("core/screentriangle").withFragmentShader(id)
            .withPrimitiveTopology(PrimitiveTopology.TRIANGLES).withCull(false)
            .withBindGroupLayout(layout.build()).withColorTargetState(ColorTargetState.DEFAULT).build();
    }
    static void release(){
        if(sky!=null){sky.destroyBuffers();sky=null;}
        if(scene!=null){scene.destroyBuffers();scene=null;}
        if(frame!=null){frame.close();frame=null;}
    }
    public static void draw(RenderTarget main,LevelRenderState level){
        Storm s=storm;
        if(s==null||failed||Minecraft.getInstance().level==null||Minecraft.getInstance().level.dimension()!=Level.OVERWORLD)return;
        var cam=level.cameraRenderState;
        float ticks=age+level.worldPartialTicks,t=ticks*.05f;
        float x=(float)(cam.pos.x-s.x()-s.driftX(t)),y=(float)(cam.pos.y-s.y()),z=(float)(cam.pos.z-s.z()-s.driftZ(t));
        float power=Math.clamp(Math.min(ticks,s.duration()-ticks)/40f,0f,1f)*s.strength()*.01f
            *Math.clamp((float)((232-Math.hypot(x,z))/64),0f,1f);
        if(power<=.001)return;
        try {
            if(volume==null){volume=pipeline("volume",false);resolve=pipeline("resolve",true);}
            int w=main.width,h=main.height,scale=5-s.quality();
            if(scene==null||scene.width!=w||scene.height!=h||sky.width!=w/scale){
                release();
                var format=main.getColorTexture().getFormat();
                scene=new TextureTarget("Tempest Scene",w,h,format,null);
                sky=new TextureTarget("Tempest Weather",Math.max(1,w/scale),Math.max(1,h/scale),format,null);
                frame=new MappableRingBuffer(()->"Atmosphere",GpuBuffer.USAGE_MAP_WRITE|GpuBuffer.USAGE_UNIFORM,128);
            }
            try(var mapped=frame.currentBuffer().map(false,true)){
                var b=mapped.data();
                new Matrix4f(cam.projectionMatrix).mul(cam.viewRotationMatrix).invert().get(0,b);
                b.position(64);
                b.putFloat(x).putFloat(y).putFloat(z).putFloat(t);
                b.putFloat(s.kind()).putFloat(power).putFloat(s.quality()).putFloat(s.heat());
                b.putFloat(s.radius()).putFloat(s.height(ticks)).putFloat(sheltered?0:1).putFloat(reduceFlash?0:1);
                b.putFloat(w).putFloat(h).putFloat(1f/w).putFloat(1f/h);
            }
            pass(volume,sky,main,false);
            pass(resolve,scene,main,true);
            main.copyColorFrom(scene);
            frame.rotate();
        }catch(RuntimeException ex){
            failed=true;
            Tempest.LOG.error("Weather rendering disabled after GPU error",ex);
        }
    }
    private static void pass(RenderPipeline pipe,RenderTarget target,RenderTarget main,boolean composite){
        var encoder=RenderSystem.getDevice().createCommandEncoder();
        var samplers=RenderSystem.getSamplerCache();
        var nearest=samplers.getClampToEdge(FilterMode.NEAREST);
        try(var pass=encoder.createRenderPass(()->"Tempest",RenderPassLayouts.COLOR_ONLY,target.getColorTextureView())){
            pass.setPipeline(RenderSystem.getCompiledPipeline(pipe,pass.activeSubpass()));
            pass.setUniform("Atmosphere",frame.currentBuffer());
            pass.setUniform("Depth",main.getDepthTextureView(),nearest);
            if(composite){
                pass.setUniform("Scene",main.getColorTextureView(),nearest);
                pass.setUniform("Cloud",sky.getColorTextureView(),samplers.getClampToEdge(FilterMode.LINEAR));
            }
            pass.draw(3,1,0,0);
        }
    }
}
