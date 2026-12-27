package tempest;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

public record Storm(int kind, int age, int duration, int strength, double x, double y, double z,
                    int radius, int rise, int quality, float heat) implements CustomPacketPayload {
    public static final Type<Storm> TYPE = new Type<>(Identifier.fromNamespaceAndPath("tempest","storm"));
    public static final StreamCodec<RegistryFriendlyByteBuf,Storm> CODEC = StreamCodec.of((b,s)->{
        b.writeInt(s.kind).writeInt(s.age).writeInt(s.duration).writeInt(s.strength);
        b.writeDouble(s.x).writeDouble(s.y).writeDouble(s.z);
        b.writeInt(s.radius).writeInt(s.rise).writeInt(s.quality).writeFloat(s.heat);
    }, b->new Storm(b.readInt(),b.readInt(),b.readInt(),b.readInt(),b.readDouble(),b.readDouble(),
            b.readDouble(),b.readInt(),b.readInt(),b.readInt(),b.readFloat()));
    public Type<Storm> type(){return TYPE;}

    public float height(float ticks) {
        float t=Math.clamp(ticks/duration,0f,1f);
        float u=Math.min(1f,Math.min(t,1-t)*2.6f);
        return -1.3f+(rise*strength/100f+1.3f)*u*u*(3-2*u);
    }
    public double driftX(double t){return kind==1?6*Math.sin(t*.24):0;}
    public double driftZ(double t){return kind==1?4*Math.sin(t*.36):0;}
}
