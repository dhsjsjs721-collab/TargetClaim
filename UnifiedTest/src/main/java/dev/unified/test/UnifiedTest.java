package dev.unified.test;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.plugin.java.JavaPlugin;
import java.io.*;
import java.util.*;

public final class UnifiedTest extends JavaPlugin implements Listener {
    private TestPolicy.Role role=TestPolicy.Role.INVALID;
    private World sandbox;
    private TestEvents events;
    private String testServer,mainServer;
    private final Map<UUID,Long> transfers=new HashMap<>();
    private boolean requireAuth;
    @Override public void onEnable(){
        saveDefaultConfig();role=TestPolicy.role(getConfig().getString("role"));
        testServer=getConfig().getString("test-server","test");mainServer=getConfig().getString("main-server","survival");
        if(role==TestPolicy.Role.INVALID||!TestPolicy.serverName(testServer)||!TestPolicy.serverName(mainServer)||testServer.equals(mainServer)){disable("Invalid role or backend names");return;}
        boolean sandboxJar=getCommand("gm")!=null;
        if(sandboxJar!=(role==TestPolicy.Role.SANDBOX)){disable("Jar/role mismatch: use Gateway jar on production and Sandbox jar only on test");return;}
        requireAuth=role==TestPolicy.Role.GATEWAY||getConfig().getBoolean("sandbox.require-unified-auth");
        if(role==TestPolicy.Role.SANDBOX){
            String name=getConfig().getString("sandbox.world","land_test");
            // Never create or switch a production world. The default world MUST be a fresh dedicated test world.
            World first=Bukkit.getWorlds().isEmpty()?null:Bukkit.getWorlds().getFirst();
            if(first==null||!TestPolicy.sandbox(role,getConfig().getBoolean("sandbox.acknowledge-isolated-backend"),name,first.getName())){disable("Sandbox refused: use a separate backend with level-name=land_test and acknowledge isolation");return;}
            sandbox=first;
            events=new TestEvents(this,sandbox);events.initialize();
            Bukkit.getScheduler().runTaskTimer(this,events::tick,20L,20L);
        }
        getServer().getMessenger().registerOutgoingPluginChannel(this,"BungeeCord");
        Bukkit.getPluginManager().registerEvents(this,this);
        for(String name:List.of("test","gm","testevent","testkit","testfly","testheal","testtime","testweather")){
            PluginCommand command=getCommand(name);if(command!=null){command.setExecutor(this::command);command.setTabCompleter(this::complete);}
        }
    }
    private void disable(String why){getLogger().severe(why);Bukkit.getPluginManager().disablePlugin(this);}
    private boolean auth(Player p){
        if(!requireAuth)return true;
        Plugin a=Bukkit.getPluginManager().getPlugin("UnifiedAuth");
        if(a==null||!a.isEnabled())return false;
        try{return Boolean.TRUE.equals(a.getClass().getMethod("isAuthenticated",UUID.class).invoke(a,p.getUniqueId()));}
        catch(ReflectiveOperationException|RuntimeException e){return false;}
    }
    private boolean local(Player p){return role==TestPolicy.Role.SANDBOX&&sandbox!=null&&p.getWorld()==sandbox&&auth(p);}
    private void transfer(Player p,String server){
        if(!auth(p)){p.sendMessage("§cСначала завершите авторизацию.");return;}
        long now=System.currentTimeMillis();if(now-transfers.getOrDefault(p.getUniqueId(),0L)<3000)return;
        transfers.put(p.getUniqueId(),now);
        try{ByteArrayOutputStream bytes=new ByteArrayOutputStream();try(DataOutputStream out=new DataOutputStream(bytes)){out.writeUTF("Connect");out.writeUTF(server);}p.sendPluginMessage(this,"BungeeCord",bytes.toByteArray());p.sendMessage("§7Подключение к "+(server.equals(testServer)?"тестовой площадке":"основному серверу")+"…");}
        catch(IOException|RuntimeException e){p.sendMessage("§cПереход недоступен. Обратитесь к администрации.");}
    }
    private boolean command(CommandSender sender,Command command,String label,String[] args){
        if(!(sender instanceof Player p)){sender.sendMessage("Only players");return true;}
        if(!auth(p)){p.sendMessage("§cСначала завершите авторизацию.");return true;}
        String cmd=command.getName();
        if(cmd.equals("test")){
            if(role==TestPolicy.Role.GATEWAY){if(args.length==0)transfer(p,testServer);else p.sendMessage("§7/test");}
            else if(args.length==1&&Set.of("exit","leave","back").contains(args[0].toLowerCase(Locale.ROOT)))transfer(p,mainServer);
            else if(local(p)){p.teleport(sandbox.getSpawnLocation());p.sendMessage("§bTEST §8| §f/gm 1 · /testevent · /testkit · /test exit");}
            return true;
        }
        if(!local(p)){p.sendMessage("§7Эта команда доступна только на отдельном тестовом сервере. /test");return true;}
        if(cmd.equals("gm")){
            int n=args.length==1?TestPolicy.mode(args[0]):-1;
            if(n<0){p.sendMessage("§7/gm <0|1|2|3>");return true;}
            p.setGameMode(switch(n){case 0->GameMode.SURVIVAL;case 1->GameMode.CREATIVE;case 2->GameMode.ADVENTURE;default->GameMode.SPECTATOR;});
            p.sendMessage("§bTEST §8| §f"+p.getGameMode().name());return true;
        }
        if(cmd.equals("testkit")){
            for(ItemStack item:List.of(new ItemStack(Material.IRON_SWORD),new ItemStack(Material.IRON_PICKAXE),new ItemStack(Material.BREAD,32),new ItemStack(Material.TORCH,32),new ItemStack(Material.SHIELD)))
                for(ItemStack leftover:p.getInventory().addItem(item).values())sandbox.dropItemNaturally(p.getLocation(),leftover);
            p.sendMessage("§bTEST §8| §fТестовый набор выдан.");return true;
        }
        if(cmd.equals("testfly")){boolean enable=!p.getAllowFlight();if(p.getGameMode()==GameMode.CREATIVE||p.getGameMode()==GameMode.SPECTATOR){p.sendMessage("§7Полёт уже доступен в этом режиме.");return true;}p.setAllowFlight(enable);if(!enable)p.setFlying(false);p.sendMessage("§bTEST §8| §fПолёт: "+(enable?"вкл":"выкл"));return true;}
        if(cmd.equals("testheal")){var health=p.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH);p.setHealth(health==null?20:health.getValue());p.setFoodLevel(20);p.setSaturation(20);p.setFireTicks(0);return true;}
        if(cmd.equals("testtime")){if(args.length!=1||!Set.of("day","night").contains(args[0])){p.sendMessage("§7/testtime day|night");return true;}sandbox.setTime(args[0].equals("day")?1000:13000);return true;}
        if(cmd.equals("testweather")){if(args.length!=1||!Set.of("clear","rain","thunder").contains(args[0])){p.sendMessage("§7/testweather clear|rain|thunder");return true;}sandbox.setStorm(!args[0].equals("clear"));sandbox.setThundering(args[0].equals("thunder"));return true;}
        if(cmd.equals("testevent")){events.command(p,args);return true;}
        return true;
    }
    private List<String> complete(CommandSender sender,Command command,String alias,String[] args){
        if(!(sender instanceof Player p)||!auth(p))return List.of();
        if(command.getName().equals("test"))return role==TestPolicy.Role.SANDBOX&&args.length==1?List.of("exit"):List.of();
        if(!local(p))return List.of();
        return switch(command.getName()){case "gm"->args.length==1?List.of("0","1","2","3"):List.of();case "testevent"->args.length==1?List.of("list","status","start","visit"):args.length==2&&args[0].equals("start")?TestEvents.names():List.of();default->List.of();};
    }
    @EventHandler public void quit(PlayerQuitEvent e){transfers.remove(e.getPlayer().getUniqueId());}
    @EventHandler public void join(PlayerJoinEvent e){
        if(role!=TestPolicy.Role.SANDBOX||sandbox==null)return;
        Player p=e.getPlayer();
        Bukkit.getScheduler().runTaskLater(this,()->{if(p.isOnline()&&local(p))p.sendMessage("§bTEST §8| §fОтдельная тестовая среда. /gm 1 · /testevent · /test exit");},20L);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void teleport(PlayerTeleportEvent e){
        if(role==TestPolicy.Role.SANDBOX&&sandbox!=null&&e.getTo()!=null&&e.getTo().getWorld()!=sandbox)e.setCancelled(true);
    }
    @Override public void onDisable(){if(events!=null)events.close();getServer().getMessenger().unregisterOutgoingPluginChannel(this);transfers.clear();}
}
