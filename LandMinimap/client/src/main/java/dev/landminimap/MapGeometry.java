package dev.landminimap;
final class MapGeometry {
    static double clamp(double x,double low,double high){return Math.max(low,Math.min(high,x));}
    static double cell(double center,double pixel,double extent,double scale){return center+(pixel-extent/2)*scale;}
    static int pixel(double center,double cell,double extent,double scale){return (int)Math.floor((cell-center)/scale+extent/2);}
    static double anchor(double center,double pixel,double extent,double oldScale,double newScale){return clamp(center+(pixel-extent/2)*(oldScale-newScale),-7500000,7500000);}
    static int inset(int row,int size){double r=size/2.0,dy=row+.5-r;return Math.max(0,(int)Math.ceil(r-Math.sqrt(Math.max(0,r*r-dy*dy))-.5));}
    static boolean visible(int x,int y,int size,boolean circle){return x>=0&&y>=0&&x<size&&y<size&&(!circle||(x>=inset(y,size)&&x<size-inset(y,size)));}
}
