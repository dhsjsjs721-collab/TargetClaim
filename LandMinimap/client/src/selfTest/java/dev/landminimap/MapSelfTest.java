package dev.landminimap;
import java.io.*;
import java.nio.file.*;
import java.util.Comparator;
public final class MapSelfTest {
    private static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    public static void main(String[] args)throws Exception{
        double before=MapGeometry.cell(-123.75,177,300,1.25);
        double center=MapGeometry.anchor(-123.75,177,300,1.25,.45);
        check(Math.abs(before-MapGeometry.cell(center,177,300,.45))<1e-9,"cursor anchor");
        check(MapGeometry.visible(54,54,108,true)&&!MapGeometry.visible(0,0,108,true),"circle mask");
        check(MapGeometry.visible(0,0,108,false),"square mask");
        check(MapGeometry.pixel(0,-2,100,.5)==46,"negative projection");
        Path dir=Files.createTempDirectory("landmap-test");
        try{
            try(DataOutputStream out=new DataOutputStream(Files.newOutputStream(dir.resolve("-1_-1.bin")))){
                out.writeInt(0x4C4D0100);for(int i=0;i<4096;i++)out.writeInt(i==4095?0xff112233:0);
            }
            Exploration old=new Exploration(dir);old.prepare(-1,-1,1);
            check(old.color(-1,-1)==0xff112233,"legacy region");
            check(old.color(0,0)==0,"unknown remains empty");
            check(old.terrain(-1,-1)==null,"legacy metadata unknown");
            old.visit(-65,64,0xff445566,new Exploration.Terrain(-42,"minecraft:river",true));old.flush();
            Exploration restored=new Exploration(dir);restored.prepare(-65,64,0);
            check(restored.color(-65,64)==0xff445566,"negative-coordinate round trip");
            check(restored.terrain(-65,64).equals(new Exploration.Terrain(-42,"minecraft:river",true)),"metadata round trip");
            Exploration strict=new Exploration(dir,true);strict.prepare(-1,-1,1);
            check(strict.color(-1,-1)==0,"unverified legacy surface must remain hidden");
            check(Files.exists(dir.resolve("-1_-1.bin")),"legacy file preserved");
            check(Files.exists(dir.resolve("-2_1.lmr")),"packed file saved");
            strict.prepare(-65,64,0);check(strict.color(-65,64)==0xff445566,"verified packed cell");
            Files.write(dir.resolve("-2_1.lmr"),new byte[]{1,2,3});
            Exploration broken=new Exploration(dir);broken.prepare(-65,64,0);
            check(broken.color(-65,64)==0,"bad packed cache fails closed");
            broken.visit(-65,64,0xff000000);broken.flush();
            check(Files.size(dir.resolve("-2_1.lmr"))==3,"damaged data preserved");
            int layouts=0;
            for(int w:new int[]{160,240,320,480,640,960,1920})for(int h:new int[]{120,180,240,360,720,1080})for(boolean panel:new boolean[]{true,false}){
                MapUiLayout ui=MapUiLayout.of(w,h,panel);
                check(ui.left()>=0&&ui.right()<=w&&ui.top()>=0&&ui.bottom()<=h,"viewport bounds "+w+"x"+h);
                check(ui.bottom()<ui.footerTop()&&ui.footerTop()<h,"footer separation");
                check(!ui.mapContains(ui.right(),ui.top())&&ui.mapContains(ui.left(),ui.top()),"map hit test");
                if(panel){check(ui.panelX()>ui.right()&&ui.panelX()+ui.panelW()<=w,"panel separation");check(ui.panelContains(ui.panelX(),ui.top()),"panel hit test");}
                else check(ui.panelW()==0&&!ui.panelContains(ui.panelX(),ui.top()),"collapsed panel");
                layouts++;
            }
            check(MapUiLayout.clampScroll(999,200,55)==160,"last row reachable");
            check(MapUiLayout.clampScroll(-20,200,55)==0,"scroll lower bound");
            check(MapUiLayout.clampScroll(39,200,55)==20,"row-aligned scrolling");
            check(MapUiLayout.scrollLimit(40,80)==0,"no scrolling needed");
            int usability=0;
            for(int w:new int[]{160,240,320,480,640,960,1920})for(int h:new int[]{120,160,180,240,360,720,1080})for(boolean comfort:new boolean[]{true,false}){
                MapUiLayout ui=MapUiLayout.of(w,h,true);int step=ui.rowStep(comfort);
                check(ui.bodyBottom()-ui.bodyTop()>=step-2,"one complete row "+w+"x"+h);
                check(ui.panelX()+ui.panelW()<=w&&ui.mapW()>=48,"map and sidebar fit");
                check(UiRules.scroll(9999,step*9,ui.bodyBottom()-ui.bodyTop(),step)%step==0,"aligned scroll");usability++;
            }
            check(UiRules.contrast(0xffe6edf2,0xff222b34)>=7,"main text contrast");
            check(UiRules.contrast(0xffb1c0ca,0xff303e48)>=4.5,"secondary hover contrast");
            check(UiRules.contrast(0xff79d5bc,0xff29483f)>=4.5,"active text contrast");
            check(UiRules.contrast(0xfff18d88,0xff222b34)>=4.5,"danger text contrast");
            check(UiRules.fit("А😀Б",2,v->v.codePointCount(0,v.length())).equals("А…"),"Unicode-safe fitting");
            check(UiRules.fit("длинное",0,String::length).isEmpty(),"zero width");
            check(UiRules.normalize("  ЁЛКА ").equals("елка"),"Cyrillic search");
            check(UiRules.integer("oops",108,72,180)==108,"bad setting fallback");
            check(UiRules.integer("999",108,72,180)==180,"setting bounds");
            var start=new ViewNavigation.View(-123.75,52.5,1,10000);
            var goal=ViewNavigation.anchor(start,177,81,300,200,.4,4);
            check(Math.abs(MapGeometry.cell(start.x(),177,300,1)-MapGeometry.cell(goal.x(),177,300,goal.scale()))<1e-9,"navigation anchor X");
            check(Math.abs(MapGeometry.cell(start.z(),81,200,1)-MapGeometry.cell(goal.z(),81,200,goal.scale()))<1e-9,"navigation anchor Z");
            var mid=ViewNavigation.step(start,goal,.016,true);
            check(Math.abs(MapGeometry.cell(start.x(),177,300,1)-MapGeometry.cell(mid.x(),177,300,mid.scale()))<1e-9,"animated anchor");
            check(mid.scale()<start.scale()&&mid.scale()>goal.scale(),"easing");
            check(ViewNavigation.step(start,goal,.016,false).equals(goal),"reduced motion");
            var done=start;for(int i=0;i<200;i++)done=ViewNavigation.step(done,goal,.016,true);
            check(done.equals(goal),"settled camera");
            check(ViewNavigation.anchor(start,0,0,300,200,.001,4).scale()==.125,"zoom bound");
            check(ViewNavigation.bounded(new ViewNavigation.View(8e6,-8e6,8,0),4).x()==7500000,"world bounds");
            check(ViewNavigation.parse("-150 64 320").equals(new ViewNavigation.Destination(-150,320,64)),"XYZ");
            check(ViewNavigation.parse("100, -200").equals(new ViewNavigation.Destination(100,-200,null)),"XZ");
            check(ViewNavigation.parse("30000001 1")==null&&ViewNavigation.parse("x y")==null,"coordinate validation");
            var history=new ViewNavigation.History();history.remember(start);
            check(history.back(goal).equals(start)&&history.forward(start).equals(goal),"history roundtrip");
            history.back(goal);history.remember(start);check(!history.canForward(),"branch clears forward");
            check(!ViewNavigation.requestDue(549_000_000,0,true)&&ViewNavigation.requestDue(550_000_000,0,true),"request throttle");
            check(!ViewNavigation.requestDue(1_999_000_000,0,false)&&ViewNavigation.requestDue(2_000_000_000,0,false),"refresh");
            check(ViewNavigation.far(start,new ViewNavigation.View(5000,5000,1,0),300,200),"long distance snap");
            check(!ViewNavigation.far(start,new ViewNavigation.View(-100,60,1,0),300,200),"short distance easing");
            check(ViewNavigation.edge(150,100,0,0,300,200,9)==null,"onscreen pointer");
            var edge=ViewNavigation.edge(10000,100,0,0,300,200,9);
            check(edge.x()==291&&edge.y()==100,"offscreen pointer right");
            edge=ViewNavigation.edge(-10000,-10000,0,0,300,200,9);
            check(edge.x()>=9&&edge.x()<=291&&edge.y()>=9&&edge.y()<=191,"offscreen pointer diagonal");
            for(int i=0;i<100;i++)history.remember(new ViewNavigation.View(i,0,1,0));
            int back=0;while(history.canBack()){history.back(goal);back++;}check(back==24,"bounded history");
            System.out.println("PASS: 15 geometry/cache checks, "+layouts+" responsive layouts, 4 scroll checks, "+usability+" density layouts, 9 usability and 21 navigation checks");
        }finally{try(var stream=Files.walk(dir)){for(Path p:stream.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}}
    }
}
