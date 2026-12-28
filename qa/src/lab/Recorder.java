package lab;
import net.minecraft.client.Screenshot;
import net.minecraft.client.renderer.GameRenderer;
import java.nio.file.*;
import java.io.*;
import org.lwjgl.system.MemoryUtil;
import java.nio.channels.FileChannel;
import java.util.concurrent.*;
public class Recorder {
    static volatile String command;
    static long start,prev;
    static PrintWriter log;
    static boolean record;
    static int count,ms;
    static FileChannel out;
    static final Object mutex=new Object();
    static int flights;
    static Path path;
    public static void run(GameRenderer g){
        try{
            long now=System.nanoTime();
            if(command!=null && log==null){
                String[] a=command.split(" ");
                command=null;
                record=a[0].equals("film");
                path=Path.of(a[1]+".csv");
                log=new PrintWriter(Files.newBufferedWriter(path));
                log.println("frame,elapsed_ms,frame_ms,captured");
                if(record)out=FileChannel.open(Path.of(a[1]+".rgba"),StandardOpenOption.WRITE,StandardOpenOption.CREATE,StandardOpenOption.TRUNCATE_EXISTING);
                count=0;
                ms=Integer.parseInt(a[2]);
                start=prev=now;
                return;
            }
            if(log==null)return;
            double t=(now-start)/1e6;
            int shot=-1;
            if(record && count*1000.0/30<=t && t<ms){
                synchronized(mutex){flights++;}
                shot=count++;
                Screenshot.takeScreenshot(g.mainRenderTarget(), img->{
                    synchronized(mutex){
                        try(img){
                            var b=MemoryUtil.memByteBuffer(img.getPointer(),img.getWidth()*img.getHeight()*4);
                            while(b.hasRemaining())out.write(b);
                        }catch(Exception e){throw new RuntimeException(e);}
                        finally{flights--;}
                    }
                });
            }
            log.println(now+","+t+","+((now-prev)/1e6)+","+shot);
            prev=now;
            if(t>=ms && flights==0){
                if(record)out.close();
                log.close();log=null;
                Files.writeString(Path.of(path+".done"),""+count);
            }
        }catch(Exception e){throw new RuntimeException(e);}
    }
}
