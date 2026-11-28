package dev.landminimap;
import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
/** Bounded cached horizontal runs. Never persists or reuses expired clan colors. */
final class MapRaster {
    private record Key(Exploration map,long revision,long shared,int layer,double cx,double cz,double scale,int w,int h,boolean circle,int mode){}
    private record Run(int x,int y,int end,int color){}
    private Key key;
    private List<Run> runs=List.of();
    private int cols,rows;
    void invalidate(){key=null;runs=List.of();}
    void draw(GuiGraphicsExtractor g,Exploration map,int layer,double cx,double cz,double scale,int left,int top,int w,int h,boolean circle){
        Key next=new Key(map,map.revision(),LandMinimap.sharedRevision(),layer,cx,cz,scale,w,h,circle,MapSettings.mode);
        if(!next.equals(key)){
            cols=Math.min(256,w);rows=Math.min(256,h);List<Run> fresh=new ArrayList<>();
            for(int y=0;y<rows;y++){
                int x=0;
                while(x<cols){int color=sample(next,x,y),end=x+1;while(end<cols&&sample(next,end,y)==color)end++;if(color!=0)fresh.add(new Run(x,y,end,color));x=end;}
            }
            key=next;runs=List.copyOf(fresh);
        }
        for(Run r:runs)g.fill(left+r.x*w/cols,top+r.y*h/rows,left+r.end*w/cols,top+(r.y+1)*h/rows,r.color);
    }
    private int sample(Key k,int x,int y){
        if(k.circle&&!MapGeometry.visible(x,y,cols,true))return 0;
        int a=(int)Math.floor(MapGeometry.cell(k.cx,(x+.5)*k.w/cols,k.w,k.scale)),b=(int)Math.floor(MapGeometry.cell(k.cz,(y+.5)*k.h/rows,k.h,k.scale));
        int color=LandMinimap.color(k.map,k.layer,a,b);
        if(color==0)return LandMinimap.FOG;
        Exploration.Terrain t=k.map.terrain(a,b);
        if(t==null)return color; // Legacy/shared cells have no height or biome metadata.
        if(t.water())return 0xff345fbd;
        if(k.mode==1){int h=(int)MapGeometry.clamp((t.y()+64)*255.0/384,0,255);return 0xff000000|(h<<16)|((h*3/4+32)<<8)|(255-h/2);}
        if(k.mode==2){int hash=t.biome().hashCode();return 0xff000000|((64+(hash&127))<<16)|((80+((hash>>>8)&127))<<8)|(64+((hash>>>16)&127));}
        Exploration.Terrain north=k.map.terrain(a,b-1);
        if(north==null)return color;
        double shade=MapGeometry.clamp(1+(t.y()-north.y())*.035,.72,1.22);
        int r=(int)Math.min(255,((color>>>16)&255)*shade),g=(int)Math.min(255,((color>>>8)&255)*shade),bl=(int)Math.min(255,(color&255)*shade);
        return 0xff000000|(r<<16)|(g<<8)|bl;
    }
}
