package dev.unified;

import dev.targetclaim.TargetClaimPlugin;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.ShapedRecipe;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;
import org.bukkit.util.RayTraceResult;
import org.bukkit.scheduler.BukkitTask;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Reversible seven-by-seven PvP arena centered next to a target player.
 * Three blocks extend in every horizontal direction. Generated walls can
 * be mined without drops; original world blocks are never destroyed.
 */
public final class TrapItems implements Listener {
private static final long DURATION_MS=15_000L,COOLDOWN_MS=60_000L;
private static final int MAX_ACTIVE=40;
private static final int RADIUS=3, WALL_HEIGHT=4;
private final UnifiedPlugin plugin;
private final TargetClaimPlugin claims;
private final NamespacedKey itemKey,recipeKey,cooldownKey;
private final File saveFile;
private final Map<UUID,Trap> traps=new LinkedHashMap<>();
private final Map<BlockKey,UUID> occupied=new HashMap<>();
private final Map<UUID,Long> cooldown=new HashMap<>();
private BukkitTask task;
private record BlockKey(UUID world,int x,int y,int z){
static BlockKey of(Block b){return new BlockKey(b.getWorld().getUID(),b.getX(),b.getY(),b.getZ());}
String encode(){return x+","+y+","+z;}
}
private static final class Trap {
UUID id,world,owner;
long until;
boolean replacement;
final Map<BlockKey,BlockData> design=new LinkedHashMap<>();
final Map<BlockKey,String> original=new LinkedHashMap<>();
final Set<BlockKey> protectedFloor=new HashSet<>();
}
public TrapItems(UnifiedPlugin host,TargetClaimPlugin claimModule){
plugin=host;
claims=claimModule;
itemKey=new NamespacedKey("minecraftunified","obsidian_trap");
recipeKey=new NamespacedKey("minecraftunified","craft_obsidian_trap");cooldownKey=new NamespacedKey("minecraftunified","trap_ready_at");
saveFile=new File(host.getDataFolder(),"temporary-traps.yml");
}
public void enable(){
load();for(Player p:Bukkit.getOnlinePlayers())migrate(p);
ShapedRecipe recipe=new ShapedRecipe(recipeKey,item());
recipe.shape("OIO","IDI","OIO");
recipe.setIngredient('O',Material.OBSIDIAN);
recipe.setIngredient('I',Material.IRON_INGOT);
recipe.setIngredient('D',Material.DIAMOND);
Bukkit.removeRecipe(recipeKey);
Bukkit.addRecipe(recipe);
Bukkit.getPluginManager().registerEvents(this,plugin);
task=Bukkit.getScheduler().runTaskTimer(plugin,this::sweep,10L,10L);
plugin.getLogger().info("FunTime-style obsidian traps enabled. Recovered "+traps.size()+" saved cages.");
}
public void disable(){
if(task!=null){task.cancel();task=null;}
for(Trap t:new ArrayList<>(traps.values()))restore(t);
save();
org.bukkit.event.HandlerList.unregisterAll(this);
Bukkit.removeRecipe(recipeKey);
}
public ItemStack item(){
ItemStack stack=new ItemStack(Material.ECHO_SHARD);
ItemMeta meta=stack.getItemMeta();
meta.setDisplayName("§5§lОбсидиановая трапка");
meta.setItemModel(new NamespacedKey("minecraftunified","obsidian_trap"));
meta.setLore(List.of(
"§7ПКМ: клетка вокруг тебя",
"§7Клетка 7×7: временно заменяет ландшафт.",
"§7Два люка сверху, обсидиан и каменные клыки.",
"§7Действует 15 секунд, даже внутри привата.",
"§8Shift+ПКМ или /u trap cancel — отменить.",
"§8Бесконечная · КД 60 секунд."
));
var use=meta.getUseCooldown();use.setCooldownSeconds(60f);use.setCooldownGroup(itemKey);meta.setUseCooldown(use);
meta.getPersistentDataContainer().set(itemKey,PersistentDataType.BYTE,(byte)1);
stack.setItemMeta(meta);
return stack;
}
private boolean isTrapItem(ItemStack stack){
return stack!=null&&stack.getType()==Material.ECHO_SHARD&&stack.hasItemMeta()
&&Byte.valueOf((byte)1).equals(stack.getItemMeta().getPersistentDataContainer().get(itemKey,PersistentDataType.BYTE));
}
private void migrate(Player p){for(int i=0;i<p.getInventory().getSize();i++){ItemStack old=p.getInventory().getItem(i);if(!isTrapItem(old))continue;ItemMeta meta=old.getItemMeta();ItemMeta fresh=item().getItemMeta();meta.setLore(fresh.getLore());meta.setUseCooldown(fresh.getUseCooldown());old.setItemMeta(meta);p.getInventory().setItem(i,old);}}
@EventHandler public void join(org.bukkit.event.player.PlayerJoinEvent e){migrate(e.getPlayer());}
private void send(Player player,String message){player.sendMessage("§5Трапка §8» §7"+message);}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=false)
public void use(PlayerInteractEvent event){
if(event.getHand()!=EquipmentSlot.HAND&&event.getHand()!=EquipmentSlot.OFF_HAND)return;
if(event.getAction()!=org.bukkit.event.block.Action.RIGHT_CLICK_AIR&&event.getAction()!=org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK)return;
ItemStack held=event.getItem();
if(!isTrapItem(held))return;
event.setUseInteractedBlock(Event.Result.DENY);
event.setUseItemInHand(Event.Result.DENY);
Player caster=event.getPlayer();if(plugin.seasonLocked(caster))return;
if(!caster.hasPermission("minecraftunified.trap.use")){send(caster,"§cНет прав.");return;}
if(caster.isSneaking()&&cancel(caster))return;
long now=System.currentTimeMillis();
long ready=Math.max(cooldown.getOrDefault(caster.getUniqueId(),0L),caster.getPersistentDataContainer().getOrDefault(cooldownKey,PersistentDataType.LONG,0L));
if(now<ready){
send(caster,"§cПерезарядка ещё "+Math.max(1,(ready-now+999)/1000)+" сек.");
return;
}
if(traps.size()>=MAX_ACTIVE){send(caster,"§cСлишком много активных ловушек.");return;}
for(Trap t:traps.values())if(t.owner.equals(caster.getUniqueId())&&t.until>now){
send(caster,"§cТвоя предыдущая трапка ещё действует.");return;
}
if(caster.getGameMode()==GameMode.SPECTATOR||!caster.getWorld().getPVP())return;
if(!prepare(caster)){send(caster,"§cНевозможно поставить трапку: мирная зона, граница мира, другая ловушка или незагруженный чанк.");return;}
cooldown.put(caster.getUniqueId(),now+COOLDOWN_MS);caster.getPersistentDataContainer().set(cooldownKey,PersistentDataType.LONG,now+COOLDOWN_MS);
caster.setCooldown(held,1200);
send(caster,"§aКлыкастая клетка 7×7 создана на 15 секунд. Shift+ПКМ — отмена.");
caster.getWorld().playSound(caster.getLocation(),Sound.BLOCK_ANVIL_PLACE,.9f,.8f);
}
private boolean cancel(Player p){
for(Trap t:new ArrayList<>(traps.values()))if(t.owner.equals(p.getUniqueId())){
t.until=0;if(!save()){send(p,"§cОшибка журнала восстановления.");return true;}
restore(t);save();send(p,"§aТрапка отменена. Перезарядка сохраняется.");return true;
}
return false;
}
private boolean special(Block b){
Material m=b.getType();String n=m.name();
return b.getState() instanceof org.bukkit.block.TileState||n.equals("BEDROCK")||n.contains("PORTAL")||n.equals("MOVING_PISTON")||n.equals("PISTON_HEAD")||n.endsWith("_BED")||n.endsWith("_DOOR")||n.equals("REINFORCED_DEEPSLATE");
}
private BlockData design(int dx,int dy,int dz){
boolean side=Math.abs(dx)==RADIUS||Math.abs(dz)==RADIUS;
if(dy==WALL_HEIGHT&&dz==0&&Math.abs(dx)==1)return Material.AIR.createBlockData();
if(dy==-1||dy==WALL_HEIGHT||side){
boolean accent=(Math.abs(dx)==RADIUS&&Math.abs(dz)==RADIUS)||(dy==WALL_HEIGHT&&(Math.abs(dx)+Math.abs(dz))%3==0)||(side&&dy==2&&(dx+dz)%2==0);
return (accent?Material.CRYING_OBSIDIAN:Material.OBSIDIAN).createBlockData();
}
boolean inner=Math.max(Math.abs(dx),Math.abs(dz))==RADIUS-1;
if(inner&&((dx+dz)&1)==0&&(dy==0||dy==WALL_HEIGHT-1)){
return Bukkit.createBlockData("minecraft:pointed_dripstone[thickness=tip,vertical_direction="+(dy==0?"up":"down")+",waterlogged=false]");
}
return Material.AIR.createBlockData();
}
private boolean prepare(Player caster){
if(plugin.isPeace(caster.getLocation()))return false;
Location feet=caster.getLocation();World w=feet.getWorld();
if(w==null)return false;
int x=feet.getBlockX(),y=feet.getBlockY(),z=feet.getBlockZ();
if(y<w.getMinHeight()+1||y+WALL_HEIGHT>=w.getMaxHeight())return false;
Trap t=new Trap();t.id=UUID.randomUUID();t.owner=caster.getUniqueId();t.world=w.getUID();t.until=System.currentTimeMillis()+DURATION_MS;t.replacement=true;
for(int dx=-RADIUS;dx<=RADIUS;dx++)
for(int dz=-RADIUS;dz<=RADIUS;dz++)
for(int dy=-1;dy<=WALL_HEIGHT;dy++){
int xx=x+dx,yy=y+dy,zz=z+dz;
BlockKey key=new BlockKey(w.getUID(),xx,yy,zz);
if(occupied.containsKey(key)||!w.isChunkLoaded(xx>>4,zz>>4))return false;
Block block=w.getBlockAt(xx,yy,zz);
if(!w.getWorldBorder().isInside(block.getLocation())||plugin.isPeace(block.getLocation()))return false;
// Never serialize away a tile entity, multiblock door, portal or foundation.
if(special(block)){t.protectedFloor.add(key);continue;}
BlockData target=design(dx,dy,dz);
if(target.getMaterial()==Material.POINTED_DRIPSTONE){
int supportY=dy==0?yy-1:yy+1;
if(special(w.getBlockAt(xx,supportY,zz)))target=Material.AIR.createBlockData();
}
if(target.getMaterial().isSolid()||target.getMaterial()==Material.POINTED_DRIPSTONE){
var box=new org.bukkit.util.BoundingBox(xx,yy,zz,xx+1,yy+1,zz+1);
boolean intersects=false;
for(Player p:w.getPlayers())if(p.getBoundingBox().overlaps(box)){intersects=true;break;}
if(intersects){if(target.getMaterial()==Material.POINTED_DRIPSTONE)target=Material.AIR.createBlockData();else return false;}
}
String original=block.getBlockData().getAsString();
if(original.equals(target.getAsString())){t.protectedFloor.add(key);continue;}
t.original.put(key,original);t.design.put(key,target);
}
if(t.original.isEmpty())return false;
traps.put(t.id,t);
for(BlockKey key:t.original.keySet())occupied.put(key,t.id);
for(BlockKey key:t.protectedFloor)occupied.put(key,t.id);
if(!save()){traps.remove(t.id);for(BlockKey key:t.original.keySet())occupied.remove(key);for(BlockKey key:t.protectedFloor)occupied.remove(key);return false;}
// The rollback journal is on disk before the first terrain mutation.
try{
for(var e:t.design.entrySet()){BlockKey k=e.getKey();w.getBlockAt(k.x,k.y,k.z).setBlockData(e.getValue(),false);}
}catch(RuntimeException ex){t.until=0;restore(t);save();plugin.getLogger().warning("Trap construction failed: "+ex);return false;}
return true;
}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
public void noBreak(BlockBreakEvent e){
BlockKey key=BlockKey.of(e.getBlock());
UUID trapId=occupied.get(key);
if(trapId==null)return;
Trap trap=traps.get(trapId);
if(trap==null||trap.protectedFloor.contains(key)){
e.setCancelled(true);
return;
}
if(trap.original.containsKey(key)&&e.getBlock().getType()==Material.OBSIDIAN){e.setCancelled(true);return;}
e.setCancelled(true);
}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
public void noPlace(org.bukkit.event.block.BlockPlaceEvent e){
if(occupied.containsKey(BlockKey.of(e.getBlockPlaced())))e.setCancelled(true);
}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
public void noPistonExtend(BlockPistonExtendEvent e){
for(Block b:e.getBlocks())if(occupied.containsKey(BlockKey.of(b))||occupied.containsKey(BlockKey.of(b.getRelative(e.getDirection())))){e.setCancelled(true);return;}
}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
public void noPistonRetract(BlockPistonRetractEvent e){
for(Block b:e.getBlocks())if(occupied.containsKey(BlockKey.of(b))||occupied.containsKey(BlockKey.of(b.getRelative(e.getDirection().getOppositeFace())))||occupied.containsKey(BlockKey.of(b.getRelative(e.getDirection())))){e.setCancelled(true);return;}
}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
public void noBlast(EntityExplodeEvent e){e.blockList().removeIf(b->occupied.containsKey(BlockKey.of(b)));}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
public void noBlockBlast(BlockExplodeEvent e){e.blockList().removeIf(b->occupied.containsKey(BlockKey.of(b)));}
private boolean locked(Block b){return occupied.containsKey(BlockKey.of(b));}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void fluid(org.bukkit.event.block.BlockFromToEvent e){if(locked(e.getBlock())||locked(e.getToBlock()))e.setCancelled(true);}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void physics(org.bukkit.event.block.BlockPhysicsEvent e){if(locked(e.getBlock()))e.setCancelled(true);}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void burn(org.bukkit.event.block.BlockBurnEvent e){if(locked(e.getBlock()))e.setCancelled(true);}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void fade(org.bukkit.event.block.BlockFadeEvent e){if(locked(e.getBlock()))e.setCancelled(true);}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void form(org.bukkit.event.block.BlockFormEvent e){if(locked(e.getBlock()))e.setCancelled(true);}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void spread(org.bukkit.event.block.BlockSpreadEvent e){if(locked(e.getBlock()))e.setCancelled(true);}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void entityBlock(org.bukkit.event.entity.EntityChangeBlockEvent e){if(locked(e.getBlock()))e.setCancelled(true);}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void bucket(org.bukkit.event.player.PlayerBucketEmptyEvent e){if(locked(e.getBlock())||locked(e.getBlockClicked()))e.setCancelled(true);}
@EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true) public void bucketFill(org.bukkit.event.player.PlayerBucketFillEvent e){if(locked(e.getBlock())||locked(e.getBlockClicked()))e.setCancelled(true);}
@EventHandler
public void chunks(ChunkLoadEvent e){
UUID world=e.getWorld().getUID();
int cx=e.getChunk().getX(),cz=e.getChunk().getZ();
for(Trap t:new ArrayList<>(traps.values())){
if(!t.world.equals(world)||t.until>System.currentTimeMillis())continue;
for(BlockKey key:t.original.keySet()){
if((key.x>>4)==cx&&(key.z>>4)==cz){restore(t);save();break;}
}
}
}
private void sweep(){
boolean changed=false;
long now=System.currentTimeMillis();
for(Trap trap:new ArrayList<>(traps.values())){
if(now<trap.until)continue;
restore(trap);
changed=true;
}
if(changed)save();
}
private Material after(Trap t,World w,int x,int y,int z){
if(y<w.getMinHeight()||y>=w.getMaxHeight()||!w.isChunkLoaded(x>>4,z>>4))return Material.BEDROCK;
String state=t.original.get(new BlockKey(t.world,x,y,z));
return state==null?w.getBlockAt(x,y,z).getType():Bukkit.createBlockData(state).getMaterial();
}
private boolean safeAfter(Trap t,World w,int x,int y,int z){
return after(t,w,x,y,z).isAir()&&after(t,w,x,y+1,z).isAir()&&after(t,w,x,y-1,z).isSolid()&&w.getWorldBorder().isInside(new Location(w,x+.5,y,z+.5))&&!occupied.containsKey(new BlockKey(t.world,x,y,z));
}
private boolean evacuate(Trap t,World w){
for(Player p:w.getPlayers()){
boolean blocked=false;var box=p.getBoundingBox();
for(var e:t.original.entrySet()){
BlockKey k=e.getKey();if(!box.overlaps(new org.bukkit.util.BoundingBox(k.x,k.y,k.z,k.x+1,k.y+1,k.z+1)))continue;
Material m=Bukkit.createBlockData(e.getValue()).getMaterial();
if(m.isSolid()||m==Material.LAVA||m==Material.POWDER_SNOW){blocked=true;break;}
}
if(!blocked)continue;
Location l=p.getLocation(),dest=null;int x=l.getBlockX(),y=l.getBlockY(),z=l.getBlockZ();
search:for(int radius=0;radius<=10;radius++)for(int dy=0;dy<=12;dy++)for(int dx=-radius;dx<=radius;dx++)for(int dz=-radius;dz<=radius;dz++){
if(Math.max(Math.abs(dx),Math.abs(dz))!=radius)continue;
for(int yy:new int[]{y+dy,y-dy})if(safeAfter(t,w,x+dx,yy,z+dz)){dest=new Location(w,x+dx+.5,yy,z+dz+.5,l.getYaw(),l.getPitch());break search;}
}
if(dest==null)dest=w.getSpawnLocation().clone().add(.5,0,.5);
if(!plugin.combatSafetyTeleport(p,dest))return false;
}
return true;
}
private void restore(Trap trap){
World w=Bukkit.getWorld(trap.world);
if(w==null)return;
if(trap.replacement&&!evacuate(trap,w))return;
for(var entry:new ArrayList<>(trap.original.entrySet())){
BlockKey key=entry.getKey();
if(!w.isChunkLoaded(key.x>>4,key.z>>4))continue;
Block block=w.getBlockAt(key.x,key.y,key.z);
if(trap.replacement||block.getType()==Material.OBSIDIAN){
try{BlockData original=Bukkit.createBlockData(entry.getValue());block.setBlockData(original,false);}
catch(IllegalArgumentException ex){plugin.getLogger().warning("Trap block restore failed at "+key+": "+ex.getMessage());continue;}
}
trap.original.remove(key);
occupied.remove(key);
}
if(trap.original.isEmpty()){
for(BlockKey key:trap.protectedFloor)occupied.remove(key);
traps.remove(trap.id);
}
}
private boolean save(){
YamlConfiguration out=new YamlConfiguration();
for(Trap trap:traps.values()){
String path="traps."+trap.id+".";
out.set(path+"world",trap.world.toString());
out.set(path+"owner",trap.owner.toString());
out.set(path+"until",trap.until);
out.set(path+"replacement",trap.replacement);
List<String> blocks=new ArrayList<>();
for(var e:trap.original.entrySet())blocks.add(e.getKey().encode()+"|"+e.getValue());
out.set(path+"blocks",blocks);
List<String> floors=new ArrayList<>();
for(BlockKey key:trap.protectedFloor)floors.add(key.encode());
out.set(path+"floors",floors);
}
saveFile.getParentFile().mkdirs();
try{java.nio.file.Path path=saveFile.toPath(),tmp=path.resolveSibling(saveFile.getName()+".tmp");out.save(tmp.toFile());try{java.nio.file.Files.move(tmp,path,java.nio.file.StandardCopyOption.REPLACE_EXISTING,java.nio.file.StandardCopyOption.ATOMIC_MOVE);}catch(java.nio.file.AtomicMoveNotSupportedException ex){java.nio.file.Files.move(tmp,path,java.nio.file.StandardCopyOption.REPLACE_EXISTING);}return true;}
catch(IOException error){plugin.getLogger().severe("Could not persist temporary PvP cages: "+error.getMessage());return false;}
}
private BlockKey decode(String world,String coord){
String[] p=coord.split(",",3);
if(p.length!=3)throw new IllegalArgumentException("bad coordinate");
return new BlockKey(UUID.fromString(world),Integer.parseInt(p[0]),Integer.parseInt(p[1]),Integer.parseInt(p[2]));
}
private void load(){
if(!saveFile.isFile())return;
YamlConfiguration cfg=YamlConfiguration.loadConfiguration(saveFile);
ConfigurationSection section=cfg.getConfigurationSection("traps");
if(section==null)return;
for(String id:section.getKeys(false)){
try{
String path="traps."+id+".";
Trap trap=new Trap();trap.id=UUID.fromString(id);
trap.world=UUID.fromString(cfg.getString(path+"world"));
trap.owner=UUID.fromString(cfg.getString(path+"owner"));
trap.until=cfg.getLong(path+"until",0);trap.replacement=cfg.getBoolean(path+"replacement",false);
for(String line:cfg.getStringList(path+"blocks")){
String[] pair=line.split("\\|",2);
if(pair.length!=2)continue;
trap.original.put(decode(trap.world.toString(),pair[0]),pair[1]);
}
for(String line:cfg.getStringList(path+"floors"))trap.protectedFloor.add(decode(trap.world.toString(),line));
if(trap.original.isEmpty())continue;
traps.put(trap.id,trap);
for(BlockKey key:trap.original.keySet())occupied.put(key,trap.id);
for(BlockKey key:trap.protectedFloor)occupied.put(key,trap.id);
}catch(Exception e){plugin.getLogger().warning("Corrupted trap record "+id+": "+e.getMessage());}
}
sweep();
}
public boolean handleCommand(CommandSender sender,String[] args){
if(args.length>0&&args[0].equalsIgnoreCase("cancel")){if(sender instanceof Player p){if(!cancel(p))send(p,"Нет активной трапки.");}else sender.sendMessage("Только игрок может отменить свою трапку.");return true;}
if(args.length==0){
sender.sendMessage("§5Трапка §7| PvP-зона 7×7 (по 3 блока), высота 4, 15 сек.");
sender.sendMessage("§7Временная клетка даже в приватах. Исходные блоки сохраняются.");
sender.sendMessage("§7Рецепт: OIO / IDI / OIO (O — обсидиан, I — железо, D — алмаз).");
sender.sendMessage("§7ПКМ — вокруг себя. Shift+ПКМ или /u trap cancel — отмена. КД 60 секунд.");
if(sender.hasPermission("minecraftunified.trap.admin"))sender.sendMessage("§7/u trap give <ник> [количество]");
return true;
}
if(!args[0].equalsIgnoreCase("give"))return handleCommand(sender,new String[0]);
if(!sender.hasPermission("minecraftunified.trap.admin")){sender.sendMessage("§cНет прав.");return true;}
if(args.length<2){sender.sendMessage("§cИспользуй /u trap give <ник> [количество]");return true;}
Player player=Bukkit.getPlayerExact(args[1]);
if(player==null){sender.sendMessage("§cИгрок не найден.");return true;}
int amount=1;
if(args.length>2)try{amount=Integer.parseInt(args[2]);}catch(NumberFormatException e){sender.sendMessage("§cНужно число.");return true;}
if(amount<1||amount>64){sender.sendMessage("§cКоличество от 1 до 64.");return true;}
ItemStack stack=item();stack.setAmount(amount);
for(ItemStack extra:player.getInventory().addItem(stack).values())player.getWorld().dropItemNaturally(player.getLocation(),extra);
sender.sendMessage("§aВыдано "+amount+" трапок игроку "+player.getName());
return true;
}
}
