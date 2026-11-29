package dev.unified;

import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerJoinEvent;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.io.IOException;

final class UpdateGift implements Listener {
private final UnifiedPlugin host;
private final Path file;
private final Set<UUID> claimed=new HashSet<>();
private boolean ready;
private record Reward(Material material,int count,String name){}
private static final List<Reward> REWARDS=List.of(
new Reward(Material.DIAMOND,8,"8 алмазов"),
new Reward(Material.GOLD_INGOT,32,"32 золотых слитка"),
new Reward(Material.ANCIENT_DEBRIS,2,"2 древних обломка"),
new Reward(Material.EXPERIENCE_BOTTLE,32,"32 пузырька опыта"),
new Reward(Material.GOLDEN_APPLE,4,"4 золотых яблока"),
new Reward(Material.BLAZE_ROD,16,"16 огненных стержней"),
new Reward(Material.ENDER_PEARL,16,"16 жемчужин Эндера"));
UpdateGift(UnifiedPlugin host){this.host=host;file=host.getDataFolder().toPath().resolve("update-gifts-20261129.yml");}
void enable(){
try{
if(Files.exists(file)){YamlConfiguration y=new YamlConfiguration();y.load(file.toFile());for(String value:y.getStringList("claimed"))claimed.add(UUID.fromString(value));}
ready=true;
}catch(Exception e){host.getLogger().severe("Gift ledger load failed; gifts disabled: "+e);}
var c=host.getCommand("gift");if(c!=null)c.setExecutor((sender,cmd,label,args)->{
if(!(sender instanceof Player p)){sender.sendMessage("Только игрок.");return true;}
if(args.length!=0){p.sendMessage("§e/gift");return true;}
return claim(p);
});
Bukkit.getPluginManager().registerEvents(this,host);
}
private boolean save(){
YamlConfiguration y=new YamlConfiguration();y.set("claimed",claimed.stream().map(UUID::toString).sorted().toList());
Path tmp=file.resolveSibling(file.getFileName()+".tmp");
try{Files.createDirectories(file.getParent());y.save(tmp.toFile());try{Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}catch(AtomicMoveNotSupportedException e){Files.move(tmp,file,StandardCopyOption.REPLACE_EXISTING);}return true;}
catch(IOException e){host.getLogger().severe("Gift ledger save failed: "+e);return false;}
}
private boolean claim(Player p){
if(!ready||host.seasonLocked(p)||p.getWorld().getName().equals(TestWorld.WORLD)||p.getGameMode()!=GameMode.SURVIVAL){p.sendMessage("§cПодарок доступен в основном режиме выживания.");return true;}
if(claimed.contains(p.getUniqueId())){p.sendMessage("§eТы уже получил подарок за обновление.");return true;}
Recipe recipe=Bukkit.getRecipe(new NamespacedKey("enchantmentforge","craft_charm"));
if(recipe==null||recipe.getResult().getType().isAir()){p.sendMessage("§cОберег пока недоступен. Попробуй позже.");return true;}
ItemStack charm=recipe.getResult().clone();
if(!charm.hasItemMeta()||!Byte.valueOf((byte)1).equals(charm.getItemMeta().getPersistentDataContainer().get(new NamespacedKey("enchantmentforge","inventory_charm"),org.bukkit.persistence.PersistentDataType.BYTE))){p.sendMessage("§cПодарок временно недоступен.");return true;}
if(Arrays.stream(p.getInventory().getStorageContents()).filter(i->i==null||i.getType().isAir()).count()<2){p.sendMessage("§eОсвободи два слота инвентаря.");return true;}
Reward reward=REWARDS.get(ThreadLocalRandom.current().nextInt(REWARDS.size()));
claimed.add(p.getUniqueId());if(!save()){claimed.remove(p.getUniqueId());p.sendMessage("§cНе удалось записать получение подарка.");return true;}
p.getInventory().addItem(new ItemStack(reward.material(),reward.count()),charm);
p.sendMessage("§6Подарок за обновление: §f"+reward.name()+" §6и Оберег возвращения!");
host.getLogger().info("Update gift claimed: "+p.getName()+" "+reward.material()+" x"+reward.count()+" + return charm");
return true;
}
@EventHandler public void join(PlayerJoinEvent e){Player p=e.getPlayer();if(ready&&!claimed.contains(p.getUniqueId()))Bukkit.getScheduler().runTaskLater(host,()->{if(p.isOnline()&&!claimed.contains(p.getUniqueId()))p.sendMessage("§6Новый Незер! §e/gift §7— забери случайный подарок и Оберег возвращения.");},60L);}
}
