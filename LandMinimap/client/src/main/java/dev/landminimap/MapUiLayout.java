package dev.landminimap;
/** Pure layout calculations, shared by rendering and input. */
record MapUiLayout(int left,int top,int mapW,int mapH,int panelX,int panelW,int panelH,int bodyTop,int bodyBottom,int footerTop,boolean compact) {
    static MapUiLayout of(int width,int height,boolean panel){
        boolean shortScreen=height<160;
        int gap=shortScreen?4:6,top=shortScreen?26:32,footer=Math.max(top+16,height-(shortScreen?15:26));
        boolean compact=width<380||shortScreen;
        int panelW=panel&&width>=160?Math.min(width-72,Math.min(208,Math.max(width<300?108:152,width*2/5))):0;
        panel=panelW>0;
        int mapW=Math.max(16,width-gap*2-(panel?panelW+gap:0));
        int panelX=gap+mapW+gap,bodyTop=top+(shortScreen?30:42);
        return new MapUiLayout(gap,top,mapW,Math.max(16,footer-top-gap),panelX,panelW,Math.max(16,footer-top-gap),bodyTop,Math.max(bodyTop,footer-gap-2),footer,compact);
    }
    int right(){return left+mapW;}
    int bottom(){return top+mapH;}
    boolean mapContains(double x,double y){return x>=left&&x<right()&&y>=top&&y<bottom();}
    boolean panelContains(double x,double y){return panelW>0&&x>=panelX&&x<panelX+panelW&&y>=top&&y<top+panelH;}
    int rowStep(boolean comfortable){return top==26?18:comfortable?26:22;}
    int tabHeight(){return top==26?12:18;}
    static int scrollLimit(int content,int available){int rows=Math.max(1,Math.max(0,available)/20);return Math.max(0,content-rows*20);}
    static int clampScroll(int offset,int content,int available){return Math.max(0,Math.min((Math.max(0,offset)/20)*20,scrollLimit(content,available)));}
}
