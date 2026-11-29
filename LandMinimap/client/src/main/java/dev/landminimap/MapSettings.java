package dev.landminimap;
import java.nio.file.*;
import java.util.Properties;
import net.fabricmc.loader.api.FabricLoader;
final class MapSettings {
    static boolean circle=true;
    static boolean hud=true,zones=true,grid=false,labels=true,comfortable=true,textShadow=true,highContrast=false,hudCompass=true;
    static boolean smoothNavigation=true,inertia=true,rememberView=true;
    static int hudMargin=8;
    static int corner=0;
    static void defaults(){circle=gpu=showCoordinates=autoLayer=hud=zones=labels=true;grid=highContrast=false;comfortable=textShadow=hudCompass=true;hudMargin=8;smoothNavigation=inertia=rememberView=true;corner=mode=0;size=108;hudRange=72;LandMinimap.waypoints=false;}
    static boolean gpu=true;
    static boolean showCoordinates=true;
    static int size=108;
    static int hudRange=72;
    static boolean autoLayer=true;
    static int mode=0;
    static String modeName(){return new String[]{"Рельеф","Высота","Биомы"}[mode];}
    private static Path path(){return FabricLoader.getInstance().getConfigDir().resolve("landminimap.properties");}
    static void load(){Properties p=new Properties();try(var in=Files.newInputStream(path())){p.load(in);smoothNavigation=Boolean.parseBoolean(p.getProperty("smoothNavigation","true"));inertia=Boolean.parseBoolean(p.getProperty("inertia","true"));rememberView=Boolean.parseBoolean(p.getProperty("rememberView","true"));comfortable=Boolean.parseBoolean(p.getProperty("comfortable","true"));textShadow=Boolean.parseBoolean(p.getProperty("textShadow","true"));highContrast=Boolean.parseBoolean(p.getProperty("highContrast","false"));hudCompass=Boolean.parseBoolean(p.getProperty("hudCompass","true"));hudMargin=UiRules.integer(p.getProperty("hudMargin"),8,4,24);hud=Boolean.parseBoolean(p.getProperty("hud","true"));zones=Boolean.parseBoolean(p.getProperty("zones","true"));grid=Boolean.parseBoolean(p.getProperty("grid","false"));labels=Boolean.parseBoolean(p.getProperty("labels","true"));corner=UiRules.integer(p.getProperty("corner"),0,0,3);circle=Boolean.parseBoolean(p.getProperty("circle","true"));gpu=Boolean.parseBoolean(p.getProperty("gpu","true"));showCoordinates=Boolean.parseBoolean(p.getProperty("coords","true"));size=UiRules.integer(p.getProperty("size"),108,72,180);hudRange=UiRules.integer(p.getProperty("range"),72,36,144);autoLayer=Boolean.parseBoolean(p.getProperty("autoLayer","true"));mode=UiRules.integer(p.getProperty("mode"),0,0,2);LandMinimap.waypoints=Boolean.parseBoolean(p.getProperty("waypoints","false"));}catch(Exception ignored){}}
    static void save(){try{Files.createDirectories(path().getParent());Properties p=new Properties();p.setProperty("smoothNavigation",Boolean.toString(smoothNavigation));p.setProperty("inertia",Boolean.toString(inertia));p.setProperty("rememberView",Boolean.toString(rememberView));p.setProperty("comfortable",Boolean.toString(comfortable));p.setProperty("textShadow",Boolean.toString(textShadow));p.setProperty("highContrast",Boolean.toString(highContrast));p.setProperty("hudCompass",Boolean.toString(hudCompass));p.setProperty("hudMargin",Integer.toString(hudMargin));p.setProperty("hud",Boolean.toString(hud));p.setProperty("zones",Boolean.toString(zones));p.setProperty("grid",Boolean.toString(grid));p.setProperty("labels",Boolean.toString(labels));p.setProperty("corner",Integer.toString(corner));p.setProperty("circle",Boolean.toString(circle));p.setProperty("gpu",Boolean.toString(gpu));p.setProperty("coords",Boolean.toString(showCoordinates));p.setProperty("size",Integer.toString(size));p.setProperty("range",Integer.toString(hudRange));p.setProperty("autoLayer",Boolean.toString(autoLayer));p.setProperty("mode",Integer.toString(mode));p.setProperty("waypoints",Boolean.toString(LandMinimap.waypoints));Path tmp=Files.createTempFile(path().getParent(),"landminimap-",".tmp");try{try(var out=Files.newOutputStream(tmp)){p.store(out,"LandMinimap");}try{Files.move(tmp,path(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}catch(AtomicMoveNotSupportedException e){Files.move(tmp,path(),StandardCopyOption.REPLACE_EXISTING);}}finally{Files.deleteIfExists(tmp);}}catch(Exception ignored){}}
}
