package dev.landminimap;

import java.io.*;
import java.nio.file.*;
import java.util.*;

final class Exploration {
    private static final int SIZE=64, MAGIC=0x4C4D0100, META_MAGIC=0x4C4D4D01, PACKED_MAGIC=0x4C4D0601;
    record Terrain(int y,String biome,boolean water){}
    private final Path directory;
    private final boolean verifiedSurface;
    private int ioFailures;
    private RegionKey lastKey;
    private Region lastRegion;
    private long revision;
    long revision(){return revision;}
    private record RegionKey(int x,int z) {}
    private static final class Region {
        final int[] colors=new int[SIZE*SIZE];
        final Terrain[] terrain=new Terrain[SIZE*SIZE];
        boolean dirty,readOnly;
    }
    private final LinkedHashMap<RegionKey,Region> regions=new LinkedHashMap<>(32,0.75f,true);
    Exploration(Path directory) { this(directory,false); }
    Exploration(Path directory,boolean verifiedSurface) {this.directory=directory;this.verifiedSurface=verifiedSurface;}
    private static RegionKey region(int x,int z) { return new RegionKey(Math.floorDiv(x,SIZE),Math.floorDiv(z,SIZE)); }
    private static int index(int x,int z) { return Math.floorMod(z,SIZE)*SIZE+Math.floorMod(x,SIZE); }
    private Path file(RegionKey key) { return directory.resolve(key.x+"_"+key.z+".bin"); }
    private Region load(RegionKey key) {
        Region r=regions.get(key);
        if(r!=null)return r;
        r=new Region();
        Path packed=packedFile(key);
        if(Files.isRegularFile(packed)){
            if(!readPacked(packed,r)){Arrays.fill(r.colors,0);Arrays.fill(r.terrain,null);r.readOnly=true;ioFailures++;}
        }else{
        Path file=file(key);
        if(Files.isRegularFile(file)) {
            try(DataInputStream in=new DataInputStream(new BufferedInputStream(Files.newInputStream(file)))) {
                if(in.readInt()!=MAGIC)throw new IOException("Map format");
                for(int i=0;i<r.colors.length;i++)r.colors[i]=in.readInt();
                if(in.read()!=-1)throw new IOException("Map length");
            } catch(IOException e) { Arrays.fill(r.colors,0); }
        }
        Path meta=metaFile(key);
        if(Files.isRegularFile(meta)){
            try(DataInputStream in=new DataInputStream(new BufferedInputStream(Files.newInputStream(meta)))){
                if(in.readInt()!=META_MAGIC)throw new IOException("Terrain format");
                int n=in.readUnsignedShort();if(n>SIZE*SIZE)throw new IOException("Terrain count");
                for(int j=0;j<n;j++){int i=in.readUnsignedShort(),y=in.readShort();String biome=in.readUTF();boolean water=in.readBoolean();
                    if(i>=SIZE*SIZE||biome.length()>128||Math.abs(y)>4096)throw new IOException("Terrain entry");
                    if(r.colors[i]!=0)r.terrain[i]=new Terrain(y,biome,water);
                }
                if(in.read()!=-1)throw new IOException("Terrain length");
            }catch(IOException e){Arrays.fill(r.terrain,null);}
        }
        }
        lastKey=null;lastRegion=null;regions.put(key,r);revision++;
        while(regions.size()>100){
            var it=regions.entrySet().iterator();boolean evicted=false;
            while(it.hasNext()){var entry=it.next();if(entry.getValue()!=r&&save(entry.getKey(),entry.getValue())){it.remove();evicted=true;break;}}
            if(!evicted){regions.remove(key);return null;} // Disk unavailable: bound RAM without discarding dirty regions.
        }
        return r;
    }
    void prepare(int x,int z,int radius) {prepare(x,z,radius,100);}
    void prepare(int x,int z,int radius,int budget){
        int rx=Math.floorDiv(x,SIZE),rz=Math.floorDiv(z,SIZE);
        int x1=Math.floorDiv(x-radius,SIZE),x2=Math.floorDiv(x+radius,SIZE),z1=Math.floorDiv(z-radius,SIZE),z2=Math.floorDiv(z+radius,SIZE);
        int span=Math.max(Math.max(rx-x1,x2-rx),Math.max(rz-z1,z2-rz));
        for(int d=0;d<=span&&budget>0;d++)for(int b=Math.max(z1,rz-d);b<=Math.min(z2,rz+d)&&budget>0;b++)for(int a=Math.max(x1,rx-d);a<=Math.min(x2,rx+d)&&budget>0;a++){
            if(Math.max(Math.abs(a-rx),Math.abs(b-rz))!=d)continue;
            RegionKey k=new RegionKey(a,b);if(regions.get(k)==null){load(k);budget--;}
        }
    }
    int ioFailures(){return ioFailures;}
    private Path packedFile(RegionKey key){return directory.resolve(key.x+"_"+key.z+".lmr");}
    private boolean readPacked(Path path,Region r){
        try{
            if(Files.size(path)>1024*1024)return false;
            try(DataInputStream in=new DataInputStream(new BufferedInputStream(new java.util.zip.GZIPInputStream(Files.newInputStream(path))))){
                if(in.readInt()!=PACKED_MAGIC)return false;int n=in.readUnsignedShort();if(n>SIZE*SIZE)return false;
                for(int j=0;j<n;j++){int i=in.readUnsignedShort(),color=in.readInt();if(i>=SIZE*SIZE||color==0||r.colors[i]!=0)return false;r.colors[i]=color;
                    if(in.readBoolean()){int y=in.readShort();String biome=in.readUTF();boolean water=in.readBoolean();if(Math.abs(y)>4096||biome.length()>128)return false;r.terrain[i]=new Terrain(y,biome,water);}
                }
                return in.read()==-1;
            }
        }catch(IOException e){return false;}
    }
    private Path metaFile(RegionKey key){return directory.resolve(key.x+"_"+key.z+".meta");}
    private Region cached(int x,int z){int rx=Math.floorDiv(x,SIZE),rz=Math.floorDiv(z,SIZE);if(lastKey!=null&&lastKey.x==rx&&lastKey.z==rz)return lastRegion;lastKey=new RegionKey(rx,rz);lastRegion=regions.get(lastKey);return lastRegion;}
    Terrain terrain(int x,int z){Region r=cached(x,z);return r==null?null:r.terrain[index(x,z)];}
    void visit(int x,int z,int color,Terrain terrain){
        visit(x,z,color);
        Region r=regions.get(region(x,z));if(r==null||r.readOnly||color==0||terrain==null||terrain.biome.length()>128||Math.abs((long)terrain.y)>4096)return;
        int i=index(x,z);if(!terrain.equals(r.terrain[i])){r.terrain[i]=terrain;r.dirty=true;revision++;}
    }
    void visit(int x,int z,int color) {
        Region r=load(region(x,z)); if(r==null||r.readOnly)return;int i=index(x,z);
        if(color!=0 && r.colors[i]!=color){ r.colors[i]=color; r.dirty=true;revision++; }
    }
    int color(int x,int z) {
        Region r=cached(x,z);
        if(r==null)return 0;int i=index(x,z);return verifiedSurface&&r.terrain[i]==null?0:r.colors[i];
    }
    private boolean save(RegionKey key,Region r) {
        if(!r.dirty)return true;
        Path tmp=null;
        try {
            Files.createDirectories(directory);
            tmp=Files.createTempFile(directory,"region-",".tmp");
            try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(new java.util.zip.GZIPOutputStream(Files.newOutputStream(tmp))))){
                out.writeInt(PACKED_MAGIC);int n=0;for(int color:r.colors)if(color!=0)n++;out.writeShort(n);
                for(int i=0;i<r.colors.length;i++){if(r.colors[i]==0)continue;Terrain t=r.terrain[i];out.writeShort(i);out.writeInt(r.colors[i]);out.writeBoolean(t!=null);
                    if(t!=null){out.writeShort(t.y);out.writeUTF(t.biome);out.writeBoolean(t.water);}
                }
            }
            try{Files.move(tmp,packedFile(key),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
            catch(AtomicMoveNotSupportedException e){Files.move(tmp,packedFile(key),StandardCopyOption.REPLACE_EXISTING);}
            r.dirty=false;return true;
        } catch(IOException e){ioFailures++;return false;}
        finally { if(tmp!=null)try{Files.deleteIfExists(tmp);}catch(IOException ignored){} }
    }
    void flushSome(int budget){for(var e:regions.entrySet())if(e.getValue().dirty&&budget-->0)save(e.getKey(),e.getValue());}
    void flush(){flushSome(Integer.MAX_VALUE);}
}
