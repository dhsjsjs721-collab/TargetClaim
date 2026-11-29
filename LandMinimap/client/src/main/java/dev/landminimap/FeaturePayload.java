package dev.landminimap;
import net.minecraft.resources.Identifier;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import java.nio.charset.StandardCharsets;
import java.util.*;
public record FeaturePayload(UUID viewer,UUID world,UUID scope,boolean sharing,int actualLayer,int layer,int cx,int cz,int radius,boolean truncated,Map<Long,Integer> colors,Map<Long,Exploration.Terrain> terrain,List<Status> team,List<Ping> pings) implements CustomPacketPayload {
    public record Status(UUID id,String name,float health,float max,int armor,int food,boolean speaking,boolean dead,boolean sameWorld,String race){}
    public record Ping(int x,int y,int z,String label){}
    public static final Type<FeaturePayload> TYPE=new Type<>(Identifier.fromNamespaceAndPath("landminimap","features_v3"));
    static long key(int x,int z){return ((long)x<<32)|(z&0xffffffffL);}
    public static final StreamCodec<RegistryFriendlyByteBuf,FeaturePayload> CODEC=new StreamCodec<>(){
        public FeaturePayload decode(RegistryFriendlyByteBuf b){
            if(b.readInt()!=3)throw new IllegalArgumentException("version");UUID viewer=id(b),world=id(b),scope=id(b);boolean sharing=b.readBoolean();
            int actual=b.readInt(),layer=b.readInt(),cx=b.readInt(),cz=b.readInt(),radius=b.readInt();boolean truncated=b.readBoolean();
            if(radius<32||radius>256||!validLayer(actual)||!validLayer(layer)||Math.abs((long)cx)>7500000||Math.abs((long)cz)>7500000)throw new IllegalArgumentException("view");
            int paletteSize=b.readUnsignedByte();if(paletteSize>48)throw new IllegalArgumentException("palette");List<String> biomes=new ArrayList<>();biomes.add("");for(int i=0;i<paletteSize;i++)biomes.add(str(b));
            int n=b.readUnsignedShort();if(n>1600)throw new IllegalArgumentException("cells");Map<Long,Integer> colors=new HashMap<>();Map<Long,Exploration.Terrain> terrain=new HashMap<>();
            for(int i=0;i<n;i++){int x=cx+b.readShort(),z=cz+b.readShort(),c=b.readInt();if(Math.abs((long)x)>7500000||Math.abs((long)z)>7500000||Math.abs((long)x-cx)>radius||Math.abs((long)z-cz)>radius)throw new IllegalArgumentException("cell");long k=key(x,z);if(colors.put(k,c)!=null||c==0)throw new IllegalArgumentException("duplicate cell");int y=b.readShort(),biome=b.readUnsignedByte();boolean water=b.readBoolean();if(biome>=biomes.size()||(y!=Short.MIN_VALUE&&Math.abs(y)>4096))throw new IllegalArgumentException("terrain");if(y!=Short.MIN_VALUE)terrain.put(k,new Exploration.Terrain(y,biomes.get(biome),water));}
            int m=b.readUnsignedByte();if(m>16)throw new IllegalArgumentException("team");List<Status> team=new ArrayList<>();
            for(int i=0;i<m;i++){UUID id=id(b);String name=str(b);float h=b.readFloat(),max=b.readFloat();int armor=b.readUnsignedByte(),food=b.readUnsignedByte();boolean speaking=b.readBoolean(),dead=b.readBoolean(),same=b.readBoolean();String race=str(b);if(!name.matches("[A-Za-z0-9_]{1,16}")||!Float.isFinite(h)||!Float.isFinite(max)||h<0||max<=0||food>20||armor>127)throw new IllegalArgumentException("health");team.add(new Status(id,name,h,max,armor,food,speaking,dead,same,race));}
            int k=b.readUnsignedByte();if(k>16)throw new IllegalArgumentException("pings");List<Ping> pings=new ArrayList<>();
            for(int i=0;i<k;i++){int x=b.readInt(),y=b.readInt(),z=b.readInt();if(Math.abs((long)x)>30000000||Math.abs((long)z)>30000000||Math.abs((long)y)>4096)throw new IllegalArgumentException("ping");pings.add(new Ping(x,y,z,str(b)));}
            if(b.isReadable())throw new IllegalArgumentException("trailing");
            return new FeaturePayload(viewer,world,scope,sharing,actual,layer,cx,cz,radius,truncated,Map.copyOf(colors),Map.copyOf(terrain),List.copyOf(team),List.copyOf(pings));
        }
        public void encode(RegistryFriendlyByteBuf b,FeaturePayload f){
            b.writeInt(3);id(b,f.viewer);id(b,f.world);id(b,f.scope);b.writeBoolean(f.sharing);b.writeInt(f.actualLayer);b.writeInt(f.layer);b.writeInt(f.cx);b.writeInt(f.cz);b.writeInt(f.radius);b.writeBoolean(f.truncated);
            Map<String,Integer> biomes=new LinkedHashMap<>();for(var t:f.terrain.values())if(!t.biome().isEmpty()&&biomes.size()<48)biomes.computeIfAbsent(t.biome(),k->biomes.size()+1);b.writeByte(biomes.size());for(String biome:biomes.keySet())str(b,biome);
            b.writeShort(f.colors.size());for(var c:f.colors.entrySet()){b.writeShort((int)(c.getKey()>>32)-f.cx);b.writeShort((int)(long)c.getKey()-f.cz);b.writeInt(c.getValue());var t=f.terrain.get(c.getKey());b.writeShort(t==null?Short.MIN_VALUE:t.y());b.writeByte(t==null?0:biomes.getOrDefault(t.biome(),0));b.writeBoolean(t!=null&&t.water());}
            b.writeByte(f.team.size());for(Status t:f.team){id(b,t.id);str(b,t.name);b.writeFloat(t.health);b.writeFloat(t.max);b.writeByte(t.armor);b.writeByte(t.food);b.writeBoolean(t.speaking);b.writeBoolean(t.dead);b.writeBoolean(t.sameWorld);str(b,t.race);}
            b.writeByte(f.pings.size());for(Ping p:f.pings){b.writeInt(p.x);b.writeInt(p.y);b.writeInt(p.z);str(b,p.label);}
        }
    };
    private static boolean validLayer(int n){return n==10000||n>=-256&&n<=256;}
    private static UUID id(RegistryFriendlyByteBuf b){return new UUID(b.readLong(),b.readLong());}
    private static void id(RegistryFriendlyByteBuf b,UUID id){b.writeLong(id.getMostSignificantBits());b.writeLong(id.getLeastSignificantBits());}
    private static String str(RegistryFriendlyByteBuf b){int n=b.readUnsignedByte();if(n>96)throw new IllegalArgumentException("text");byte[] data=new byte[n];b.readBytes(data);return new String(data,StandardCharsets.UTF_8);}
    private static void str(RegistryFriendlyByteBuf b,String s){byte[] data=s.getBytes(StandardCharsets.UTF_8);b.writeByte(data.length);b.writeBytes(data);}
    @Override public Type<FeaturePayload> type(){return TYPE;}
}
