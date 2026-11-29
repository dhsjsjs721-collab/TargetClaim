package dev.landminimap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import java.util.*;
final class WorldWaypoints {
    record Target(int x,int y,int z,String label,int color){}
    private static List<Target> targets(){
        List<Target> result=new ArrayList<>();
        for(var m:LandMinimap.personal())result.add(new Target(m.x(),m.y(),m.z(),m.label(),MapTheme.PERSONAL));
        for(var m:LandMinimap.shared())result.add(new Target(m.x(),m.y(),m.z(),m.label(),MapTheme.TEAM));
        for(var p:LandMinimap.pings())result.add(new Target(p.x(),p.y(),p.z(),p.label(),MapTheme.PING));
        for(var p:LandMinimap.points())result.add(new Target(p.x(),p.y(),p.z(),p.label(),OverlayPayload.pointColor(p.kind())));
        return result;
    }
    /** Native depth-tested geometry, no spawned entities or particles. */
    static void tick(Minecraft mc){
        if(!LandMinimap.waypoints||!LandMinimap.active(mc)||mc.player==null||mc.level==null)return;
        List<Target> marks=targets();
        marks.sort(Comparator.comparingDouble(m->Math.pow(m.x+.5-mc.player.getX(),2)+Math.pow(m.y+.5-mc.player.getY(),2)+Math.pow(m.z+.5-mc.player.getZ(),2)));
        try(var ignored=mc.collectPerTickGizmos()){
            int count=0;
            for(var m:marks){
                double x=m.x+.5,y=m.y+.1,z=m.z+.5,dx=x-mc.player.getX(),dy=y-mc.player.getY(),dz=z-mc.player.getZ();
                if(dx*dx+dy*dy+dz*dz>64*64||!mc.level.getChunkSource().hasChunk(Math.floorDiv(m.x,16),Math.floorDiv(m.z,16)))continue;
                if(count++>=8)break;
                var style=net.minecraft.gizmos.GizmoStyle.stroke(m.color,2f);
                net.minecraft.gizmos.Gizmos.cuboid(new net.minecraft.world.phys.AABB(x-.22,y,z-.22,x+.22,y+.44,z+.22),style);
                net.minecraft.gizmos.Gizmos.line(new net.minecraft.world.phys.Vec3(x,y+.44,z),new net.minecraft.world.phys.Vec3(x,y+1.6,z),m.color);
                net.minecraft.gizmos.Gizmos.billboardTextOverBlock(m.label,new net.minecraft.core.BlockPos(m.x,m.y+1,m.z),0,m.color,.025f);
            }
        }catch(RuntimeException ignored){/* A renderer without a gizmo collector still has the HUD labels. */}
    }
    static void draw(GuiGraphicsExtractor g,Minecraft mc){
        if(mc.player==null||mc.gui.screen()!=null||!LandMinimap.waypoints)return;
        List<Target> targets=targets();
        if(targets.isEmpty())return;
        var camera=mc.gameRenderer.mainCamera();var cameraPos=camera.position();
        int w=g.guiWidth(),h=g.guiHeight();if(w<100||h<90)return;
        targets.sort(Comparator.comparingDouble(t->Math.pow(t.x+.5-mc.player.getX(),2)+Math.pow(t.y+.5-mc.player.getEyeY(),2)+Math.pow(t.z+.5-mc.player.getZ(),2)));
        int shown=0;
        for(Target t:targets){
            if(shown>=8)break;
            double dx=t.x+.5-mc.player.getX(),dy=t.y+.5-mc.player.getEyeY(),dz=t.z+.5-mc.player.getZ();
            var forward=camera.forwardVector();
            double cx=t.x+.5-cameraPos.x,cy=t.y+.5-cameraPos.y,cz=t.z+.5-cameraPos.z;
            if(cx*forward.x()+cy*forward.y()+cz*forward.z()<=.2)continue;
            double distance=Math.sqrt(dx*dx+dy*dy+dz*dz);
            var projected=mc.gameRenderer.projectPointToScreen(new net.minecraft.world.phys.Vec3(t.x+.5,t.y+.5,t.z+.5));
            if(!Double.isFinite(projected.x)||!Double.isFinite(projected.y)||Math.abs(projected.x)>1||Math.abs(projected.y)>1)continue;
            int x=(int)Math.round((projected.x+1)*w/2.0),y=(int)Math.round((1-projected.y)*h/2.0);
            if(x<16||x>w-16||y<20||y>h-50)continue;
            String label=t.label+" "+(int)distance+"m";
            int tw=mc.font.width(label);int lx=LandMinimap.clamp(x-tw/2,3,Math.max(3,w-tw-3));
            MapTheme.diamond(g,x,y,3,t.color);
            MapTheme.rounded(g,lx-3,y-15,tw+6,13,0xe51a232b);MapTheme.text(g,mc.font,label,lx,y-12,tw,t.color);shown++;
        }
        Target nearest=targets.getFirst();
        double dx=nearest.x+.5-mc.player.getX(),dz=nearest.z+.5-mc.player.getZ();
        double angle=Math.toDegrees(Math.atan2(-dx,dz))-mc.player.getYRot();angle=((angle+540)%360)-180;
        String dir=Math.abs(angle)<12?"↑":angle>0?"→":"←";
        String label=dir+" "+nearest.label+" · "+(int)Math.hypot(dx,dz)+"m";
        g.text(mc.font,label,Math.max(2,(w-mc.font.width(label))/2),3,nearest.color,true);
    }
}
