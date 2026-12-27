package tempest;

import java.nio.file.*;
import java.io.*;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;

final class Settings {
    private static final Path PATH=FabricLoader.getInstance().getConfigDir().resolve("tempest.properties");
    private final Properties props=new Properties();
    int damage, probability, strength, seconds, radius, rise, quality;
    boolean natural;

    Settings(){
        if(Files.exists(PATH)) {
            try(var in=Files.newBufferedReader(PATH)){props.load(in);}
            catch(IOException | IllegalArgumentException e){
                props.clear();
                Tempest.LOG.error("Could not read settings. Using safe defaults",e);
            }
        }
        damage=number("damage",0,0,3);
        probability=number("chancePerMinute",8,0,100);
        strength=number("intensity",90,10,100);
        seconds=number("seconds",90,10,1800);
        radius=number("floodRadius",80,12,128);
        rise=number("floodRise",12,2,32);
        quality=number("quality",2,1,3);
        natural=Boolean.parseBoolean(props.getProperty("natural","false"));
        if(!Files.exists(PATH)) save();
    }
    private int number(String key,int fallback,int min,int max){
        try {return Math.clamp(Integer.parseInt(props.getProperty(key,"")),min,max);}
        catch(NumberFormatException e){return fallback;}
    }
    void save(){
        props.setProperty("damage",""+damage);
        props.setProperty("chancePerMinute",""+probability);
        props.setProperty("intensity",""+strength);
        props.setProperty("seconds",""+seconds);
        props.setProperty("floodRadius",""+radius);
        props.setProperty("floodRise",""+rise);
        props.setProperty("quality",""+quality);
        props.setProperty("natural",""+natural);
        try(var out=Files.newBufferedWriter(PATH)){
            props.store(out,"Tempest 1.0 | damage 0 = visual only, 1 = wind, 2/3 = limited block damage");
        } catch(IOException e){Tempest.LOG.error("Cannot save settings",e);}
    }
}
