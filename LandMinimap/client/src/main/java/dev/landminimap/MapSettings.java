package dev.landminimap;
import java.nio.file.*;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;
final class MapSettings {
    static boolean circle=true;
    static int size=108;
    private static Path path(){return FabricLoader.getInstance().getConfigDir().resolve("landminimap.properties");}
    static void load(){Properties p=new Properties();try(var in=Files.newInputStream(path())){p.load(in);circle=Boolean.parseBoolean(p.getProperty("circle","true"));size=Math.max(72,Math.min(180,Integer.parseInt(p.getProperty("size","108"))));LandMinimap.waypoints=Boolean.parseBoolean(p.getProperty("waypoints","false"));}catch(Exception ignored){}}
    static void save(){try{Files.createDirectories(path().getParent());Properties p=new Properties();p.setProperty("circle",Boolean.toString(circle));p.setProperty("size",Integer.toString(size));p.setProperty("waypoints",Boolean.toString(LandMinimap.waypoints));try(var out=Files.newOutputStream(path())){p.store(out,"LandMinimap");}}catch(Exception ignored){}}
}
