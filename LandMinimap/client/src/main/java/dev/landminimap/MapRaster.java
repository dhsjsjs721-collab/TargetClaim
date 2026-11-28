package dev.landminimap;
import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import com.mojang.blaze3d.systems.RenderSystem;
/** Bounded cached horizontal runs. Never persists or reuses expired clan colors. */
final class MapRaster {
    private record Key(Exploration map,long revision,long shared,int layer,double cx,double cz,double scale,int w,int h,boolean circle,int mode){}
    private static final int LIMIT=512;
    private final Identifier textureId;
    private final int[] pixels=new int[LIMIT*LIMIT];
    private Key key;
    private DynamicTexture texture;
    private boolean uploadPending,gpuFailed;
    private int cols,rows;
    MapRaster(String name){textureId=Identifier.fromNamespaceAndPath("landminimap","runtime/"+name);}
    void invalidate(){key=null;uploadPending=true;}
    void draw(GuiGraphicsExtractor g,Exploration map,int layer,double cx,double cz,double scale,int left,int top,int w,int h,boolean circle){
        Key next=new Key(map,map.revision(),LandMinimap.sharedRevision(),layer,cx,cz,scale,w,h,circle,MapSettings.mode);
        if(!next.equals(key)){
            cols=Math.min(LIMIT,w);rows=Math.min(LIMIT,h);
            for(int y=0;y<rows;y++)for(int x=0;x<cols;x++)pixels[y*LIMIT+x]=sample(next,x,y);
            key=next;uploadPending=true;
        }
        if(MapSettings.gpu&&!gpuFailed&&RenderSystem.isOnRenderThread()){
            try{
                if(texture==null){texture=new DynamicTexture("LandMinimap",LIMIT,LIMIT,true);Minecraft.getInstance().getTextureManager().register(textureId,texture);uploadPending=true;}
                if(uploadPending){
                    var image=texture.getPixels();
                    for(int y=0;y<rows;y++)for(int x=0;x<cols;x++)image.setPixel(x,y,pixels[y*LIMIT+x]);
                    texture.upload();uploadPending=false;
                }
                g.blit(RenderPipelines.GUI_TEXTURED,textureId,left,top,0,0,w,h,cols,rows,LIMIT,LIMIT);
                return;
            }catch(RuntimeException|LinkageError error){gpuFailed=true;try{Minecraft.getInstance().getTextureManager().release(textureId);}catch(RuntimeException ignored){}texture=null;}
        }
        for(int y=0;y<rows;y++){int x=0;while(x<cols){int color=pixels[y*LIMIT+x],end=x+1;while(end<cols&&pixels[y*LIMIT+end]==color)end++;if(color!=0)g.fill(left+x*w/cols,top+y*h/rows,left+end*w/cols,top+(y+1)*h/rows,color);x=end;}}
    }
    private int sample(Key k,int x,int y){
        if(k.circle&&!MapGeometry.visible(x,y,cols,true))return 0;
        int a=(int)Math.floor(MapGeometry.cell(k.cx,(x+.5)*k.w/cols,k.w,k.scale)),b=(int)Math.floor(MapGeometry.cell(k.cz,(y+.5)*k.h/rows,k.h,k.scale));
        int color=LandMinimap.color(k.map,k.layer,a,b);
        if(color==0){
            int x0=(int)Math.floor(MapGeometry.cell(k.cx,x*(double)k.w/cols,k.w,k.scale)),x1=(int)Math.ceil(MapGeometry.cell(k.cx,(x+1.0)*k.w/cols,k.w,k.scale));
            int z0=(int)Math.floor(MapGeometry.cell(k.cz,y*(double)k.h/rows,k.h,k.scale)),z1=(int)Math.ceil(MapGeometry.cell(k.cz,(y+1.0)*k.h/rows,k.h,k.scale));
            search:for(int z=z0;z<Math.min(z1,z0+8);z++)for(int cx=x0;cx<Math.min(x1,x0+8);cx++){int found=LandMinimap.color(k.map,k.layer,cx,z);if(found!=0){a=cx;b=z;color=found;break search;}}
        }
        if(color==0)return LandMinimap.FOG;
        Exploration.Terrain t=LandMinimap.terrain(k.map,k.layer,a,b);
        if(t==null)return color; // Legacy/shared cells have no height or biome metadata.
        if(t.water())return 0xff345fbd;
        if(k.mode==1){int h=(int)MapGeometry.clamp((t.y()+64)*255.0/384,0,255);return 0xff000000|(h<<16)|((h*3/4+32)<<8)|(255-h/2);}
        if(k.mode==2){int hash=t.biome().hashCode();return 0xff000000|((64+(hash&127))<<16)|((80+((hash>>>8)&127))<<8)|(64+((hash>>>16)&127));}
        Exploration.Terrain north=LandMinimap.terrain(k.map,k.layer,a,b-1);
        if(north==null)return color;
        double shade=MapGeometry.clamp(1+(t.y()-north.y())*.035,.72,1.22);
        int r=(int)Math.min(255,((color>>>16)&255)*shade),g=(int)Math.min(255,((color>>>8)&255)*shade),bl=(int)Math.min(255,(color&255)*shade);
        return 0xff000000|(r<<16)|(g<<8)|bl;
    }
}
