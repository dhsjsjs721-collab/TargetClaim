package dev.landminimap;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.network.chat.Component;
import java.nio.file.Path;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import java.util.*;

public final class LandMinimap implements ClientModInitializer {
    static final int CELL=4, SIZE=72, PIXEL=1, WIDTH=SIZE*PIXEL;
    static final int FOG=MapTheme.FOG, ALLY=MapTheme.ALLY;
    private static ClientLevel level;
    private static TeamPayload packet;
    private static OverlayPayload overlay;
    private static FeaturePayload features;
    private static long featureReceived, colorRevision;
    private static UUID scope;
    static final int SURFACE=10000;
    static boolean waypoints=false;
    private static final MapRaster HUD=new MapRaster("hud");
    static int currentLayer=SURFACE;
    private static Path mapDir;
    private static final LinkedHashMap<Integer,Exploration> layers=new LinkedHashMap<>(8,.75f,true);
    private static long overlayReceived;
    private static Set<UUID> allies=Set.of();
    private static long received;
    static Exploration map;
    static LocalMarks localMarks;
    private static KeyMapping mapKey;
    private static UUID world;
    static UUID viewer;
    private static int ticks;
    @Override public void onInitializeClient() {
        MapSettings.load();
        PayloadTypeRegistry.clientboundPlay().register(TeamPayload.TYPE,TeamPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(OverlayPayload.TYPE,OverlayPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay().register(FeaturePayload.TYPE,FeaturePayload.CODEC);
        ClientPlayNetworking.registerGlobalReceiver(FeaturePayload.TYPE,(data,context)->{
            if(active(context.client())&&data.viewer().equals(viewer)&&data.world().equals(world)&&data.scope().equals(scope)){if(features==null||features.layer()!=data.layer()||features.sharing()!=data.sharing()||!features.colors().equals(data.colors())||!features.terrain().equals(data.terrain()))colorRevision++;features=data;featureReceived=System.nanoTime();}
        });
        ClientPlayNetworking.registerGlobalReceiver(OverlayPayload.TYPE,(data,context)->{
            if(active(context.client())&&data.viewer().equals(viewer)&&data.world().equals(world)&&data.scope().equals(scope)){overlay=data;overlayReceived=System.nanoTime();}
        });
        PayloadTypeRegistry.serverboundPlay().register(ActionPayload.TYPE,ActionPayload.CODEC);
        mapKey=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.landminimap.map",InputConstants.Type.KEYBOARD,InputConstants.KEY_M,KeyMapping.Category.register(Identifier.fromNamespaceAndPath("landminimap","controls"))));
        ClientPlayNetworking.registerGlobalReceiver(TeamPayload.TYPE,(data,context)->{
            Minecraft mc=context.client();
            if(mc.level==null || mc.player==null || !data.viewer().equals(mc.player.getUUID()))return;
            if(level!=mc.level || !data.world().equals(world) || !data.viewer().equals(viewer)) {
                reset();
                level=mc.level;world=data.world();viewer=data.viewer();
                Path dir=FabricLoader.getInstance().getGameDir().resolve("land-minimap").resolve(viewer.toString()).resolve(world.toString());
                mapDir=dir;
                currentLayer=SURFACE;
                map=layerMap(SURFACE);
                localMarks=new LocalMarks(dir.resolve("personal.bin"),viewer);
            }
            if(!Objects.equals(scope,data.scope())){if(scope!=null){MapScreen.invalidateRaster();if(mc.gui.screen() instanceof MapScreen)mc.gui.setScreen(null);}scope=data.scope();features=null;overlay=null;featureReceived=overlayReceived=0;colorRevision++;HUD.invalidate();}
            packet=data;
            Set<UUID> ids=new HashSet<>();for(var member:data.members())ids.add(member.id());
            allies=Set.copyOf(ids);received=System.nanoTime();
        });
        ClientPlayConnectionEvents.DISCONNECT.register((handler,mc)->reset());
        ClientTickEvents.END_CLIENT_TICK.register(LandMinimap::tick);
        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath("landminimap","minimap"),(graphics,delta)->draw(graphics));
    }
    static boolean active(Minecraft mc) {
        return mc.player!=null && mc.level!=null && mc.level==level && packet!=null
                && System.nanoTime()-received<3_000_000_000L && viewer.equals(mc.player.getUUID());
    }
    public static boolean glow(Entity entity) {
        Minecraft mc=Minecraft.getInstance();
        return false; // Never add an outline to a tracked but occluded entity.
    }
    static boolean localReady(Minecraft mc){return mc.player!=null&&mc.level!=null&&mc.level==level&&mapDir!=null&&Objects.equals(viewer,mc.player.getUUID());}
    private static void reset() {
        HUD.invalidate();MapScreen.invalidateRaster();
        if(Minecraft.getInstance().gui.screen() instanceof MapScreen)Minecraft.getInstance().gui.setScreen(null);
        for(var l:layers.values())l.flush();layers.clear();mapDir=null;
        features=null;featureReceived=0;scope=null;colorRevision++;currentLayer=SURFACE;
        packet=null;overlay=null;overlayReceived=0;allies=Set.of();map=null;localMarks=null;level=null;world=null;viewer=null;received=0;ticks=0;
    }
    static int cell(int coordinate){return Math.floorDiv(coordinate,CELL);}
    private static void tick(Minecraft mc) {
        if(level!=null && mc.level!=level){reset();return;}
        while(mapKey.consumeClick())if(mc.gui.screen()==null){
            if(active(mc))mc.gui.setScreen(new MapScreen());
            else notice("Мост сервера не подключён. Проверь версии и перезайди.");
        }
        if(!active(mc)){if(packet!=null){packet=null;overlay=null;features=null;scope=null;colorRevision++;allies=Set.of();HUD.invalidate();MapScreen.invalidateRaster();}if(mc.gui.screen() instanceof MapScreen)mc.gui.setScreen(null);return;}
        ticks++;
        BlockPos pos=mc.player.blockPosition();
        int x=cell(pos.getX()),z=cell(pos.getZ());
        int actual=featureReady()?features.actualLayer():currentLayer;
        currentLayer=MapSettings.autoLayer?actual:SURFACE;
        map=layerMap(currentLayer);
        if(ticks%5==0){
            map.prepare(x,z,MapSettings.hudRange/2+2,4);
            if(featureReady()&&!mc.player.isSpectator()){
                BlockPos floor=pos.below();
                var block=mc.level.getBlockState(floor);
                // Only the floor of the physically occupied cell; never inspect other columns.
                boolean water=mc.level.getFluidState(pos).is(net.minecraft.tags.FluidTags.WATER);
                if(!block.isAir()||water){
                    int color=block.getMapColor(mc.level,floor).col;
                    String id=net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block.getBlock()).getPath();
                    if(id.endsWith("_ore")||id.equals("ancient_debris"))color=0x747780;
                    if(water)color=0x345fbd;
                    String biome=mc.level.getBiome(pos).unwrap().map(key->key.identifier().toString(),v->"unknown");
                    if(color!=0)layerMap(actual).visit(x,z,0xff000000|color,new Exploration.Terrain(pos.getY(),biome,water));
                }
            }
        }
        if(mc.gui.screen() instanceof MapScreen screen){
            screen.advance();
            screen.prepareView();
            // View requests are coalesced inside MapScreen.
        }else if(ticks%40==0&&featureReady())request(currentLayer,x,z,MapSettings.hudRange/2+2);
        WorldWaypoints.tick(mc);
        if(ticks%20==0)for(var l:layers.values())l.flushSome(1);
    }
    static int clamp(int v,int lo,int hi){return Math.max(lo,Math.min(hi,v));}
    static Exploration layerMap(int layer){
        Exploration result=layers.get(layer);if(result!=null)return result;
        result=new Exploration(mapDir.resolve("layers").resolve(layer==SURFACE?"surface":"y_"+layer),layer==SURFACE);
        layers.put(layer,result);
        if(layers.size()>5){var e=layers.entrySet().iterator().next();e.getValue().flush();layers.remove(e.getKey());}
        return result;
    }
    static boolean featureReady(){return active(Minecraft.getInstance())&&features!=null&&System.nanoTime()-featureReceived<6_000_000_000L;}
    static long sharedRevision(){return featureReady()?colorRevision:0;}
    static boolean sharedViewContains(int layer,int x,int z,int radius){return featureReady()&&features.layer()==layer&&Math.abs((long)x-features.cx())+radius<=features.radius()+4L&&Math.abs((long)z-features.cz())+radius<=features.radius()+4L;}
    static boolean sharing(){return featureReady()&&features.sharing();}
    static boolean truncated(){return featureReady()&&features.truncated();}
    static List<FeaturePayload.Status> statuses(){return featureReady()?features.team():List.of();}
    static List<FeaturePayload.Ping> pings(){return featureReady()?features.pings():List.of();}
    static FeaturePayload sharedData(int layer){return featureReady()&&features.sharing()&&features.layer()==layer?features:null;}
    static Exploration.Terrain terrain(Exploration local,int layer,int x,int z){var t=local.terrain(x,z);if(t!=null)return t;return featureReady()&&features.sharing()&&features.layer()==layer?features.terrain().get(FeaturePayload.key(x,z)):null;}
    static int color(Exploration local,int layer,int x,int z){int c=local.color(x,z);if(c!=0)return c;return featureReady()&&features.sharing()&&features.layer()==layer?features.colors().getOrDefault(FeaturePayload.key(x,z),0):0;}
    static void request(int layer,int x,int z,int radius){action(8,ActionPayload.NONE,x,z,layer+":"+clamp(radius,32,256));}
    static String layerName(int layer){return layer==SURFACE?"Поверхность":"Y "+layer*16+"…"+(layer*16+15);}
    static boolean overlaysReady(){return active(Minecraft.getInstance())&&overlay!=null&&System.nanoTime()-overlayReceived<6_000_000_000L;}
    static List<OverlayPayload.Point> points(){return overlaysReady()?overlay.points():List.of();}
    static List<OverlayPayload.Zone> zones(){return overlaysReady()?overlay.zones():List.of();}
    static List<TeamPayload.Member> members(){return active(Minecraft.getInstance())?packet.members():List.of();}
    static List<TeamPayload.Mark> shared(){return active(Minecraft.getInstance())?packet.marks():List.of();}
    static List<TeamPayload.Mark> personal(){return localMarks==null?List.of():localMarks.all();}
    static void action(int op,UUID id,int x,int z,String label){
        if(active(Minecraft.getInstance())&&ClientPlayNetworking.canSend(ActionPayload.TYPE))ClientPlayNetworking.send(new ActionPayload(scope,op,id,x,z,label));
        else notice("Серверный мост недоступен.");
    }
    static void notice(String msg){var p=Minecraft.getInstance().player;if(p!=null)p.sendSystemMessage(Component.literal("LandMap: "+msg));}
    private static void draw(GuiGraphicsExtractor g) {
        Minecraft mc=Minecraft.getInstance();
        if(!active(mc)||map==null||mc.gui.screen()!=null)return;
        if(!MapSettings.hud){WorldWaypoints.draw(g,mc);return;}
        int margin=MapSettings.hudMargin;
        int size=Math.min(MapSettings.size,Math.min(g.guiWidth()-margin*2,g.guiHeight()-margin*2-36));
        if(size<48)return;
        int left=(MapSettings.corner&1)==0?g.guiWidth()-size-margin:margin,top=MapSettings.corner<2?margin:Math.max(margin,g.guiHeight()-size-64-margin),mid=size/2;
        double cx=mc.player.blockPosition().getX()/4.0,cz=mc.player.blockPosition().getZ()/4.0,scale=(double)MapSettings.hudRange/size;
        boolean circle=MapSettings.circle;
        for(int row=-2;row<size+2;row++){int inset=circle?MapGeometry.inset(row+2,size+4):0;g.fill(left-2+inset,top+row,left+size+2-inset,top+row+1,MapTheme.LINE);}
        for(int row=0;row<size;row++){int inset=circle?MapGeometry.inset(row,size):0;g.fill(left+inset,top+row,left+size-inset,top+row+1,FOG);}
        HUD.draw(g,map,currentLayer,cx,cz,scale,left,top,size,size,circle);
        if(MapSettings.zones)for(var z:zones()){
            if(currentLayer!=SURFACE&&(z.y2()<currentLayer*16||z.y1()>currentLayer*16+15))continue;
            int x1=MapGeometry.pixel(cx,cell(z.x1()),size,scale),x2=MapGeometry.pixel(cx,cell(z.x2())+1,size,scale);
            int y1=MapGeometry.pixel(cz,cell(z.z1()),size,scale),y2=MapGeometry.pixel(cz,cell(z.z2())+1,size,scale);
            int color=OverlayPayload.zoneColor(z.kind());
            for(int y=Math.max(0,y1);y<=Math.min(size-1,y2);y++){
                int inset=circle?MapGeometry.inset(y,size):0;
                if(y==y1||y==y2){int a=Math.max(inset,x1),e=Math.min(size-inset,x2+1);if(a<e)g.fill(left+a,top+y,left+e,top+y+1,color);}
                else {if(MapGeometry.visible(x1,y,size,circle))g.fill(left+x1,top+y,left+x1+1,top+y+1,color);if(MapGeometry.visible(x2,y,size,circle))g.fill(left+x2,top+y,left+x2+1,top+y+1,color);}
            }
        }
        for(var p:points())if(onLayer(p.y()))hudMark(g,left,top,size,cx,cz,scale,p.x(),p.z(),OverlayPayload.pointColor(p.kind()),false,2);
        for(var p:personal())if(onLayer(p.y()))hudMark(g,left,top,size,cx,cz,scale,p.x(),p.z(),MapTheme.PERSONAL,true,0);
        for(var p:shared())if(onLayer(p.y()))hudMark(g,left,top,size,cx,cz,scale,p.x(),p.z(),MapTheme.TEAM,true,1);
        for(var p:pings())if(onLayer(p.y()))hudMark(g,left,top,size,cx,cz,scale,p.x(),p.z(),MapTheme.PING,true,3);
        for(var p:members())if(onLayer((int)Math.floor(p.y())))hudMark(g,left,top,size,cx,cz,scale,(int)Math.floor(p.x()),(int)Math.floor(p.z()),ALLY,true,2);
        MapTheme.diamond(g,left+mid,top+mid,6,0xff131a20);
        MapTheme.player(g,left+mid,top+mid,mc.player.getYRot(),MapTheme.TEXT);
        if(MapSettings.hudCompass){MapTheme.rounded(g,left+mid-6,top+4,12,12,0xd518222a);MapTheme.center(g,mc.font,"N",left+mid-6,top+6,12,MapTheme.TEXT);}
        String layer= currentLayer==SURFACE?"Поверхность":"Y "+currentLayer*16;
        MapTheme.rounded(g,left,top+size+4,size,MapSettings.showCoordinates?25:13,0xe518222a);
        MapTheme.center(g,mc.font,layer,left,top+size+7,size,MapTheme.TEXT);
        if(MapSettings.showCoordinates)MapTheme.center(g,mc.font,mc.player.blockPosition().getX()+" / "+mc.player.blockPosition().getY()+" / "+mc.player.blockPosition().getZ(),left,top+size+18,size,MapTheme.MUTED);
        WorldWaypoints.draw(g,mc);
    }
    private static boolean onLayer(int y){return currentLayer==SURFACE||Math.floorDiv(y,16)==currentLayer;}
    private static void hudMark(GuiGraphicsExtractor g,int left,int top,int size,double cx,double cz,double scale,int bx,int bz,int color,boolean edge,int kind){
        double x=MapGeometry.pixel(cx,cell(bx)+.5,size,scale)-size/2.0,y=MapGeometry.pixel(cz,cell(bz)+.5,size,scale)-size/2.0;
        double distance=MapSettings.circle?Math.hypot(x,y):Math.max(Math.abs(x),Math.abs(y)),r=size/2.0-4;
        if(distance>r){if(!edge)return;x*=r/distance;y*=r/distance;}
        int px=left+(int)Math.round(size/2.0+x),py=top+(int)Math.round(size/2.0+y);
        MapTheme.symbol(g,px,py,kind,color);
    }
}
