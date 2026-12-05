package dev.unified;

import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerJoinEvent;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.security.SecureRandom;
import java.io.IOException;

final class UpdateGift implements Listener {
private final UnifiedPlugin host;
private final Path file;
private final Map<UUID,LocalDate> claimed=new HashMap<>();
private final SecureRandom random=new SecureRandom();
private static final ZoneId ZONE=ZoneId.of("Europe/Kyiv");
private LocalDate day,firstDay;
private Reward reward;
private boolean ready;
private int tier;
private final Map<UUID,Map<LocalDate,Integer>> played=new HashMap<>();
private final Map<UUID,Location> lastPosition=new HashMap<>();
private final Map<UUID,Long> lastActive=new HashMap<>();
private long lastSample=System.nanoTime();
private int sampleCount;
private boolean eligible(Player p){
if(p.isDead()||p.getGameMode()!=GameMode.SURVIVAL||host.seasonLocked(p)||p.getWorld().getName().startsWith("unified_test"))return false;
var auth=Bukkit.getPluginManager().getPlugin("UnifiedAuth");
if(auth==null)return true;
if(!auth.isEnabled())return false;
try{return Boolean.TRUE.equals(auth.getClass().getMethod("isAuthenticated",UUID.class).invoke(auth,p.getUniqueId()));}catch(ReflectiveOperationException ex){try{return Boolean.TRUE.equals(auth.getClass().getMethod("isPasswordAuthenticated",UUID.class).invoke(auth,p.getUniqueId()));}catch(ReflectiveOperationException ignored){return false;}}
}
private int seconds(UUID id,LocalDate d){return played.getOrDefault(id,Map.of()).getOrDefault(d,0);}
private long total(LocalDate d){return played.values().stream().mapToLong(m->m.getOrDefault(d,0)).sum();}
private int quality(LocalDate date){long h=total(date.minusDays(1))/3600;return h>=24?3:h>=12?2:h>=5?1:0;}
private void sample(){
long now=System.nanoTime();int elapsed=(int)Math.min(5,Math.max(0,(now-lastSample)/1_000_000_000L));if(elapsed>0)lastSample+=elapsed*1_000_000_000L;
if(now-lastSample>5_000_000_000L)lastSample=now;
LocalDate date=today();
Set<UUID> online=new HashSet<>();
for(Player p:Bukkit.getOnlinePlayers()){
UUID id=p.getUniqueId();online.add(id);
if(!eligible(p)){lastPosition.remove(id);lastActive.remove(id);continue;}
Location pos=p.getLocation(),old=lastPosition.put(id,pos);
if(old==null||!Objects.equals(old.getWorld(),pos.getWorld())||old.distanceSquared(pos)>.04||Math.abs(old.getYaw()-pos.getYaw())>3||Math.abs(old.getPitch()-pos.getPitch())>3)lastActive.put(id,now);
if(elapsed>0&&now-lastActive.getOrDefault(id,Long.MIN_VALUE/2)<300_000_000_000L){
Map<LocalDate,Integer> days=played.computeIfAbsent(id,k->new HashMap<>());
days.merge(date,elapsed,(a,b)->Math.min(86400,a+b));
days.keySet().removeIf(d->d.isBefore(date.minusDays(2)));
}
}
lastPosition.keySet().retainAll(online);lastActive.keySet().retainAll(online);
if(++sampleCount%60==0&&ready){rollover();save();}
}
void close(){if(ready){sample();save();}}
private void active(Player p){if(eligible(p))lastActive.put(p.getUniqueId(),System.nanoTime());}
@EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void interact(org.bukkit.event.player.PlayerInteractEvent e){active(e.getPlayer());}
@EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void breakBlock(org.bukkit.event.block.BlockBreakEvent e){active(e.getPlayer());}
@EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void placeBlock(org.bukkit.event.block.BlockPlaceEvent e){active(e.getPlayer());}
private record Reward(String id,Material material,int count,String name,int weight){}
private static Reward goods(Material m,int n,String title,int weight){return new Reward(m.name().toLowerCase(Locale.ROOT),m,n,title,weight);}
private static final List<Reward> LEGACY_REWARDS=List.of(
goods(Material.DIAMOND,8,"8 алмазов",12),
goods(Material.GOLD_INGOT,32,"32 золотых слитка",10),
goods(Material.ANCIENT_DEBRIS,2,"2 древних обломка",8),
goods(Material.EXPERIENCE_BOTTLE,32,"32 пузырька опыта",10),
goods(Material.GOLDEN_APPLE,6,"6 золотых яблок",10),
goods(Material.BLAZE_ROD,16,"16 огненных стержней",8),
goods(Material.ENDER_PEARL,16,"16 жемчужин Эндера",8),
goods(Material.SHULKER_SHELL,2,"2 панциря шалкера",8),
new Reward("charm",null,2,"2 Оберега возвращения",10),
goods(Material.TOTEM_OF_UNDYING,2,"2 тотема бессмертия",8),
goods(Material.NETHERITE_INGOT,1,"1 незеритовый слиток",5),
goods(Material.ENCHANTED_GOLDEN_APPLE,1,"1 зачарованное золотое яблоко",3));
private static final List<Reward> REWARDS=List.of(
goods(Material.DIAMOND,4,"Алмазы",1),
goods(Material.NETHERITE_SCRAP,1,"Незеритовый лом",1),
goods(Material.ENCHANTED_GOLDEN_APPLE,1,"Зачарованное золотое яблоко",1),
goods(Material.NETHERITE_INGOT,1,"Незеритовый слиток",1),
goods(Material.TOTEM_OF_UNDYING,1,"Тотем бессмертия",1));
private static final int[][] WEIGHTS={{80,13,5,1,1},{65,23,8,2,2},{50,30,12,4,4},{40,33,15,6,6}};
private int quantity(){return reward.material()==Material.DIAMOND?4+tier*2:reward.material()==Material.NETHERITE_SCRAP?(tier>=2?2:1):1;}
UpdateGift(UnifiedPlugin host){this.host=host;file=host.getDataFolder().toPath().resolve("daily-gifts.yml");}
private LocalDate today(){return LocalDate.now(ZONE);}
private Reward choose(){
int roll=random.nextInt(100);for(int i=0;i<REWARDS.size();i++){roll-=WEIGHTS[tier][i];if(roll<0)return REWARDS.get(i);}
throw new IllegalStateException("Empty gift table");
}
void enable(){
try{
if(Files.exists(file)){
YamlConfiguration y=new YamlConfiguration();y.load(file.toFile());
day=LocalDate.parse(Objects.requireNonNull(y.getString("day")));
firstDay=LocalDate.parse(Objects.requireNonNull(y.getString("first-day")));
String id=y.getString("reward");tier=Math.max(0,Math.min(3,y.getInt("tier")));
var time=y.getConfigurationSection("played");if(time!=null)for(String idKey:time.getKeys(false)){var dates=time.getConfigurationSection(idKey);if(dates==null)continue;Map<LocalDate,Integer> map=new HashMap<>();for(String date:dates.getKeys(false)){LocalDate d=LocalDate.parse(date);if(!d.isBefore(today().minusDays(2)))map.put(d,Math.max(0,Math.min(86400,dates.getInt(date))));}played.put(UUID.fromString(idKey),map);}
var section=y.getConfigurationSection("claimed");if(section!=null)for(String key:section.getKeys(false))claimed.put(UUID.fromString(key),LocalDate.parse(Objects.requireNonNull(section.getString(key))));
if(!y.contains("tier")&&!claimed.containsValue(day)){tier=quality(day);reward=choose();if(!save())throw new IOException("Cannot migrate gift file");}
else reward=REWARDS.stream().filter(r->r.id().equals(id)).findFirst().orElseGet(()->LEGACY_REWARDS.stream().filter(r->r.id().equals(id)).findFirst().orElseThrow());
}else{firstDay=today();day=firstDay;tier=quality(day);reward=choose();if(!save())throw new IOException("Cannot initialize gift file");}
ready=true;
}catch(Exception e){host.getLogger().severe("Daily gift ledger load failed; gifts disabled: "+e);}
var cmd=host.getCommand("gift");if(cmd!=null)cmd.setExecutor((sender,c,label,args)->{
if(!(sender instanceof Player p)){sender.sendMessage("Только игрок.");return true;}
if(args.length!=0){p.sendMessage("§e/gift");return true;}
return claim(p);
});
Bukkit.getPluginManager().registerEvents(this,host);
Bukkit.getScheduler().runTaskTimer(host,this::sample,20L,20L);
}
private boolean save(){
YamlConfiguration y=new YamlConfiguration();y.set("day",day.toString());y.set("first-day",firstDay.toString());y.set("reward",reward.id());y.set("tier",tier);
for(var e:played.entrySet())for(var d:e.getValue().entrySet())y.set("played."+e.getKey()+"."+d.getKey(),d.getValue());
for(var e:claimed.entrySet())y.set("claimed."+e.getKey(),e.getValue().toString());
Path tmp=file.resolveSibling(file.getFileName()+".tmp");
try{Files.createDirectories(file.getParent());y.save(tmp.toFile());try{Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}catch(AtomicMoveNotSupportedException e){Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);}return true;}
catch(IOException e){host.getLogger().severe("Daily gift ledger save failed: "+e);return false;}
}
private boolean rollover(){
LocalDate now=today();if(now.equals(day))return true;
if(now.isBefore(day))return false;
LocalDate old=day;Reward previous=reward;int oldTier=tier;
day=now;tier=quality(day);reward=choose();
if(!save()){day=old;reward=previous;tier=oldTier;return false;}
return true;
}
private ItemStack charm(int amount){
Recipe recipe=Bukkit.getRecipe(new NamespacedKey("enchantmentforge","craft_charm"));
if(recipe==null)return null;
ItemStack item=recipe.getResult().clone();
if(!item.hasItemMeta()||!Byte.valueOf((byte)1).equals(item.getItemMeta().getPersistentDataContainer().get(new NamespacedKey("enchantmentforge","inventory_charm"),org.bukkit.persistence.PersistentDataType.BYTE)))return null;
item.setAmount(amount);return item;
}
private boolean claim(Player p){
if(!ready||!eligible(p)){p.sendMessage("§cПодарок доступен в основном режиме выживания.");return true;}
if(!rollover()){p.sendMessage("§cПодарок временно недоступен.");return true;}
if(day.equals(claimed.get(p.getUniqueId()))){p.sendMessage("§eТы уже получил сегодняшний подарок. Новый — в 00:00 по Киеву.");return true;}
int current=seconds(p.getUniqueId(),day);
if(current<3600){p.sendMessage("§eДля подарка сыграй час сегодня. Прогресс: "+current/60+"/60 мин. Вчера весь сервер: "+total(day.minusDays(1))/60+" мин. Уровень подарка "+(tier+1)+"/4.");return true;}
int count=REWARDS.contains(reward)?quantity():reward.count();
boolean compensation=day.equals(firstDay);
List<ItemStack> items=new ArrayList<>();
if(reward.material()==null){ItemStack stack=charm(count+(compensation?1:0));if(stack==null){p.sendMessage("§cОберег пока недоступен.");return true;}items.add(stack);}
else{
int remaining=count;while(remaining>0){int amount=Math.min(remaining,reward.material().getMaxStackSize());items.add(new ItemStack(reward.material(),amount));remaining-=amount;}
if(compensation){ItemStack extra=charm(1);if(extra==null){p.sendMessage("§cОберег пока недоступен.");return true;}items.add(extra);}
}
if(Arrays.stream(p.getInventory().getStorageContents()).filter(i->i==null||i.getType().isAir()).count()<items.size()){p.sendMessage("§eОсвободи "+items.size()+" слотов инвентаря.");return true;}
LocalDate previous=claimed.put(p.getUniqueId(),day);if(!save()){if(previous==null)claimed.remove(p.getUniqueId());else claimed.put(p.getUniqueId(),previous);p.sendMessage("§cНе удалось записать получение подарка.");return true;}
p.getInventory().addItem(items.toArray(ItemStack[]::new));
p.sendMessage("§6Подарок дня: §f"+reward.name()+" x"+count+" · уровень сервера "+(tier+1)+"/4"+(compensation?" §6+ Оберег возвращения!":"!"));
host.getLogger().info("Daily gift claimed: "+day+" "+p.getName()+" "+reward.id()+(compensation?" + return charm":""));
return true;
}
@EventHandler public void join(PlayerJoinEvent e){Player p=e.getPlayer();if(ready&&!today().equals(claimed.get(p.getUniqueId())))Bukkit.getScheduler().runTaskLater(host,()->{if(p.isOnline()&&!today().equals(claimed.get(p.getUniqueId())))p.sendMessage("§6/gift §7— подарок после часа активной игры сегодня.");},60L);}
}
