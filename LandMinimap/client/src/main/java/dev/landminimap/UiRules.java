package dev.landminimap;
import java.util.Locale;
import java.util.function.ToIntFunction;
final class UiRules {
    static String fit(String text,int width,ToIntFunction<String> measure){
        if(width<=0)return "";if(measure.applyAsInt(text)<=width)return text;
        if(measure.applyAsInt("…")>width)return "";
        int end=text.length();while(end>0&&measure.applyAsInt(text.substring(0,end)+"…")>width)end=text.offsetByCodePoints(end,-1);
        return text.substring(0,end)+"…";
    }
    static String normalize(String value){return value.strip().toLowerCase(Locale.ROOT).replace('ё','е');}
    static int integer(String value,int fallback,int min,int max){try{return Math.max(min,Math.min(max,Integer.parseInt(value)));}catch(RuntimeException e){return fallback;}}
    static double linear(int value){double c=value/255.0;return c<=.04045?c/12.92:Math.pow((c+.055)/1.055,2.4);}
    static double luminance(int color){return .2126*linear((color>>>16)&255)+.7152*linear((color>>>8)&255)+.0722*linear(color&255);}
    static double contrast(int a,int b){double x=luminance(a),y=luminance(b);return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);}
    static int limit(int content,int available,int step){return Math.max(0,content-Math.max(1,available/step)*step);}
    static int scroll(int offset,int content,int available,int step){return Math.min(Math.max(0,offset)/step*step,limit(content,available,step));}
}
