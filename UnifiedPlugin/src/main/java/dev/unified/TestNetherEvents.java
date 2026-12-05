package dev.unified;

import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.*;
import org.bukkit.boss.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.CompassMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.*;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/** Independent event previews, never issue production loot or register talismans. */
final class TestNetherEvents implements Listener {
private final UnifiedPlugin host;
private final NamespacedKey key;
private World world;
private Location center;
private LivingEntity boss;
private BossBar bar;
private BukkitTask task;
private String kind="";
private long end,next=System.currentTimeMillis()+4*3600000L,lastManual;
private int seconds;
private final Set<UUID> shots=new HashSet<>();
private final List<Location> loot=new ArrayList<>();
private record Ritual(UUID owner,Location at,long due){}
private final Map<UUID,Ritual> rituals=new HashMap<>();
private static final NamespacedKey RITUAL_ITEM=new NamespacedKey("minecraftunified","test_ritual_item");
static boolean ritualItem(ItemStack i){return i!=null&&i.getType()==Material.CHEST&&i.hasItemMeta()&&i.getItemMeta().getPersistentDataContainer().has(RITUAL_ITEM,PersistentDataType.BYTE);}
void giveRitual(Player p){
if(p.getWorld()!=world)return;
if(rituals.containsKey(p.getUniqueId())){p.sendMessage("§cУ тебя уже есть активный ритуал.");return;}
ItemStack i=sample(Material.CHEST,"Тестовый реликварий");var m=i.getItemMeta();m.getPersistentDataContainer().set(RITUAL_ITEM,PersistentDataType.BYTE,(byte)1);i.setItemMeta(m);
if(!p.getInventory().addItem(i).isEmpty())p.sendMessage("§cОсвободи место в инвентаре.");else p.sendMessage("§aУстанови реликварий на полигоне: ритуал займёт 5 минут.");
}
private void tickRituals(long now){
for(var it=rituals.values().iterator();it.hasNext();){
Ritual r=it.next();if(!r.at().isWorldLoaded()||!r.at().getChunk().isLoaded())continue;
Block b=r.at().getBlock();if(!(b.getState() instanceof Chest c)){it.remove();continue;}
if(now<r.due()){if((r.due()-now)/1000%30==0){Player owner=Bukkit.getPlayer(r.owner());if(owner!=null&&owner.getWorld()==world)owner.sendMessage("§dРитуал: "+((r.due()-now+999)/1000)+" сек.");}continue;}
c.getBlockInventory().addItem(sample(Material.NETHER_STAR,"Тестовая реликвия"));it.remove();
Player owner=Bukkit.getPlayer(r.owner());if(owner!=null&&owner.getWorld()==world)owner.sendMessage("§aРитуал завершён. Забери макет реликвии из сундука.");
}
}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void ritualPlace(BlockPlaceEvent e){
if(e.getPlayer().getWorld()!=world||!ritualItem(e.getItemInHand()))return;
if(rituals.containsKey(e.getPlayer().getUniqueId())||protectedBlock(e.getBlock())){e.setCancelled(true);return;}
rituals.put(e.getPlayer().getUniqueId(),new Ritual(e.getPlayer().getUniqueId(),e.getBlock().getLocation(),System.currentTimeMillis()+300000));
e.getPlayer().sendMessage("§dРитуал начат: 5 минут.");
}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void ritualOpen(org.bukkit.event.inventory.InventoryOpenEvent e){
Location l=e.getInventory().getLocation();if(l!=null&&rituals.values().stream().anyMatch(r->r.at().equals(l)))e.setCancelled(true);
}
private UUID captured;
private long releaseAt;
private int rescueHits;
TestNetherEvents(UnifiedPlugin h){host=h;key=new NamespacedKey(h,"sandbox_event");}
static ItemStack sample(Material material,String title){ItemStack i=new ItemStack(material);var meta=i.getItemMeta();meta.setDisplayName("§6"+title);meta.setLore(List.of("§7Макет для тестового мира"));i.setItemMeta(meta);return i;}
static List<ItemStack> samples(){return List.of(sample(Material.BLAZE_ROD,"Посох ифрита"),sample(Material.ARROW,"Фосфорная стрела"),sample(Material.GHAST_TEAR,"Метательная слеза гаста"),sample(Material.SPLASH_POTION,"Зелье притяжения"),sample(Material.ALLAY_SPAWN_EGG,"Лунный аллей"),sample(Material.MAGMA_CUBE_SPAWN_EGG,"Гигантский магмовый куб"),sample(Material.FROG_SPAWN_EGG,"Гигантская жаба"),sample(Material.TNT,"Усиленный динамит"),sample(Material.TNT,"Мега-TNT"),sample(Material.NETHERITE_HELMET,"Кара Незера"),sample(Material.BONE,"Проклятая кость"),sample(Material.BONE_MEAL,"Осколок проклятой кости"));}
void enable(){Bukkit.getPluginManager().registerEvents(this,host);task=Bukkit.getScheduler().runTaskTimer(host,this::tick,20L,20L);}
void setup(World w){
world=w;center=new Location(w,52.5,81,0.5);
for(int x=34;x<=70;x++)for(int z=-18;z<=18;z++){double r=Math.hypot(x-52,z);if(r<=17)w.getBlockAt(x,80,z).setType(Material.BLACKSTONE,false);if(r>=15.5&&r<=17)w.getBlockAt(x,81,z).setType(Material.BASALT,false);}
for(int x=16;x<=36;x++)for(int z=-2;z<=2;z++)w.getBlockAt(x,80,z).setType(Material.POLISHED_BLACKSTONE,false);
for(int x=-13;x<=13;x++)for(int y=0;y<=13;y++)for(int z=-13;z<=13;z++){
double r=Math.sqrt(x*x+y*y+z*z);
if(r>=12.1&&r<=13&&!(Math.abs(z)<=2&&x<0&&y<=4))w.getBlockAt(52+x,81+y,z).setType(Material.TINTED_GLASS,false);
}
for(Entity e:w.getEntities())if(e.getPersistentDataContainer().has(key))e.remove();
w.getBlockAt(52,81,0).setType(Material.AIR,false);
}
void command(Player p,String[] args){
if(world==null||p.getWorld()!=world)return;
String a=args.length==0?"random":args[0].toLowerCase(Locale.ROOT);
if(a.equals("stop")){finish(false);p.sendMessage("§7Тестовый ивент остановлен.");return;}
if(!Set.of("random","wither","blaze","lava").contains(a)){p.sendMessage("§e/test event [wither|blaze|lava|stop]");return;}
if(!kind.isEmpty()){p.sendMessage("§cИвент уже идёт. /test event stop");return;}
long now=System.currentTimeMillis();if(now-lastManual<10000){p.sendMessage("§cПодожди 10 секунд.");return;}lastManual=now;
start(a);
}
private void say(String s){for(Player p:world.getPlayers())p.sendMessage("§6[ТЕСТ] §r"+s);}
private void start(String choice){
finish(false);
kind=choice.equals("random")?List.of("wither","blaze","lava").get(ThreadLocalRandom.current().nextInt(3)):choice;
seconds=0;end=System.currentTimeMillis()+600000;next=System.currentTimeMillis()+4*3600000L;
center.getBlock().setType(Material.BEACON,false);
bar=Bukkit.createBossBar("Тестовый адский маяк",BarColor.RED,BarStyle.SOLID);
{
Location loc=center.clone().add(0,1,0);
boss=switch(kind){case "wither"->world.spawn(loc,WitherSkeleton.class);case "blaze"->world.spawn(loc,Blaze.class);default->world.spawn(loc,MagmaCube.class,c->c.setSize(6));};
boss.getPersistentDataContainer().set(key,PersistentDataType.BYTE,(byte)1);boss.setPersistent(false);boss.setRemoveWhenFarAway(false);
boss.setCustomName(switch(kind){case "wither"->"§5Голова Визера [макет]";case "blaze"->"§6Гигантский ифрит";default->"§cЛавовая тварь";});boss.setCustomNameVisible(true);
var hp=boss.getAttribute(Attribute.MAX_HEALTH);if(hp!=null){hp.setBaseValue(kind.equals("blaze")?120:kind.equals("wither")?160:180);boss.setHealth(hp.getValue());}
var size=boss.getAttribute(Attribute.SCALE);if(size!=null&&!kind.equals("lava"))size.setBaseValue(3);
say("Кажется, в Незере что-то произошло… Компас ведёт вас в нужное место. Тест длится 10 минут.");
}
for(Player p:world.getPlayers()){if(!p.getInventory().contains(Material.COMPASS))p.getInventory().addItem(new ItemStack(Material.COMPASS));}
}
private List<Player> fighters(){return world.getPlayers().stream().filter(p->p.getGameMode()==GameMode.SURVIVAL||p.getGameMode()==GameMode.ADVENTURE).filter(p->p.getLocation().distanceSquared(center)<35*35).toList();}
private void tick(){
if(world==null)return;
long now=System.currentTimeMillis();tickRituals(now);
if(kind.isEmpty()){if(now>=next&&!world.getPlayers().isEmpty())start("random");return;}
if(now>=end){say("Время вышло.");finish(false);return;}
seconds++;
double remaining=(end-now)/600000D;
if(bar!=null){bar.setProgress(Math.max(0,Math.min(1,remaining)));bar.setTitle("Тестовый адский маяк"+" · "+((end-now+999)/1000)+" сек.");
for(Player p:new ArrayList<>(bar.getPlayers()))if(p.getWorld()!=world)bar.removePlayer(p);
for(Player p:world.getPlayers())bar.addPlayer(p);}
for(Player p:world.getPlayers()){
p.setCompassTarget(center);
for(int i=0;i<p.getInventory().getSize();i++){ItemStack item=p.getInventory().getItem(i);if(item!=null&&item.getType()==Material.COMPASS&&item.getItemMeta() instanceof CompassMeta meta&&(!meta.hasLodestone()||!center.equals(meta.getLodestone()))){meta.setLodestone(center);meta.setLodestoneTracked(false);item.setItemMeta(meta);p.getInventory().setItem(i,item);}}
}
world.spawnParticle(Particle.FLAME,center.clone().add(0,2,0),20,.6,1,.6,.02);
if(boss==null||!boss.isValid()||boss.isDead())return;
List<Player> fighters=fighters();for(Player p:fighters)p.addPotionEffect(new PotionEffect(PotionEffectType.MINING_FATIGUE,60,1,false,false));
Player nearest=fighters.stream().min(java.util.Comparator.comparingDouble(p->p.getLocation().distanceSquared(boss.getLocation()))).orElse(null);
if(boss instanceof Mob m)m.setTarget(nearest);
if(boss.getLocation().distanceSquared(center)>15*15||boss.getLocation().getY()<80)boss.teleport(center.clone().add(0,1,0));
if(kind.equals("wither")&&seconds%4==0){
for(int j=0;j<48;j++){double a=j*Math.PI/24;world.spawnParticle(Particle.SOUL_FIRE_FLAME,boss.getLocation().clone().add(7*Math.cos(a),.5,7*Math.sin(a)),1);}
for(Player p:fighters)if(p.getLocation().distanceSquared(boss.getLocation())<64){p.damage(4,boss);Vector v=p.getLocation().toVector().subtract(boss.getLocation().toVector());if(v.lengthSquared()>.001)p.setVelocity(v.normalize().multiply(.65).setY(.32));}
}
if(kind.equals("blaze")&&seconds%3==0&&nearest!=null&&shots.size()<8){
Vector dir=nearest.getEyeLocation().toVector().subtract(boss.getEyeLocation().toVector()).normalize();SmallFireball shot=boss.launchProjectile(SmallFireball.class,dir.multiply(.6));shot.setIsIncendiary(false);shot.getPersistentDataContainer().set(key,PersistentDataType.BYTE,(byte)1);shots.add(shot.getUniqueId());
}
for(UUID id:new HashSet<>(shots)){Entity e=Bukkit.getEntity(id);if(!(e instanceof SmallFireball f)||!f.isValid()||f.getWorld()!=world||f.getLocation().distanceSquared(center)>35*35){if(e!=null)e.remove();shots.remove(id);continue;}if(nearest!=null){Vector v=nearest.getEyeLocation().toVector().subtract(f.getLocation().toVector());if(v.lengthSquared()>.001)f.setVelocity(v.normalize().multiply(.65));}}
if(kind.equals("lava")){
if(captured!=null){Player p=Bukkit.getPlayer(captured);if(p==null||p.getWorld()!=world||!fighters.contains(p)){captured=null;}else if(now>=releaseAt){captured=null;p.damage(10,boss);p.sendMessage("§cЛавовая тварь поглотила тебя!");}else{p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS,40,8,false,false));p.sendActionBar(net.kyori.adventure.text.Component.text("Освобождение: "+((releaseAt-now+999)/1000)+" сек. · удары союзников "+rescueHits+"/3"));}}
else if(nearest!=null&&seconds%8==0&&nearest.getLocation().distanceSquared(boss.getLocation())<9){captured=nearest.getUniqueId();releaseAt=now+10000;rescueHits=0;say(nearest.getName()+" захвачен! Три удара по боссу освобождают игрока.");}
}
}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void rescue(EntityDamageByEntityEvent e){if(captured!=null&&e.getEntity()==boss&&e.getDamager() instanceof Player p&&!p.getUniqueId().equals(captured)&&p.getWorld()==world){if(++rescueHits>=3){Player saved=Bukkit.getPlayer(captured);if(saved!=null)saved.removePotionEffect(PotionEffectType.SLOWNESS);captured=null;say("Игрок освобождён!");}}}
@EventHandler(priority=EventPriority.HIGHEST) public void death(EntityDeathEvent e){
if(e.getEntity()!=boss)return;
e.getDrops().clear();e.setDroppedExp(0);
boss=null;for(UUID id:shots){Entity shot=Bukkit.getEntity(id);if(shot!=null)shot.remove();}shots.clear();captured=null;
int n=ThreadLocalRandom.current().nextInt(3,8);
for(int i=0;i<n;i++){List<ItemStack> items=new ArrayList<>(List.of(new ItemStack(Material.GOLD_INGOT,8),new ItemStack(Material.GOLDEN_CARROT,6),new ItemStack(Material.BOOK,2),new ItemStack(Material.GOLDEN_APPLE)));if(i<3&&ThreadLocalRandom.current().nextBoolean())items.add(new ItemStack(Material.ANCIENT_DEBRIS));chestAt(46+i*2,5,items);}
if(ThreadLocalRandom.current().nextInt(100)==0)chestAt(52,-5,List.of(sample(Material.NETHER_STAR,"Тестовый талисман")));
say("Босс побеждён! "+n+" сундуков с тестовой добычей.");end=Math.min(end,System.currentTimeMillis()+60000);
}
private void chestAt(int x,int z,List<ItemStack> items){Block b=world.getBlockAt(x,81,z);b.setType(Material.CHEST,false);if(b.getState() instanceof Chest c){c.getBlockInventory().clear();for(ItemStack i:items)c.getBlockInventory().addItem(i);loot.add(b.getLocation());}}
private boolean protectedBlock(Block b){return world!=null&&b.getWorld()==world&&!kind.isEmpty()&&b.getLocation().distanceSquared(center)<18*18;}
@EventHandler(priority=EventPriority.HIGHEST) public void breakBlock(BlockBreakEvent e){if(protectedBlock(e.getBlock())||rituals.values().stream().anyMatch(r->r.at().equals(e.getBlock().getLocation())))e.setCancelled(true);}
@EventHandler(priority=EventPriority.HIGHEST) public void placeBlock(BlockPlaceEvent e){if(protectedBlock(e.getBlock()))e.setCancelled(true);}
@EventHandler(priority=EventPriority.LOWEST) public void explosion(EntityExplodeEvent e){if(e.getEntity().getWorld()==world)e.blockList().clear();}
@EventHandler(priority=EventPriority.LOWEST) public void explosion(BlockExplodeEvent e){if(e.getBlock().getWorld()==world)e.blockList().clear();}
@EventHandler public void hit(ProjectileHitEvent e){if(shots.remove(e.getEntity().getUniqueId()))e.getEntity().remove();}
private void finish(boolean unused){
if(boss!=null){boss.remove();boss=null;}for(UUID id:shots){Entity e=Bukkit.getEntity(id);if(e!=null)e.remove();}shots.clear();captured=null;
if(bar!=null){bar.removeAll();bar=null;}for(Location loc:loot)if(loc.isWorldLoaded()){Block b=loc.getBlock();if(b.getState() instanceof Chest c)c.getBlockInventory().clear();b.setType(Material.AIR,false);}loot.clear();
if(center!=null&&center.getBlock().getType()==Material.BEACON)center.getBlock().setType(Material.AIR,false);
kind="";
}
void disable(){if(task!=null)task.cancel();finish(false);rituals.clear();}
}
