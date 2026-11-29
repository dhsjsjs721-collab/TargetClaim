package dev.unified;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.*;
import org.bukkit.event.world.StructureGrowEvent;
import org.bukkit.inventory.*;
import org.bukkit.persistence.*;
import java.io.*;
import java.util.*;

final class Mercy implements Listener {
private static final int MAX=2,TREES=30,CROPS=128;
private static final long COMBAT=60_000L;
private final UnifiedPlugin host;
private final NamespacedKey balance,trees,crops,pending,place,hit;
private final Map<String,Harvest> harvested=new HashMap<>();
private final Set<UUID> resolving=new HashSet<>();
private record Harvest(UUID owner,Material crop,long expires){}
private static final Set<Material> FARM=Set.of(Material.WHEAT,Material.CARROTS,Material.POTATOES,Material.BEETROOTS,Material.NETHER_WART);
private static final Set<Material> SAPLINGS=Set.of(Material.OAK_SAPLING,Material.SPRUCE_SAPLING,Material.BIRCH_SAPLING,Material.JUNGLE_SAPLING,Material.ACACIA_SAPLING,Material.DARK_OAK_SAPLING,Material.CHERRY_SAPLING,Material.PALE_OAK_SAPLING,Material.MANGROVE_PROPAGULE);
private static final class Menu implements InventoryHolder {
final UUID owner;Inventory inv;Menu(Player p){owner=p.getUniqueId();}
public Inventory getInventory(){return inv;}
}
Mercy(UnifiedPlugin host){this.host=host;balance=key("mercy_balance");trees=key("mercy_trees");crops=key("mercy_crops");pending=key("mercy_items");place=key("mercy_place");hit=key("mercy_last_pvp");}
private NamespacedKey key(String s){return new NamespacedKey(host,s);}
void enable(){Bukkit.getPluginManager().registerEvents(this,host);for(Player p:Bukkit.getOnlinePlayers())initialize(p);Bukkit.getScheduler().runTaskTimer(host,()->harvested.values().removeIf(h->h.expires<System.currentTimeMillis()),1200L,1200L);host.getLogger().info("Mercy enabled: two charges, non-PvP final drops only; 30 grown trees or 128 harvested and replanted crops.");}
private boolean real(Player p){return p.getGameMode()==GameMode.SURVIVAL&&!p.getWorld().getName().startsWith("unified_test")&&!host.seasonLocked(p);}
private void initialize(Player p){var d=p.getPersistentDataContainer();if(!d.has(balance,PersistentDataType.INTEGER)){int initial=host.getConfig().getInt("mercy.initial-overrides."+p.getUniqueId(),MAX);d.set(balance,PersistentDataType.INTEGER,Math.max(0,Math.min(MAX,initial)));}}
int count(Player p){return Math.max(0,Math.min(MAX,p.getPersistentDataContainer().getOrDefault(balance,PersistentDataType.INTEGER,MAX)));}
private boolean hasPending(Player p){return p.getPersistentDataContainer().has(pending,PersistentDataType.BYTE_ARRAY);}
private byte[] pack(List<ItemStack> items)throws IOException{ByteArrayOutputStream b=new ByteArrayOutputStream();try(DataOutputStream out=new DataOutputStream(b)){out.writeInt(items.size());for(ItemStack i:items){byte[] data=i.serializeAsBytes();out.writeInt(data.length);out.write(data);if(b.size()>4_000_000)throw new IOException("Mercy inventory too large");}}return b.toByteArray();}
private List<ItemStack> unpack(Player p)throws IOException{byte[] data=p.getPersistentDataContainer().get(pending,PersistentDataType.BYTE_ARRAY);if(data==null)return List.of();try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(data))){int n=in.readInt();if(n<1||n>100)throw new IOException("Invalid inventory count");List<ItemStack> items=new ArrayList<>();for(int i=0;i<n;i++){int length=in.readInt();if(length<1||length>in.available())throw new IOException("Invalid item size");items.add(ItemStack.deserializeBytes(in.readNBytes(length)));}if(in.available()!=0)throw new IOException("Unexpected extra data");return items;}}
private String encode(Location l){return l.getWorld().getUID()+","+l.getX()+","+l.getY()+","+l.getZ();}
private Location location(Player p){try{String[] a=p.getPersistentDataContainer().get(place,PersistentDataType.STRING).split(",");World w=Bukkit.getWorld(UUID.fromString(a[0]));return w==null?null:new Location(w,Double.parseDouble(a[1]),Double.parseDouble(a[2]),Double.parseDouble(a[3]));}catch(Exception ex){return null;}}
private void clear(Player p){p.getPersistentDataContainer().remove(pending);p.getPersistentDataContainer().remove(place);}
private Player attacker(Entity e){if(e instanceof Player p)return p;if(e instanceof Projectile q&&q.getShooter() instanceof Player p)return p;if(e instanceof TNTPrimed t&&t.getSource() instanceof Player p)return p;if(e instanceof Tameable t&&t.getOwner() instanceof Player p)return p;return null;}
@EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void damage(EntityDamageEvent e){if(!(e.getEntity() instanceof Player victim)||e.getFinalDamage()<=0)return;Player source=attacker(e.getDamageSource().getCausingEntity());if(source==null&&e instanceof EntityDamageByEntityEvent by)source=attacker(by.getDamager());if(source!=null&&!source.equals(victim))victim.getPersistentDataContainer().set(hit,PersistentDataType.LONG,System.currentTimeMillis());}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void death(PlayerDeathEvent e){
Player p=e.getEntity();if(!real(p))return;initialize(p);
long last=p.getPersistentDataContainer().getOrDefault(hit,PersistentDataType.LONG,0L);p.getPersistentDataContainer().remove(hit);
if(e.getKeepInventory()||e.getDrops().isEmpty()||count(p)==0||hasPending(p)||e.getEntity().getKiller()!=null||System.currentTimeMillis()-last<COMBAT||e.getDamageSource().getCausingEntity() instanceof Player||attacker(e.getDamageSource().getCausingEntity())!=null)return;
List<ItemStack> items=new ArrayList<>();for(ItemStack i:e.getDrops())if(i!=null&&!i.getType().isAir()&&i.getAmount()>0)items.add(i.clone());
if(items.isEmpty()||items.size()>100)return;
try{byte[] data=pack(items);var d=p.getPersistentDataContainer();d.set(place,PersistentDataType.STRING,encode(p.getLocation()));d.set(pending,PersistentDataType.BYTE_ARRAY,data);e.getDrops().clear();}catch(Exception ex){host.getLogger().warning("Mercy escrow unavailable; ordinary drops retained: "+ex.getClass().getSimpleName());}
}
private ItemStack button(Material m,String name,String... lore){ItemStack i=new ItemStack(m);var meta=i.getItemMeta();meta.setDisplayName(name);meta.setLore(List.of(lore));i.setItemMeta(meta);return i;}
boolean offer(Player p){if(!p.isOnline()||p.isDead()||!real(p)||!hasPending(p)||count(p)<1)return false;Menu m=new Menu(p);m.inv=Bukkit.createInventory(m,27,"Милосердие · вернуть вещи?");try{List<ItemStack> items=unpack(p);m.inv.setItem(13,button(Material.CHEST,"§eПотерянные вещи: "+items.size()+" стопок","§7Сохранён только выпавший инвентарь.","§7Зарядов: "+count(p)+"/"+MAX));}catch(Exception ex){p.sendMessage("§cНе удалось прочитать сохранённые вещи. Обратись к администратору.");return false;}m.inv.setItem(11,button(Material.LIME_DYE,"§aВернуть вещи","§7Стоимость: 1 милосердие"));m.inv.setItem(15,button(Material.RED_DYE,"§cОтказаться","§7Вещи выпадут в месте смерти."));p.openInventory(m.inv);return true;}
@EventHandler public void join(PlayerJoinEvent e){initialize(e.getPlayer());Bukkit.getScheduler().runTaskLater(host,()->{Player p=e.getPlayer();if(p.isOnline()&&!p.isDead()&&hasPending(p)&&!(p.getOpenInventory().getTopInventory().getHolder() instanceof Menu))offer(p);},30L);}
@EventHandler(priority=EventPriority.HIGHEST) public void click(InventoryClickEvent e){if(!(e.getView().getTopInventory().getHolder() instanceof Menu m))return;e.setCancelled(true);if(!(e.getWhoClicked() instanceof Player p)||!p.getUniqueId().equals(m.owner)||!e.isLeftClick()||e.getRawSlot()!=11&&e.getRawSlot()!=15)return;boolean accept=e.getRawSlot()==11;Bukkit.getScheduler().runTask(host,()->{if(p.isOnline()&&p.getOpenInventory().getTopInventory().getHolder()==m)resolve(p,accept);});}
@EventHandler public void drag(InventoryDragEvent e){if(e.getView().getTopInventory().getHolder() instanceof Menu)e.setCancelled(true);}
@EventHandler public void close(InventoryCloseEvent e){if(e.getInventory().getHolder() instanceof Menu&&e.getPlayer() instanceof Player p){Bukkit.getScheduler().runTask(host,()->{if(p.isOnline()&&!p.isDead()&&!resolving.contains(p.getUniqueId())&&!(p.getOpenInventory().getTopInventory().getHolder() instanceof Menu))host.resumeSpawn(p);});}}
private void resolve(Player p,boolean accept){if(!real(p)||p.isDead()||!hasPending(p)||!resolving.add(p.getUniqueId()))return;try{
List<ItemStack> items=unpack(p);if(accept){if(count(p)<1)return;ItemStack[] slots=p.getInventory().getContents();for(int i=0;i<slots.length;i++)if(slots[i]!=null)slots[i]=slots[i].clone();
for(ItemStack original:items){ItemStack i=original.clone();int left=i.getAmount();
for(int j=0;j<36&&left>0;j++){ItemStack old=slots[j];if(old==null||!old.isSimilar(i))continue;int n=Math.min(left,Math.max(0,old.getMaxStackSize()-old.getAmount()));if(n>0){old.setAmount(old.getAmount()+n);left-=n;}}
if(left==1){int equip=switch(i.getType().getEquipmentSlot()){case FEET->36;case LEGS->37;case CHEST->38;case HEAD->39;default->-1;};if(equip>=0&&equip<slots.length&&(slots[equip]==null||slots[equip].getType().isAir())){slots[equip]=i.asOne();left=0;}}
for(int j=0;j<36&&left>0;j++)if(slots[j]==null||slots[j].getType().isAir()){int n=Math.min(left,i.getMaxStackSize());ItemStack copy=i.clone();copy.setAmount(n);slots[j]=copy;left-=n;}
if(left>0&&slots.length>40&&(slots[40]==null||slots[40].getType().isAir())&&left<=i.getMaxStackSize()){ItemStack copy=i.clone();copy.setAmount(left);slots[40]=copy;left=0;}
if(left>0){p.sendMessage("§cОсвободи место в инвентаре и введи /mercy. Все вещи пока сохранены.");return;}}
p.getInventory().setContents(slots);p.getPersistentDataContainer().set(balance,PersistentDataType.INTEGER,count(p)-1);clear(p);p.saveData();p.sendMessage("§aМилосердие использовано. Вещи возвращены.");}
else{Location at=location(p);if(at==null||!at.isWorldLoaded()){p.sendMessage("§cМир смерти недоступен. Вещи сохранены.");return;}if(!at.getWorld().isChunkGenerated(at.getBlockX()>>4,at.getBlockZ()>>4)){p.sendMessage("§cМесто смерти недоступно. Вещи сохранены.");return;}at.getChunk();clear(p);p.saveData();for(ItemStack i:items)at.getWorld().dropItemNaturally(at,i);p.sendMessage("§7Отказ принято. Вещи выпали на месте смерти.");}
p.closeInventory();}catch(Exception ex){host.getLogger().warning("Mercy resolution failed: "+ex.getClass().getSimpleName());p.sendMessage("§cНе удалось завершить восстановление.");}finally{resolving.remove(p.getUniqueId());}}
private String pos(Block b){return b.getWorld().getUID()+":"+b.getX()+":"+b.getY()+":"+b.getZ();}
private NamespacedKey marker(Block b){return key("mercy_tree_"+b.getX()+"_"+b.getY()+"_"+b.getZ());}
@EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void breakBlock(BlockBreakEvent e){Block b=e.getBlock();b.getChunk().getPersistentDataContainer().remove(marker(b));if(!real(e.getPlayer())||!FARM.contains(b.getType())||!(b.getBlockData() instanceof Ageable a)||a.getAge()!=a.getMaximumAge())return;if(harvested.size()<10000)harvested.put(pos(b),new Harvest(e.getPlayer().getUniqueId(),b.getType(),System.currentTimeMillis()+120_000));}
@EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void plant(BlockPlaceEvent e){Player p=e.getPlayer();Block b=e.getBlock();if(!real(p))return;if(SAPLINGS.contains(b.getType()))b.getChunk().getPersistentDataContainer().set(marker(b),PersistentDataType.STRING,p.getUniqueId().toString());if(FARM.contains(b.getType())){Harvest h=harvested.remove(pos(b));if(h!=null&&h.owner.equals(p.getUniqueId())&&h.crop==b.getType()&&h.expires>=System.currentTimeMillis())credit(p,crops,CROPS);}}
@EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true) public void grow(StructureGrowEvent e){Block b=e.getLocation().getBlock();if(!SAPLINGS.contains(b.getType()))return;var data=b.getChunk().getPersistentDataContainer();String owner=data.get(marker(b),PersistentDataType.STRING);if(owner==null)return;data.remove(marker(b));for(var state:e.getBlocks())state.getChunk().getPersistentDataContainer().remove(marker(state.getBlock()));try{Player p=Bukkit.getPlayer(UUID.fromString(owner));if(p!=null&&real(p))credit(p,trees,TREES);}catch(IllegalArgumentException ignored){}}
private void credit(Player p,NamespacedKey type,int target){initialize(p);if(count(p)>=MAX)return;var d=p.getPersistentDataContainer();int v=d.getOrDefault(type,PersistentDataType.INTEGER,0)+1;if(v>=target){d.set(type,PersistentDataType.INTEGER,0);d.set(balance,PersistentDataType.INTEGER,count(p)+1);p.sendMessage("§a+1 Милосердие! "+count(p)+"/"+MAX);}else{d.set(type,PersistentDataType.INTEGER,v);if(v%10==0)p.sendMessage("§eМилосердие: "+v+"/"+target);}}
boolean command(CommandSender sender,String[] args){if(args.length==3&&args[0].equalsIgnoreCase("set")&&sender.hasPermission("minecraftunified.season.admin")){Player target=Bukkit.getPlayerExact(args[1]);if(target==null){sender.sendMessage("Игрок не в сети.");return true;}try{int value=Integer.parseInt(args[2]);if(value<0||value>MAX)throw new NumberFormatException();target.getPersistentDataContainer().set(balance,PersistentDataType.INTEGER,value);target.saveData();sender.sendMessage("Милосердие "+target.getName()+": "+value);target.sendMessage("§aМилосердие: "+value+"/"+MAX);}catch(NumberFormatException ex){sender.sendMessage("Допустимо 0–2.");}return true;}
if(!(sender instanceof Player p)||!real(p)){sender.sendMessage("Только в режиме выживания.");return true;}initialize(p);if(!offer(p)){var d=p.getPersistentDataContainer();p.sendMessage("§dМилосердие: "+count(p)+"/"+MAX+" · Деревья "+d.getOrDefault(trees,PersistentDataType.INTEGER,0)+"/"+TREES+" · Посадки "+d.getOrDefault(crops,PersistentDataType.INTEGER,0)+"/"+CROPS);}return true;}
}
