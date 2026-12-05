package dev.unified;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import java.io.*;
import java.util.*;

/** One-way migration only: no new mercy charges, GUI, harvest tracking or death escrow. */
final class Mercy {
private final UnifiedPlugin host;
private final NamespacedKey pending,place;
Mercy(UnifiedPlugin h){host=h;pending=new NamespacedKey(h,"mercy_items");place=new NamespacedKey(h,"mercy_place");}
void enable(){Bukkit.getScheduler().runTaskTimer(host,()->{for(Player p:Bukkit.getOnlinePlayers())restore(p);},20L,100L);}
private List<ItemStack> unpack(byte[] data)throws IOException{
try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(data))){
int n=in.readInt();if(n<1||n>100)throw new IOException("Invalid count");List<ItemStack> result=new ArrayList<>();
for(int i=0;i<n;i++){int len=in.readInt();if(len<1||len>in.available())throw new IOException("Invalid item length");result.add(ItemStack.deserializeBytes(in.readNBytes(len)));}
if(in.available()!=0)throw new IOException("Trailing data");return result;}
}
private byte[] pack(List<ItemStack> items)throws IOException{ByteArrayOutputStream b=new ByteArrayOutputStream();try(DataOutputStream out=new DataOutputStream(b)){out.writeInt(items.size());for(ItemStack i:items){byte[] a=i.serializeAsBytes();out.writeInt(a.length);out.write(a);}}return b.toByteArray();}
private void restore(Player p){
if(p.isDead()||p.getGameMode()!=GameMode.SURVIVAL||p.getWorld().getName().startsWith("unified_test")||host.seasonLocked(p)||host.inCombat(p))return;
var pd=p.getPersistentDataContainer();byte[] data=pd.get(pending,PersistentDataType.BYTE_ARRAY);if(data==null)return;
ItemStack[] before=Arrays.stream(p.getInventory().getStorageContents()).map(i->i==null?null:i.clone()).toArray(ItemStack[]::new);
try{
List<ItemStack> items=unpack(data),left=new ArrayList<>();
for(ItemStack i:items)left.addAll(p.getInventory().addItem(i.clone()).values());
if(left.isEmpty()){pd.remove(pending);pd.remove(place);}else pd.set(pending,PersistentDataType.BYTE_ARRAY,pack(left));
p.saveData();if(left.isEmpty())p.sendMessage("§aСтарые вещи из милосердия возвращены бесплатно.");
}catch(Exception ex){p.getInventory().setStorageContents(before);pd.set(pending,PersistentDataType.BYTE_ARRAY,data);host.getLogger().warning("Legacy mercy recovery failed for "+p.getName()+": "+ex.getClass().getSimpleName());}
}
}
