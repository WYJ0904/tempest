package lab;
import java.nio.file.*;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
public class Lab implements ClientModInitializer {
    boolean started;
    public static volatile boolean snap;
    public void onInitializeClient(){
        ClientTickEvents.END_CLIENT_TICK.register(this::run);
    }
    void run(Minecraft mc){
        try{
            if(!started && mc.gui.screen() instanceof TitleScreen && mc.gui.overlay()==null){
                started=true;
                if(Files.exists(Path.of("saves/Lab/level.dat"))) mc.createWorldOpenFlows().openWorld("Lab",mc::stop);
                else mc.createWorldOpenFlows().createFreshLevel("Lab",new LevelSettings("Lab",GameType.CREATIVE,LevelSettings.DifficultySettings.DEFAULT,true,WorldDataConfiguration.DEFAULT),new WorldOptions(8675309L,true,false),WorldPresets::createNormalWorldDimensions,mc.gui.screen());
            }
            if(Files.exists(Path.of("quit"))){Files.delete(Path.of("quit"));mc.stop();return;}
            if(mc.player==null || mc.getSingleplayerServer()==null) return;
            if(!mc.gui.hud.isHidden()) mc.gui.hud.toggle();
            Path file=Path.of("do.txt");
            if(Files.exists(file)){
                var lines=Files.readAllLines(file); Files.delete(file);
                var server=mc.getSingleplayerServer();
                for(String line:lines){
                    if(line.startsWith("film ")||line.startsWith("bench ")){Recorder.command=line;continue;}
                    if(line.equals("reload")){mc.reloadResourcePacks();continue;}
                    if(line.equals("snap")){snap=true;continue;}
                    if(line.equals("resume")){mc.gui.setScreen(null);continue;}
                    server.execute(()->{
                        var player=server.getPlayerList().getPlayers().getFirst();
                        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withEntity(player).withPosition(player.position()).withRotation(player.getRotationVector()),line);
                    });
                }
            }
        }catch(Exception e){throw new RuntimeException(e);}
    }
}
