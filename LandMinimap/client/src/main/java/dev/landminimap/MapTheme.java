package dev.landminimap;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Font;
import java.util.*;
/** Minimal charcoal interface. All markers use shape as well as color. */
final class MapTheme {
    static final int BG=0xff101419,PANEL=0xff181e25,SURFACE=0xff222b34,LINE=0xff35414b,TEXT=0xffe6edf2,MUTED=0xff9caebb,ACCENT=0xff79d5bc,ACTIVE=0xff29483f,HOVER=0xff303e48,DANGER=0xfff18d88,FOG=0xff141c22;
    static final int PERSONAL=0xffe9bf78,TEAM=0xff7bbce8,ALLY=0xff7cdbb0,PING=0xfff19b75;
    static String fit(Font font,String value,int limit){
        if(limit<=0)return "";if(font.width(value)<=limit)return value;
        String suffix="…";int end=value.length();while(end>0&&font.width(value.substring(0,end)+suffix)>limit)end=value.offsetByCodePoints(end,-1);
        return font.width(suffix)>limit?"":value.substring(0,end)+suffix;
    }
    static void text(GuiGraphicsExtractor g,Font font,String value,int x,int y,int w,int color){g.text(font,fit(font,value,w),x,y,color,false);}
    static void center(GuiGraphicsExtractor g,Font font,String value,int x,int y,int w,int color){String s=fit(font,value,w-4);g.text(font,s,x+(w-font.width(s))/2,y,color,false);}
    static void rounded(GuiGraphicsExtractor g,int x,int y,int w,int h,int color){
        if(w<=0||h<=0)return;if(w<5||h<5){g.fill(x,y,x+w,y+h,color);return;}
        g.fill(x+2,y,x+w-2,y+1,color);g.fill(x+1,y+1,x+w-1,y+2,color);g.fill(x,y+2,x+w,y+h-2,color);g.fill(x+1,y+h-2,x+w-1,y+h-1,color);g.fill(x+2,y+h-1,x+w-2,y+h,color);
    }
    static void button(GuiGraphicsExtractor g,Font font,int x,int y,int w,int h,String label,boolean active,boolean hover,boolean enabled,boolean danger){
        rounded(g,x,y,w,h,active?ACTIVE:hover&&enabled?HOVER:SURFACE);
        if(active)g.fill(x+2,y+3,x+3,y+h-3,ACCENT);
        center(g,font,label,x,y+(h-8)/2,w,!enabled?0xff697680:danger?DANGER:active?ACCENT:TEXT);
    }
    static void diamond(GuiGraphicsExtractor g,int x,int y,int r,int color){for(int i=-r;i<=r;i++){int a=r-Math.abs(i);g.fill(x-a,y+i,x+a+1,y+i+1,color);}}
    static void symbol(GuiGraphicsExtractor g,int x,int y,int kind,int color){
        diamond(g,x,y,4,0xff11171c);
        switch(kind){
            case 0 -> diamond(g,x,y,2,color);
            case 1 -> {g.fill(x-2,y-2,x+3,y+3,color);g.fill(x,y,x+1,y+1,BG);}
            case 2 -> {g.fill(x-2,y-1,x+3,y+2,color);g.fill(x-1,y-2,x+2,y+3,color);}
            case 3 -> {g.fill(x,y-3,x+1,y+1,color);g.fill(x,y+2,x+1,y+3,color);}
            default -> diamond(g,x,y,2,color);
        }
    }
    static void player(GuiGraphicsExtractor g,int x,int y,double yaw,int color){
        double angle=Math.toRadians(yaw);double dx=-Math.sin(angle),dy=Math.cos(angle);
        // 11px raster arrow: forward tip, two wings and recessed tail.
        double ax=dx*5,ay=dy*5,bx=-dx*3-dy*3,by=-dy*3+dx*3,cx=-dx*3+dy*3,cy=-dy*3-dx*3;
        for(int j=-6;j<=6;j++)for(int i=-6;i<=6;i++){
            double p=(bx-ax)*(j-ay)-(by-ay)*(i-ax),q=(cx-bx)*(j-by)-(cy-by)*(i-bx),r=(ax-cx)*(j-cy)-(ay-cy)*(i-cx);
            if((p>=0&&q>=0&&r>=0||p<=0&&q<=0&&r<=0)&&i*dx+j*dy>=-2.8)g.fill(x+i,y+j,x+i+1,y+j+1,color);
        }
    }
}
