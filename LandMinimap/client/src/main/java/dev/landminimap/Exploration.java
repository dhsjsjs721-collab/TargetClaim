package dev.landminimap;

import java.io.*;
import java.nio.file.*;
import java.util.*;

final class Exploration {
    private static final int SIZE=64, MAGIC=0x4C4D0100, META_MAGIC=0x4C4D4D01;
    record Terrain(int y,String biome,boolean water){}
    private final Path directory;
    private long revision;
    long revision(){return revision;}
    private record RegionKey(int x,int z) {}
    private static final class Region {
        final int[] colors=new int[SIZE*SIZE];
        final Terrain[] terrain=new Terrain[SIZE*SIZE];
        boolean dirty;
    }
    private final LinkedHashMap<RegionKey,Region> regions=new LinkedHashMap<>(32,0.75f,true);
    Exploration(Path directory) { this.directory=directory; }
    private static RegionKey region(int x,int z) { return new RegionKey(Math.floorDiv(x,SIZE),Math.floorDiv(z,SIZE)); }
    private static int index(int x,int z) { return Math.floorMod(z,SIZE)*SIZE+Math.floorMod(x,SIZE); }
    private Path file(RegionKey key) { return directory.resolve(key.x+"_"+key.z+".bin"); }
    private Region load(RegionKey key) {
        Region r=regions.get(key);
        if(r!=null)return r;
        r=new Region();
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
        regions.put(key,r);revision++;
        while(regions.size()>100){
            var it=regions.entrySet().iterator();boolean evicted=false;
            while(it.hasNext()){var entry=it.next();if(entry.getValue()!=r&&save(entry.getKey(),entry.getValue())){it.remove();evicted=true;break;}}
            if(!evicted){regions.remove(key);return null;} // Disk unavailable: bound RAM without discarding dirty regions.
        }
        return r;
    }
    void prepare(int x,int z,int radius) {
        for(int rz=Math.floorDiv(z-radius,SIZE);rz<=Math.floorDiv(z+radius,SIZE);rz++)
            for(int rx=Math.floorDiv(x-radius,SIZE);rx<=Math.floorDiv(x+radius,SIZE);rx++)load(new RegionKey(rx,rz));
    }
    private Path metaFile(RegionKey key){return directory.resolve(key.x+"_"+key.z+".meta");}
    Terrain terrain(int x,int z){Region r=regions.get(region(x,z));return r==null?null:r.terrain[index(x,z)];}
    void visit(int x,int z,int color,Terrain terrain){
        visit(x,z,color);
        Region r=regions.get(region(x,z));if(r==null||color==0||terrain==null||terrain.biome.length()>128||Math.abs((long)terrain.y)>4096)return;
        int i=index(x,z);if(!terrain.equals(r.terrain[i])){r.terrain[i]=terrain;r.dirty=true;revision++;}
    }
    void visit(int x,int z,int color) {
        Region r=load(region(x,z)); if(r==null)return;int i=index(x,z);
        if(color!=0 && r.colors[i]!=color){ r.colors[i]=color; r.dirty=true;revision++; }
    }
    int color(int x,int z) {
        Region r=regions.get(region(x,z));
        return r==null?0:r.colors[index(x,z)];
    }
    private boolean save(RegionKey key,Region r) {
        if(!r.dirty)return true;
        Path tmp=null;
        try {
            Files.createDirectories(directory);
            tmp=Files.createTempFile(directory,"region-",".tmp");
            try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(tmp)))) {
                out.writeInt(MAGIC);for(int color:r.colors)out.writeInt(color);
            }
            try { Files.move(tmp,file(key),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING); }
            catch(AtomicMoveNotSupportedException e){ Files.move(tmp,file(key),StandardCopyOption.REPLACE_EXISTING); }
            Files.deleteIfExists(tmp);
            tmp=Files.createTempFile(directory,"terrain-",".tmp");
            try(DataOutputStream out=new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(tmp)))){
                out.writeInt(META_MAGIC);int n=0;for(Terrain t:r.terrain)if(t!=null)n++;out.writeShort(n);
                for(int i=0;i<r.terrain.length;i++){Terrain t=r.terrain[i];if(t!=null){out.writeShort(i);out.writeShort(t.y);out.writeUTF(t.biome);out.writeBoolean(t.water);}}
            }
            try{Files.move(tmp,metaFile(key),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
            catch(AtomicMoveNotSupportedException e){Files.move(tmp,metaFile(key),StandardCopyOption.REPLACE_EXISTING);}
            r.dirty=false;return true;
        } catch(IOException e){ return false; }
        finally { if(tmp!=null)try{Files.deleteIfExists(tmp);}catch(IOException ignored){} }
    }
    void flush(){ for(var e:regions.entrySet())save(e.getKey(),e.getValue()); }
}
