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
private record Reward(String id,Material material,int count,String name,int weight){}
private static Reward goods(Material m,int n,String title,int weight){return new Reward(m.name().toLowerCase(Locale.ROOT),m,n,title,weight);}
private static final List<Reward> REWARDS=List.of(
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
UpdateGift(UnifiedPlugin host){this.host=host;file=host.getDataFolder().toPath().resolve("daily-gifts.yml");}
private LocalDate today(){return LocalDate.now(ZONE);}
private Reward choose(){
int roll=random.nextInt(REWARDS.stream().mapToInt(Reward::weight).sum());
for(Reward r:REWARDS){roll-=r.weight();if(roll<0)return r;}
throw new IllegalStateException("Empty gift table");
}
void enable(){
try{
if(Files.exists(file)){
YamlConfiguration y=new YamlConfiguration();y.load(file.toFile());
day=LocalDate.parse(Objects.requireNonNull(y.getString("day")));
firstDay=LocalDate.parse(Objects.requireNonNull(y.getString("first-day")));
String id=y.getString("reward");reward=REWARDS.stream().filter(r->r.id().equals(id)).findFirst().orElseThrow();
var section=y.getConfigurationSection("claimed");if(section!=null)for(String key:section.getKeys(false))claimed.put(UUID.fromString(key),LocalDate.parse(Objects.requireNonNull(section.getString(key))));
}else{firstDay=today();day=firstDay;reward=choose();if(!save())throw new IOException("Cannot initialize gift file");}
ready=true;
}catch(Exception e){host.getLogger().severe("Daily gift ledger load failed; gifts disabled: "+e);}
var cmd=host.getCommand("gift");if(cmd!=null)cmd.setExecutor((sender,c,label,args)->{
if(!(sender instanceof Player p)){sender.sendMessage("Только игрок.");return true;}
if(args.length!=0){p.sendMessage("§e/gift");return true;}
return claim(p);
});
Bukkit.getPluginManager().registerEvents(this,host);
}
private boolean save(){
YamlConfiguration y=new YamlConfiguration();y.set("day",day.toString());y.set("first-day",firstDay.toString());y.set("reward",reward.id());
for(var e:claimed.entrySet())y.set("claimed."+e.getKey(),e.getValue().toString());
Path tmp=file.resolveSibling(file.getFileName()+".tmp");
try{Files.createDirectories(file.getParent());y.save(tmp.toFile());try{Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}catch(AtomicMoveNotSupportedException e){Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);}return true;}
catch(IOException e){host.getLogger().severe("Daily gift ledger save failed: "+e);return false;}
}
private boolean rollover(){
LocalDate now=today();if(now.equals(day))return true;
if(now.isBefore(day))return false;
LocalDate old=day;Reward previous=reward;
day=now;reward=choose();
if(!save()){day=old;reward=previous;return false;}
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
if(!ready||host.seasonLocked(p)||p.getWorld().getName().equals(TestWorld.WORLD)||p.getGameMode()!=GameMode.SURVIVAL){p.sendMessage("§cПодарок доступен в основном режиме выживания.");return true;}
if(!rollover()){p.sendMessage("§cПодарок временно недоступен.");return true;}
if(day.equals(claimed.get(p.getUniqueId()))){p.sendMessage("§eТы уже получил сегодняшний подарок. Новый — в 00:00 по Киеву.");return true;}
boolean compensation=day.equals(firstDay);
List<ItemStack> items=new ArrayList<>();
if(reward.material()==null){ItemStack stack=charm(reward.count()+(compensation?1:0));if(stack==null){p.sendMessage("§cОберег пока недоступен.");return true;}items.add(stack);}
else{
int remaining=reward.count();while(remaining>0){int amount=Math.min(remaining,reward.material().getMaxStackSize());items.add(new ItemStack(reward.material(),amount));remaining-=amount;}
if(compensation){ItemStack extra=charm(1);if(extra==null){p.sendMessage("§cОберег пока недоступен.");return true;}items.add(extra);}
}
if(Arrays.stream(p.getInventory().getStorageContents()).filter(i->i==null||i.getType().isAir()).count()<items.size()){p.sendMessage("§eОсвободи "+items.size()+" слотов инвентаря.");return true;}
LocalDate previous=claimed.put(p.getUniqueId(),day);if(!save()){if(previous==null)claimed.remove(p.getUniqueId());else claimed.put(p.getUniqueId(),previous);p.sendMessage("§cНе удалось записать получение подарка.");return true;}
p.getInventory().addItem(items.toArray(ItemStack[]::new));
p.sendMessage("§6Подарок дня: §f"+reward.name()+(compensation?" §6+ компенсация: Оберег возвращения!":"!"));
host.getLogger().info("Daily gift claimed: "+day+" "+p.getName()+" "+reward.id()+(compensation?" + return charm":""));
return true;
}
@EventHandler public void join(PlayerJoinEvent e){Player p=e.getPlayer();if(ready&&!today().equals(claimed.get(p.getUniqueId())))Bukkit.getScheduler().runTaskLater(host,()->{if(p.isOnline()&&!today().equals(claimed.get(p.getUniqueId())))p.sendMessage("§6/gift §7— забери ежедневный подарок.");},60L);}
}
