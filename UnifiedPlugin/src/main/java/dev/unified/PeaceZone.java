package dev.unified;

import io.papermc.paper.event.entity.EntityMoveEvent;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import java.util.*;

final class PeaceZone implements Listener {
private final UnifiedPlugin host;
private final Set<UUID> inside=new HashSet<>();
private record LavaChunk(UUID world,int x,int z){}
private final LinkedHashMap<LavaChunk,Integer> lavaQueue=new LinkedHashMap<>();
private int netherX(){return host.getConfig().getInt("peace.nether.x",257);}
private int netherZ(){return host.getConfig().getInt("peace.nether.z",256);}
private int netherRadius(){return Math.max(16,Math.min(300,host.getConfig().getInt("peace.nether.radius",150)));}
private boolean nether(World w){return w!=null&&w.getEnvironment()==World.Environment.NETHER&&w.getKey().equals(NamespacedKey.minecraft("the_nether"))&&host.getConfig().getBoolean("peace.nether.enabled",true);}
private boolean netherAt(World w,int x,int z){long dx=(long)x-netherX(),dz=(long)z-netherZ(),r=netherRadius();return nether(w)&&dx*dx+dz*dz<=r*r;}
private boolean netherAt(Location l){return l!=null&&netherAt(l.getWorld(),l.getBlockX(),l.getBlockZ());}
private void queue(Chunk chunk){
World w=chunk.getWorld();if(!nether(w))return;
int x=chunk.getX()*16,z=chunk.getZ()*16, cx=Math.max(x,Math.min(x+15,netherX())),cz=Math.max(z,Math.min(z+15,netherZ()));
if(netherAt(w,cx,cz))lavaQueue.putIfAbsent(new LavaChunk(w.getUID(),chunk.getX(),chunk.getZ()),0);
}
@EventHandler public void chunkLoad(ChunkLoadEvent e){queue(e.getChunk());}
@EventHandler public void chunkUnload(ChunkUnloadEvent e){Chunk c=e.getChunk();lavaQueue.remove(new LavaChunk(c.getWorld().getUID(),c.getX(),c.getZ()));}
private void cleanLava(){
long deadline=System.nanoTime()+2_000_000L;int checks=0;
while(!lavaQueue.isEmpty()&&checks<8192&&System.nanoTime()<deadline){
var entry=lavaQueue.entrySet().iterator().next();LavaChunk k=entry.getKey();World w=Bukkit.getWorld(k.world());
if(!nether(w)||!w.isChunkLoaded(k.x(),k.z())){lavaQueue.remove(k);continue;}
Chunk c=w.getChunkAt(k.x(),k.z());int min=w.getMinHeight(),height=w.getMaxHeight()-min,index=entry.getValue(),end=256*height;
while(index<end&&checks<8192&&System.nanoTime()<deadline){
int col=index/height,lx=col&15,lz=col>>4;
if(!netherAt(w,k.x()*16+lx,k.z()*16+lz)){index=(col+1)*height;continue;}
Block b=c.getBlock(lx,min+index%height,lz);index++;checks++;
if(b.getType()==Material.LAVA)b.setType(Material.BASALT,false);
}
if(index>=end)lavaQueue.remove(k);else{entry.setValue(index);break;}
}
}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void lavaFlow(BlockFromToEvent e){if(e.getBlock().getType()==Material.LAVA&&netherAt(e.getToBlock().getLocation()))e.setCancelled(true);}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void lavaBucket(PlayerBucketEmptyEvent e){if(e.getBucket()==Material.LAVA_BUCKET&&netherAt(e.getBlockClicked().getRelative(e.getBlockFace()).getLocation())){e.setCancelled(true);e.getPlayer().sendMessage("§cЛава запрещена в мирной зоне Незера.");}}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void lavaDamage(EntityDamageEvent e){if(e.getEntity() instanceof Player&&netherAt(e.getEntity().getLocation())&&Set.of(EntityDamageEvent.DamageCause.LAVA,EntityDamageEvent.DamageCause.FIRE,EntityDamageEvent.DamageCause.FIRE_TICK).contains(e.getCause())){e.setCancelled(true);e.getEntity().setFireTicks(0);}}
private final NamespacedKey giant=new NamespacedKey("swampsky","giant_frog");
PeaceZone(UnifiedPlugin host){this.host=host;}
void enable(){
Bukkit.getPluginManager().registerEvents(this,host);
for(World w:Bukkit.getWorlds())w.setGameRule(GameRules.REDUCED_DEBUG_INFO,true);
Bukkit.getScheduler().runTaskTimer(host,this::sweep,20L,40L);
for(World w:Bukkit.getWorlds())if(nether(w)){for(Chunk chunk:w.getLoadedChunks())queue(chunk);}
Bukkit.getScheduler().runTaskTimer(host,this::cleanLava,1L,1L);
host.getLogger().info("PeaceZone enabled: overworld spawn and Nether portal radius "+netherRadius()+"; incremental lava cleanup.");
}
boolean contains(Location l){
if(netherAt(l))return true;
if(l==null||l.getWorld()==null||l.getWorld().getEnvironment()!=World.Environment.NORMAL||!l.getWorld().getName().equals(host.getConfig().getString("peace.world","world")))return false;
Location spawn=l.getWorld().getSpawnLocation();int radius=Math.max(16,Math.min(1000,host.getConfig().getInt("peace.radius",250)));
long x=(long)l.getBlockX()-spawn.getBlockX(),z=(long)l.getBlockZ()-spawn.getBlockZ();
return x>=-radius&&x<radius&&z>=-radius&&z<radius;
}
private boolean hostile(Entity e){return e instanceof Enemy||e instanceof Slime||e.getPersistentDataContainer().has(giant);}
private Player playerSource(Entity e){
if(e instanceof Player p)return p;
if(e instanceof Projectile q&&q.getShooter() instanceof Player p)return p;
if(e instanceof Tameable t&&t.getOwner() instanceof Player p)return p;
if(e instanceof TNTPrimed t&&t.getSource() instanceof Player p)return p;
if(e instanceof AreaEffectCloud c&&c.getSource() instanceof Player p)return p;
return null;
}
private boolean blocked(Player a,Player b){return a!=null&&b!=null&&a!=b&&(contains(a.getLocation())||contains(b.getLocation()));}
@EventHandler(priority=EventPriority.LOWEST,ignoreCancelled=true) public void damage(EntityDamageByEntityEvent e){
if(e.getEntity() instanceof Player p&&blocked(playerSource(e.getDamager()),p))e.setCancelled(true);
else if(contains(e.getEntity().getLocation())&&hostile(e.getDamager()))e.setCancelled(true);
}
@EventHandler(priority=EventPriority.LOWEST,ignoreCancelled=true) public void explosions(EntityDamageEvent e){
if(contains(e.getEntity().getLocation())&&(e.getCause()==EntityDamageEvent.DamageCause.BLOCK_EXPLOSION||e.getCause()==EntityDamageEvent.DamageCause.ENTITY_EXPLOSION))e.setCancelled(true);
}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void splash(PotionSplashEvent e){
Player p=playerSource(e.getEntity());for(LivingEntity l:e.getAffectedEntities())if(l instanceof Player v&&blocked(p,v))e.setIntensity(l,0);
}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void cloud(AreaEffectCloudApplyEvent e){
Player p=playerSource(e.getEntity());e.getAffectedEntities().removeIf(l->l instanceof Player v&&blocked(p,v));
}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void fishing(PlayerFishEvent e){if(e.getCaught() instanceof Player p&&blocked(e.getPlayer(),p))e.setCancelled(true);}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void spawn(CreatureSpawnEvent e){if(contains(e.getLocation())&&hostile(e.getEntity()))e.setCancelled(true);}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void enter(EntityMoveEvent e){if(hostile(e.getEntity())&&contains(e.getTo())&&!contains(e.getFrom()))e.setCancelled(true);}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void teleport(EntityTeleportEvent e){if(hostile(e.getEntity())&&contains(e.getTo()))e.setCancelled(true);}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void target(EntityTargetLivingEntityEvent e){if(hostile(e.getEntity())&&e.getTarget()!=null&&(contains(e.getEntity().getLocation())||contains(e.getTarget().getLocation())))e.setCancelled(true);}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void prime(ExplosionPrimeEvent e){if(contains(e.getEntity().getLocation())){e.setCancelled(true);if(e.getEntity() instanceof TNTPrimed)e.getEntity().remove();}}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void explode(EntityExplodeEvent e){if(contains(e.getLocation()))e.setCancelled(true);else e.blockList().removeIf(b->contains(b.getLocation()));}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void explode(BlockExplodeEvent e){if(contains(e.getBlock().getLocation()))e.setCancelled(true);else e.blockList().removeIf(b->contains(b.getLocation()));}
private boolean storage(Material m){String n=m.name();return n.equals("CHEST")||n.equals("TRAPPED_CHEST")||n.equals("BARREL")||n.endsWith("SHULKER_BOX")||n.equals("HOPPER")||n.equals("DISPENSER")||n.equals("DROPPER")||n.equals("CRAFTER")||n.equals("CHISELED_BOOKSHELF");}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void place(BlockPlaceEvent e){
Block b=e.getBlockPlaced();if(!contains(b.getLocation())||!storage(b.getType()))return;
int limit=Math.max(1,host.getConfig().getInt("peace.containers-per-chunk",16));int count=0;
for(var state:b.getChunk().getTileEntities())if(storage(state.getType())&&contains(state.getLocation())&&!state.getLocation().equals(b.getLocation()))count++;
if(count>=limit){e.setCancelled(true);e.getPlayer().sendMessage("§cМирная зона: лимит "+limit+" контейнеров на чанк.");}
}
@EventHandler public void quit(PlayerQuitEvent e){inside.remove(e.getPlayer().getUniqueId());}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void invisibility(EntityPotionEffectEvent e){if((e.getEntity() instanceof Player||e.getEntity() instanceof WanderingTrader)&&contains(e.getEntity().getLocation())&&e.getNewEffect()!=null&&e.getNewEffect().getType().equals(org.bukkit.potion.PotionEffectType.INVISIBILITY))e.setCancelled(true);}
private void sweep(){
for(Player p:Bukkit.getOnlinePlayers()){
boolean now=contains(p.getLocation()),was=inside.contains(p.getUniqueId());
if(now){p.removePotionEffect(org.bukkit.potion.PotionEffectType.INVISIBILITY);if(p.getGameMode()==GameMode.SURVIVAL)p.setInvisible(false);}
if(now&&!was){inside.add(p.getUniqueId());p.sendActionBar(net.kyori.adventure.text.Component.text("Мирная зона · PvP отключено"));}
else if(!now&&was){inside.remove(p.getUniqueId());p.sendActionBar(net.kyori.adventure.text.Component.text("Дикая территория · PvP разрешено"));}
}
for(World w:Bukkit.getWorlds())if(w.getEnvironment()==World.Environment.NORMAL||nether(w))for(LivingEntity e:w.getLivingEntities())if(contains(e.getLocation())){if(hostile(e))e.remove();else if(e instanceof WanderingTrader t){t.removePotionEffect(org.bukkit.potion.PotionEffectType.INVISIBILITY);t.setInvisible(false);}}
}
}
