package tempest;

import com.mojang.brigadier.context.CommandContext;
import static net.minecraft.commands.arguments.IntegerArgument.*;
import static net.minecraft.commands.Commands.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.minecraft.commands.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.*;
import org.slf4j.*;
import java.util.*;


public final class Tempest implements ModInitializer {
    static final Logger LOG=LoggerFactory.getLogger("Tempest");
    private static final String[] KINDS={"stop","tornado","thunder","sand","flood"};
    private static final String[] PRESETS={"","low","medium","high"};
    private final Random random=new Random();
    private Settings cfg;
    private Storm current;
    private int age, clock, broken;

    public void onInitialize(){
        cfg=new Settings();
        PayloadTypeRegistry.clientboundPlay().register(Storm.TYPE,Storm.CODEC);
        ServerTickEvents.END_SERVER_TICK.register(this::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(s->{current=null;clock=0;});
        CommandRegistrationCallback.EVENT.register((dispatcher,registry,env)->{
            var root=literal("tempest").requires(hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS));
            for(int n=1;n<=4;n++){
                int k=n;
                root.then(literal(KINDS[k]).executes(c->launch(c,k,cfg.strength,cfg.seconds,64))
                    .then(argument("intensity",integer(10,100)).executes(c->launch(c,k,getInteger(c,"intensity"),cfg.seconds,64))
                    .then(argument("seconds",integer(10,1800)).executes(c->launch(c,k,getInteger(c,"intensity"),getInteger(c,"seconds"),64))
                    .then(argument("distance",integer(0,160)).executes(c->launch(c,k,getInteger(c,"intensity"),getInteger(c,"seconds"),getInteger(c,"distance")))))));
            }
            for(int n=1;n<=3;n++){
                int q=n;
                root.then(literal("quality").then(literal(PRESETS[n]).executes(c->{cfg.quality=q;return update(c);})));
            }
            root.then(literal("stop").executes(c->{stop(c.getSource().getServer());return status(c);}));
            root.then(literal("status").executes(this::status));
            root.then(literal("demo").executes(c->{cfg.natural=false;cfg.damage=0;return update(c);}));
            root.then(literal("natural").then(literal("off").executes(c->{cfg.natural=false;return update(c);}))
                    .then(argument("percent",integer(0,100)).executes(c->{clock=0;cfg.natural=true;cfg.probability=getInteger(c,"percent");return update(c);})));
            root.then(literal("damage").then(argument("level",integer(0,3)).executes(c->{cfg.damage=getInteger(c,"level");return update(c);})));
            root.then(literal("basin").then(argument("radius",integer(12,128)).then(argument("rise",integer(2,32)).executes(c->{
                cfg.radius=getInteger(c,"radius");cfg.rise=getInteger(c,"rise");return update(c);
            }))));
            dispatcher.register(root);
        });
    }
    private int update(CommandContext<CommandSourceStack> c){
        cfg.save();return status(c);
    }
    private int status(CommandContext<CommandSourceStack> c){
        String state=current==null?"晴空待机":KINDS[current.kind()]+" · "+current.strength()+"% · 剩 "+(current.duration()-age+19)/20+"s · 中心 "+Math.round(current.x())+","+Math.round(current.y())+","+Math.round(current.z());
        String msg="[Tempest] "+state+" | "+PRESETS[cfg.quality]+" | 破坏 "+cfg.damage+" | 自然 "+(cfg.natural?cfg.probability+"%/分钟":"关")+" | 下次洪水 半径 "+cfg.radius+" 涨幅 "+cfg.rise;
        c.getSource().sendSuccess(()->Component.literal(msg),false);
        LOG.info(msg);
        return 1;
    }
    private int launch(CommandContext<CommandSourceStack> c,int k,int strength,int seconds,int distance){
        var src=c.getSource();
        if(src.getLevel().dimension()!=Level.OVERWORLD || !start(src.getLevel(),src.getPosition(),src.getRotation().y,k,strength,seconds,distance)){
            src.sendFailure(Component.literal("请在主世界选择已加载的落点，可缩短距离重试。"));return 0;
        }
        return status(c);
    }
    private boolean start(ServerLevel l,Vec3 pos,float yaw,int k,int strength,int seconds,int distance){
        double angle=Math.toRadians(yaw);
        int x=(int)Math.floor(pos.x-distance*Math.sin(angle)), z=(int)Math.floor(pos.z+distance*Math.cos(angle));
        if(!l.hasChunkAt(x,z)) return false;
        int y=l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
        float heat=l.getBiome(x,y,z).value().getBaseTemperature();
        age=broken=0;
        current=new Storm(k,0,seconds*20,strength,x+.5,y,z+.5,cfg.radius,cfg.rise,cfg.quality,heat);
        send(l.getServer(),current);
        LOG.info("Start {} @ {},{},{} temperature={}",KINDS[k],x,y,z,heat);
        return true;
    }
    private void send(MinecraftServer server,Storm s){
        for(ServerPlayer p:server.getPlayerList().getPlayers())
            if(ServerPlayNetworking.canSend(p,Storm.TYPE)) ServerPlayNetworking.send(p,s);
    }
    private void stop(MinecraftServer server){
        current=null;
        send(server,new Storm(0,0,1,0,0,0,0,1,0,1,0));
    }
    private void tick(MinecraftServer server){
        ServerLevel l=server.overworld();
        if(current==null){
            if(cfg.natural && ++clock%1200==0 && !l.players().isEmpty() && random.nextInt(100)<cfg.probability){
                var p=l.players().get(random.nextInt(l.players().size()));
                start(l,p.position(),p.getYRot(),1+random.nextInt(4),cfg.strength,cfg.seconds,48);
            }
            return;
        }
        Storm s=current;
        if(++age>=s.duration()){stop(server);return;}
        if(age%10==0) send(server,new Storm(s.kind(),age,s.duration(),s.strength(),s.x(),s.y(),s.z(),s.radius(),s.rise(),cfg.quality,s.heat()));
        if(cfg.damage==0 || age%2!=0)return;
        double t=age*.05, x=s.x()+s.driftX(t), z=s.z()+s.driftZ(t);
        double r=s.kind()==1?38:s.kind()==4?s.radius():96;
        double power=.01*s.strength()*Math.min(1,Math.min(age,s.duration()-age)/40.);
        var box=new AABB(x-r,s.y()-22,z-r,x+r,s.y()+70,z+r);
        List<Entity> targets=new ArrayList<>();
        l.getEntities(EntityTypeTest.forClass(Entity.class),box,e->(e instanceof LivingEntity||e instanceof ItemEntity)
            && e.isAlive() && !e.isSpectator() && !(e instanceof Player p && p.isCreative()),targets,160);
        for(Entity e:targets){
            double dx=x-e.getX(),dz=z-e.getZ(),d=Math.max(1,Math.hypot(dx,dz));
            if(d>=r || !l.canSeeSky(e.blockPosition().above()))continue;
            double f=power*(1-d/r)*(e.isShiftKeyDown()?.3:1);
            Vec3 v=e.getDeltaMovement();
            if(s.kind()==1){
                e.push((.19*dx-.24*dz)*f/d,v.y<.55 && e.getY()<s.y()+34?.28*f:0,(.24*dx+.19*dz)*f/d);
            }else if(s.kind()==4){
                double depth=s.y()+s.height(age)-e.getY();
                if(depth<=0)continue;
                e.push(.018*f, Math.clamp(.13*depth-.4*v.y,0,.20),.008*f);
            }else{
                double gust=f*(.055+.04*Math.sin(2*t+dz*.07));
                e.push(gust,0,.33*gust);
            }
            e.syncVelocity=true;
        }
        if(s.kind()==1 && cfg.damage>=2 && broken<(cfg.damage==2?18:64) && age%6==0 && random.nextDouble()<power){
            int bx=(int)Math.floor(x+random.nextGaussian()*5),bz=(int)Math.floor(z+random.nextGaussian()*5);
            if(!l.hasChunkAt(bx,bz))return;
            BlockPos at=new BlockPos(bx,l.getHeight(Heightmap.Types.WORLD_SURFACE,bx,bz)-1,bz);
            var b=l.getBlockState(at);
            boolean soft=b.is(Blocks.SHORT_GRASS)||b.is(Blocks.SNOW)||b.is(Blocks.DEAD_BUSH)||b.is(Blocks.FERN);
            if((soft || cfg.damage==3 && (b.is(Blocks.DIRT)||b.is(Blocks.GRASS_BLOCK)||b.is(Blocks.SAND))) && l.destroyBlock(at,false)) broken++;
        }
    }
}

