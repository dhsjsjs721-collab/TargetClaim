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
            old.visit(-65,64,0xff445566);old.flush();
            Exploration restored=new Exploration(dir);restored.prepare(-65,64,0);
            check(restored.color(-65,64)==0xff445566,"negative-coordinate round trip");
            System.out.println("PASS: 6 geometry and legacy cache checks + persistence round trip");
        }finally{try(var stream=Files.walk(dir)){for(Path p:stream.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}}
    }
}
