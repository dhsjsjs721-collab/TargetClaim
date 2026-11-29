package dev.unified.test;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.plugin.java.JavaPlugin;
import java.util.*;
/** Dedicated sandbox only. Fixed demo plots; no production commands, rewards or world scans. */
final class TestEvents {
    enum Model { METEOR("meteor","Метеорит"),RUINS("ruins","Древние руины"),RAID("raid","Рейд"),CRYSTAL("crystal","Кристальный разлом");
        final String key,title;Model(String key,String title){this.key=key;this.title=title;}}
    static List<String> names(){return Arrays.stream(Model.values()).map(m->m.key).toList();}
    private final JavaPlugin plugin;private final World world;
    private final long interval,duration,cooldown;
    private final List<UUID> spawned=new ArrayList<>();
    private final int baseX=64,baseZ=64,spacing=48;
    private int y;private long next,end,lastManual;private Model active;
    TestEvents(JavaPlugin plugin,World world){
        this.plugin=plugin;this.world=world;
        interval=3600000L*Math.max(1,Math.min(24,plugin.getConfig().getInt("sandbox.interval-hours",4)));
        duration=60000L*Math.max(1,Math.min(60,plugin.getConfig().getInt("sandbox.event-minutes",20)));
        cooldown=1000L*Math.max(30,Math.min(600,plugin.getConfig().getInt("sandbox.manual-cooldown-seconds",60)));
    }
    void initialize(){
        // Use a dedicated fresh flat world; all four models are available immediately.
        y=Math.max(world.getMinHeight()+5,Math.min(world.getMaxHeight()-12,world.getHighestBlockYAt(baseX,baseZ)+1));
        world.setSpawnLocation(baseX-16,y+1,baseZ);
        for(Model m:Model.values())build(m);
        next=TestPolicy.nextSlot(System.currentTimeMillis(),interval);
    }
    private int x(Model m){return baseX+(m.ordinal()%2)*spacing;}
    private int z(Model m){return baseZ+(m.ordinal()/2)*spacing;}
    private Location location(Model m){return new Location(world,x(m)+.5,y+1,z(m)+.5);}
    private void block(int x,int y,int z,Material material){world.getBlockAt(x,y,z).setType(material,false);}
    private void build(Model m){
        int x=x(m),z=z(m);
        for(int dx=-8;dx<=8;dx++)for(int dz=-8;dz<=8;dz++){
            block(x+dx,y-1,z+dz,Material.SMOOTH_STONE);
            for(int dy=0;dy<=6;dy++)block(x+dx,y+dy,z+dz,Material.AIR);
        }
        Material rim=switch(m){case METEOR->Material.BLACKSTONE;case RUINS->Material.STONE_BRICKS;case RAID->Material.SPRUCE_PLANKS;case CRYSTAL->Material.AMETHYST_BLOCK;};
        for(int dx=-8;dx<=8;dx++)for(int dz=-8;dz<=8;dz++)if(Math.abs(dx)==8||Math.abs(dz)==8)block(x+dx,y,z+dz,rim);
        switch(m){
            case METEOR->{for(int dx=-4;dx<=4;dx++)for(int dz=-4;dz<=4;dz++){int d=dx*dx+dz*dz;if(d<=16)block(x+dx,y,z+dz,d<5?Material.MAGMA_BLOCK:Material.NETHERRACK);if(d<=5)block(x+dx,y+1,z+dz,Material.OBSIDIAN);}block(x,y+2,z,Material.CRYING_OBSIDIAN);}
            case RUINS->{for(int dx:new int[]{-5,5})for(int dz:new int[]{-5,5})for(int dy=0;dy<5;dy++)block(x+dx,y+dy,z+dz,dy%2==0?Material.CHISELED_STONE_BRICKS:Material.MOSSY_STONE_BRICKS);for(int dx=-5;dx<=5;dx++)block(x+dx,y+4,z-5,Material.STONE_BRICKS);block(x,y,z,Material.CHISELED_STONE_BRICKS);}
            case RAID->{for(int dx=-6;dx<=6;dx++)for(int dz=-6;dz<=6;dz++)if(Math.abs(dx)==6||Math.abs(dz)==6){if(dx==0&&dz==-6)continue;block(x+dx,y,z+dz,Material.SPRUCE_FENCE);}for(int dx:new int[]{-4,4})for(int dz:new int[]{-4,4})block(x+dx,y,z+dz,Material.CAMPFIRE);}
            case CRYSTAL->{for(int dx=-3;dx<=3;dx++)for(int dz=-3;dz<=3;dz++)if(Math.abs(dx)+Math.abs(dz)<=4)for(int dy=0;dy<Math.max(1,5-Math.abs(dx)-Math.abs(dz));dy++)block(x+dx,y+dy,z+dz,dy%2==0?Material.AMETHYST_BLOCK:Material.CALCITE);}
        }
        for(int dx:new int[]{-7,7})for(int dz:new int[]{-7,7})block(x+dx,y,z+dz,Material.SEA_LANTERN);
    }
    void tick(){
        long now=System.currentTimeMillis();if(active!=null&&now>=end)finish();
        if(now>=next){next=TestPolicy.nextSlot(now,interval);if(active==null&&world.getPlayers().size()>0)start(Model.values()[Math.floorMod(now/interval,Model.values().length)]);}
        if(active!=null&&world.getPlayers().stream().anyMatch(p->p.getLocation().distanceSquared(location(active))<64*64)){
            Location l=location(active).add(0,2,0);world.spawnParticle(Particle.END_ROD,l,12,2,2,2,.02);
        }
    }
    private void announce(String msg){for(Player p:world.getPlayers())p.sendMessage("§bTEST §8| §f"+msg);}
    private void start(Model model){
        finish();active=model;end=System.currentTimeMillis()+duration;
        Location l=location(model).add(0,3,0);world.spawnParticle(Particle.END_ROD,l,40,3,2,3,.1);
        if(model==Model.RAID)for(int i=0;i<4;i++){
            Location pos=location(model).add(i%2==0?-3:3,0,i<2?-3:3);
            Zombie e=world.spawn(pos,Zombie.class);e.setPersistent(false);e.setRemoveWhenFarAway(true);spawned.add(e.getUniqueId());
        }
        announce("Событие: "+model.title+" · /testevent visit");
    }
    private void finish(){for(UUID id:spawned){Entity e=Bukkit.getEntity(id);if(e!=null&&e.getWorld()==world)e.remove();}spawned.clear();if(active!=null){announce("Событие завершено: "+active.title);active=null;}}
    void close(){finish();}
    void command(Player p,String[] args){
        String cmd=args.length==0?"status":args[0].toLowerCase(Locale.ROOT);
        if(cmd.equals("list")){p.sendMessage("§bTEST §8| §f"+String.join(" · ",names()));return;}
        if(cmd.equals("status")){long seconds=Math.max(0,(next-System.currentTimeMillis())/1000);p.sendMessage("§bTEST §8| §f"+(active==null?"Нет активного события":active.title)+" · следующее: "+seconds/3600+" ч "+seconds%3600/60+" мин");return;}
        if(cmd.equals("visit")){Model model=active;if(args.length==2)model=Arrays.stream(Model.values()).filter(m->m.key.equalsIgnoreCase(args[1])).findFirst().orElse(null);if(model==null){p.sendMessage("§7/testevent visit <"+String.join("|",names())+">");return;}p.teleport(location(model).add(0,6,-10));return;}
        if(cmd.equals("start")&&args.length==2){
            Model model=Arrays.stream(Model.values()).filter(m->m.key.equalsIgnoreCase(args[1])).findFirst().orElse(null);if(model==null){p.sendMessage("§7/testevent list");return;}
            long now=System.currentTimeMillis();if(active!=null){p.sendMessage("§7Событие уже идёт. /testevent visit");return;}
            if(!TestPolicy.mayStart(now,lastManual,cooldown)){p.sendMessage("§7Подождите перед следующим запуском.");return;}lastManual=now;start(model);return;
        }
        p.sendMessage("§7/testevent [list|status|start <имя>|visit [имя]]");
    }
}
