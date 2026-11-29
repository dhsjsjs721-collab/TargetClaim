package dev.unified;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.GameMode;
import org.bukkit.event.*;
import org.bukkit.event.entity.PlayerDeathEvent;

final class DeathExperience implements Listener {
private final UnifiedPlugin host;
DeathExperience(UnifiedPlugin host){this.host=host;}
void enable(){Bukkit.getPluginManager().registerEvents(this,host);}
private boolean real(Player p){return p.getGameMode()==GameMode.SURVIVAL&&!p.getWorld().getName().startsWith("unified_test");}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
public void death(PlayerDeathEvent e){
Player victim=e.getEntity();if(!real(victim))return;
int total=victim.calculateTotalExperiencePoints();
e.setDroppedExp(0);e.setKeepLevel(true);
Player killer=victim.getKiller();
if(killer==null||killer.equals(victim)||!real(killer)||host.isPeace(victim.getLocation())||host.isPeace(killer.getLocation()))return;
int before=killer.calculateTotalExperiencePoints();
int transferred=(int)Math.min(total/2,(long)Integer.MAX_VALUE-before);if(transferred<=0)return;
victim.setExperienceLevelAndProgress(total-transferred);
victim.setTotalExperience(total-transferred);
killer.setExperienceLevelAndProgress(before+transferred);
killer.setTotalExperience(before+transferred);
victim.sendMessage("§eСохранено "+(total-transferred)+" XP. Убийце передано "+transferred+" XP.");
killer.sendMessage("§aПолучено "+transferred+" XP за убийство.");
}
}
