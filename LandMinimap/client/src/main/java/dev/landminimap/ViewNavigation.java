package dev.landminimap;
import java.util.*;
/** Pure navigation state and bounded history. Coordinates are four-block cells. */
final class ViewNavigation {
    static final double LIMIT=7500000;
    record View(double x,double z,double scale,int layer){}
    record Destination(int x,int z,Integer y){}
    static View bounded(View v,double max){return new View(MapGeometry.clamp(v.x,-LIMIT,LIMIT),MapGeometry.clamp(v.z,-LIMIT,LIMIT),MapGeometry.clamp(v.scale,.125,max),v.layer);}
    static View anchor(View from,double px,double py,double w,double h,double scale,double max){
        scale=MapGeometry.clamp(scale,.125,max);
        return bounded(new View(MapGeometry.anchor(from.x,px,w,from.scale,scale),MapGeometry.anchor(from.z,py,h,from.scale,scale),scale,from.layer),max);
    }
    static View step(View from,View to,double dt,boolean smooth){
        double f=smooth?1-Math.exp(-Math.max(0,Math.min(.1,dt))*15):1;
        double x=from.x+(to.x-from.x)*f,z=from.z+(to.z-from.z)*f,scale=from.scale+(to.scale-from.scale)*f;
        if(Math.hypot(to.x-x,to.z-z)<Math.max(.001,to.scale*.12)&&Math.abs(to.scale-scale)<.0003)return to;
        return new View(x,z,scale,to.layer);
    }
    static boolean same(View a,View b){return a.layer==b.layer&&Math.abs(a.scale-b.scale)<.0001&&Math.hypot(a.x-b.x,a.z-b.z)<.001;}
    static Destination parse(String input){
        String[] p=input.strip().split("[,;\\s]+");if(p.length!=2&&p.length!=3)return null;
        try{int x=Integer.parseInt(p[0]),z=Integer.parseInt(p[p.length-1]);Integer y=p.length==3?Integer.valueOf(p[1]):null;
            return Math.abs((long)x)<=30000000&&Math.abs((long)z)<=30000000&&(y==null||Math.abs((long)y)<=4096)?new Destination(x,z,y):null;
        }catch(NumberFormatException e){return null;}
    }
    static boolean requestDue(long now,long last,boolean changed){long elapsed=now-last;return elapsed>=2_000_000_000L||changed&&elapsed>=550_000_000L;}
    static final class History {
        private final ArrayDeque<View> back=new ArrayDeque<>(),forward=new ArrayDeque<>();
        void remember(View view){if(back.isEmpty()||!same(back.peekLast(),view)){if(back.size()==24)back.removeFirst();back.addLast(view);}forward.clear();}
        View back(View current){if(back.isEmpty())return null;forward.addLast(current);return back.removeLast();}
        View forward(View current){if(forward.isEmpty())return null;back.addLast(current);return forward.removeLast();}
        boolean canBack(){return !back.isEmpty();}boolean canForward(){return !forward.isEmpty();}
    }
}
