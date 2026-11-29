package dev.unified.test;
import java.util.Locale;
final class TestPolicy {
    enum Role { GATEWAY, SANDBOX, INVALID }
    static Role role(String raw){if(raw==null)return Role.INVALID;return switch(raw.toLowerCase(Locale.ROOT)){case "gateway"->Role.GATEWAY;case "sandbox"->Role.SANDBOX;default->Role.INVALID;};}
    static boolean serverName(String v){return v!=null&&v.matches("[a-zA-Z0-9_-]{1,32}");}
    static boolean sandbox(Role role,boolean acknowledged,String configured,String actual){return role==Role.SANDBOX&&acknowledged&&configured!=null&&configured.startsWith("land_test")&&configured.equals(actual);}
    static int mode(String arg){return switch(arg.toLowerCase(Locale.ROOT)){case "0","survival"->0;case "1","creative"->1;case "2","adventure"->2;case "3","spectator"->3;default->-1;};}
    static long nextSlot(long now,long interval){return Math.floorDiv(now,interval)*interval+interval;}
    static boolean mayStart(long now,long last,long cooldown){return last==0||now-last>=cooldown;}
}
