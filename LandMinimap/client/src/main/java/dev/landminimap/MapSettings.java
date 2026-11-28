package dev.landminimap;
import java.nio.file.*;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;
final class MapSettings {
    static boolean circle=true;
    static boolean gpu=true;
    static boolean showCoordinates=true;
    static int size=108;
    static int hudRange=72;
    static boolean autoLayer=true;
    static int mode=0;
    static String modeName(){return new String[]{"Рельеф","Высота","Биомы"}[mode];}
    private static Path path(){return FabricLoader.getInstance().getConfigDir().resolve("landminimap.properties");}
    static void load(){Properties p=new Properties();try(var in=Files.newInputStream(path())){p.load(in);circle=Boolean.parseBoolean(p.getProperty("circle","true"));gpu=Boolean.parseBoolean(p.getProperty("gpu","true"));showCoordinates=Boolean.parseBoolean(p.getProperty("coords","true"));size=Math.max(72,Math.min(180,Integer.parseInt(p.getProperty("size","108"))));hudRange=Math.max(36,Math.min(144,Integer.parseInt(p.getProperty("range","72"))));autoLayer=Boolean.parseBoolean(p.getProperty("autoLayer","true"));mode=Math.max(0,Math.min(2,Integer.parseInt(p.getProperty("mode","0"))));LandMinimap.waypoints=Boolean.parseBoolean(p.getProperty("waypoints","false"));}catch(Exception ignored){}}
    static void save(){try{Files.createDirectories(path().getParent());Properties p=new Properties();p.setProperty("circle",Boolean.toString(circle));p.setProperty("gpu",Boolean.toString(gpu));p.setProperty("coords",Boolean.toString(showCoordinates));p.setProperty("size",Integer.toString(size));p.setProperty("range",Integer.toString(hudRange));p.setProperty("autoLayer",Boolean.toString(autoLayer));p.setProperty("mode",Integer.toString(mode));p.setProperty("waypoints",Boolean.toString(LandMinimap.waypoints));Path tmp=Files.createTempFile(path().getParent(),"landminimap-",".tmp");try{try(var out=Files.newOutputStream(tmp)){p.store(out,"LandMinimap");}try{Files.move(tmp,path(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException e){Files.move(tmp,path(),StandardCopyOption.REPLACE_EXISTING);}}finally{Files.deleteIfExists(tmp);}}catch(Exception ignored){}}
}
