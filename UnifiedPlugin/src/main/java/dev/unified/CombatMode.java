package dev.unified;

import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import java.util.*;

final class CombatMode implements Listener {
private static final long DURATION=30_000L;
private final UnifiedPlugin host;
private final NamespacedKey until,logoutPending;
private final Set<UUID> shown=new HashSet<>(),forced=new HashSet<>(),safety=new HashSet<>();
CombatMode(UnifiedPlugin h){host=h;until=new NamespacedKey(h,"combat_until");logoutPending=new NamespacedKey(h,"combat_logout_pending");}
void enable(){
Bukkit.getPluginManager().registerEvents(this,host);
Bukkit.getScheduler().runTaskTimer(host,this::tick,1L,20L);
host.getLogger().info("SELFTEST Combat mode enabled: 30 seconds, PvP only, combat logout death, safe noncombat inventory");
}
private boolean real(Player p){return (p.getGameMode()==GameMode.SURVIVAL||p.getGameMode()==GameMode.ADVENTURE)&&!p.getWorld().getName().startsWith("unified_test")&&!host.seasonLocked(p);}
long remaining(Player p){return Math.max(0,p.getPersistentDataContainer().getOrDefault(until,PersistentDataType.LONG,0L)-System.currentTimeMillis());}
boolean active(Player p){return real(p)&&(remaining(p)>0||forced.contains(p.getUniqueId())||p.getPersistentDataContainer().has(logoutPending,PersistentDataType.BYTE));}
boolean forced(Player p){return forced.contains(p.getUniqueId());}
boolean safeTeleport(Player p,Location dest){safety.add(p.getUniqueId());try{return p.teleport(dest);}finally{safety.remove(p.getUniqueId());}}
private Player source(Entity entity){
if(entity instanceof Player p)return p;
if(entity instanceof Projectile q&&q.getShooter() instanceof Player p)return p;
if(entity instanceof TNTPrimed t&&t.getSource() instanceof Player p)return p;
if(entity instanceof AreaEffectCloud c&&c.getSource() instanceof Player p)return p;
if(entity instanceof Tameable t&&t.getOwner() instanceof Player p)return p;
if(entity instanceof EvokerFangs f&&f.getOwner() instanceof Player p)return p;
return null;
}
private Player attacker(EntityDamageEvent e){Player p=source(e.getDamageSource().getCausingEntity());if(p==null&&e instanceof EntityDamageByEntityEvent by)p=source(by.getDamager());return p;}
private void tag(Player p,long end){
boolean already=active(p);p.getPersistentDataContainer().set(until,PersistentDataType.LONG,end);
if(!already)p.sendMessage("§cPvP! 30 секунд без телепортации и выхода. При смерти вещи выпадут.");
shown.add(p.getUniqueId());
p.sendActionBar(Component.text("PvP · 30 сек.",NamedTextColor.RED));
}
@EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
public void damage(EntityDamageEvent e){
if(!(e.getEntity() instanceof Player victim)||!real(victim)||e.getDamage()<=0)return;
Player attacker=attacker(e);if(attacker==null||attacker.equals(victim)||!real(attacker)||host.isPeace(victim.getLocation())||host.isPeace(attacker.getLocation()))return;
long end=System.currentTimeMillis()+DURATION;tag(victim,end);tag(attacker,end);
}
private void clear(Player p){p.getPersistentDataContainer().remove(until);p.getPersistentDataContainer().remove(logoutPending);shown.remove(p.getUniqueId());p.sendActionBar(Component.empty());}
@EventHandler(priority=EventPriority.LOWEST,ignoreCancelled=true)
public void inventory(PlayerDeathEvent e){
Player p=e.getEntity();if(!real(p))return;
if(active(p)){
if(e.getKeepInventory()&&e.getDrops().isEmpty())for(ItemStack i:p.getInventory().getContents())if(i!=null&&!i.getType().isAir())e.getDrops().add(i.clone());
e.setKeepInventory(false);
}else{
e.setKeepInventory(true);e.getDrops().clear();e.getItemsToKeep().clear();
}
}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
public void finalizeInventory(PlayerDeathEvent e){
Player p=e.getEntity();if(!real(p))return;
if(active(p)){
e.setKeepInventory(false);
// Items explicitly removed from drops by a third-party keeper must not survive combat.
if(!e.getItemsToKeep().isEmpty()){e.getDrops().addAll(e.getItemsToKeep());e.getItemsToKeep().clear();}
}else{e.setKeepInventory(true);e.getDrops().clear();e.getItemsToKeep().clear();}
}
@EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
public void death(PlayerDeathEvent e){Player p=e.getEntity();if(!real(p))return;clear(p);}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
public void teleport(PlayerTeleportEvent e){
Player p=e.getPlayer();if(!active(p)||safety.contains(p.getUniqueId())||p.isDead())return;
e.setCancelled(true);p.sendMessage("§cВ бою нельзя телепортироваться. Осталось "+Math.max(1,(remaining(p)+999)/1000)+" сек.");
}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
public void move(PlayerMoveEvent e){
Player p=e.getPlayer();if(e.getTo()==null||!active(p)||safety.contains(p.getUniqueId()))return;
if(!host.isPeace(e.getFrom())&&host.isPeace(e.getTo())){e.setCancelled(true);p.sendActionBar(Component.text("Нельзя входить в мирную зону во время PvP",NamedTextColor.RED));}
}
@EventHandler(priority=EventPriority.LOWEST,ignoreCancelled=true)
public void command(PlayerCommandPreprocessEvent e){
Player p=e.getPlayer();if(!active(p))return;
String[] s=e.getMessage().substring(1).toLowerCase(Locale.ROOT).trim().split("\\s+");
String root=s[0];int colon=root.lastIndexOf(':');if(colon>=0)root=root.substring(colon+1);
String sub=s.length>1?s[1]:"";
if(Set.of("test","spawn","home","sethome","tpa","tpaccept","tp","teleport","warp","back","rtp","repair","fix","heal","gamemode","gm","s","a","kill","mercy").contains(root)||Set.of("u","unified").contains(root)&&Set.of("spawn","repair","home","test","tp","back","warp").contains(sub)||Set.of("clan","team","clans").contains(root)&&sub.equals("pvp")){
e.setCancelled(true);p.sendMessage("§cКоманда недоступна во время PvP.");
}
}
private void punish(Player p){
if(p.isDead()||!real(p))return;
UUID id=p.getUniqueId();p.getPersistentDataContainer().set(logoutPending,PersistentDataType.BYTE,(byte)1);
forced.add(id);
try{p.setHealth(0);}catch(RuntimeException ex){host.getLogger().warning("Combat logout death deferred for "+p.getName()+": "+ex.getClass().getSimpleName());}
finally{forced.remove(id);}
if(p.isDead()){clear(p);}else{p.getPersistentDataContainer().set(logoutPending,PersistentDataType.BYTE,(byte)1);}
p.saveData();
}
@EventHandler(priority=EventPriority.HIGHEST)
public void quit(PlayerQuitEvent e){Player p=e.getPlayer();shown.remove(p.getUniqueId());if(!Bukkit.isStopping()&&active(p)&&!p.isDead()){host.getLogger().info("Combat logout: "+p.getName());punish(p);}}
@EventHandler(priority=EventPriority.LOWEST)
public void join(PlayerJoinEvent e){Player p=e.getPlayer();if(p.getPersistentDataContainer().has(logoutPending,PersistentDataType.BYTE))Bukkit.getScheduler().runTask(host,()->{if(p.isOnline()&&!p.isDead())punish(p);});}
private void tick(){
for(Player p:Bukkit.getOnlinePlayers()){
long left=remaining(p);if(active(p)){shown.add(p.getUniqueId());p.sendActionBar(Component.text("PvP · "+Math.max(1,(left+999)/1000)+" сек. | выход = потеря вещей",NamedTextColor.RED));}
else if(shown.remove(p.getUniqueId())){p.getPersistentDataContainer().remove(until);p.sendActionBar(Component.text("PvP завершено · вещи защищены",NamedTextColor.GREEN));}
}
}
}
