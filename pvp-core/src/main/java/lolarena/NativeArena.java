package lolarena;
import carpet.fakes.ServerPlayerInterface;
import carpet.helpers.EntityPlayerActionPack;
import carpet.helpers.EntityPlayerActionPack.Action;
import carpet.helpers.EntityPlayerActionPack.ActionType;
import carpet.patches.EntityPlayerMPFake;
import carpet.script.utils.Tracer;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.commands.Commands;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
public final class NativeArena implements ModInitializer {
private static final String BOT="LOL_Arena";
private static final int F=1,B=2,L=4,R=8,J=16,S=32,A=64;
private static final int[] KEYS={0,F,F|S,B,L,R,J,F|J,A,F|A,F|S|A};
private static Duel duel;
private record LocalRegistration(MinecraftServer server,java.util.UUID bot) {}
private static volatile LocalRegistration registration;
private static boolean registered(Object server,java.util.UUID id) {
var current=registration;
return current!=null && current.server()==server && current.bot().equals(id) && local(current.server());
}
private static final class Duel {
final MinecraftServer server;
final ServerPlayer human;
final EntityPlayerMPFake bot;
final Model model;
final int agent;
final DuelTrace trace=new DuelTrace();
final double floor;
int tick,keys;
Duel(MinecraftServer server,ServerPlayer human,EntityPlayerMPFake bot,int agent) {
this.server=server; this.human=human; this.bot=bot; this.agent=agent; model=new Model(agent); floor=Math.min(human.getY(),bot.getY());
}
}
static boolean local(MinecraftServer server) {
return server instanceof IntegratedServer integrated && !integrated.isPublished();
}
static EntityPlayerActionPack pack(ServerPlayer p) { return ((ServerPlayerInterface)p).getActionPack(); }
private static boolean equipped(ServerPlayer p,EquipmentSlot slot,Item item) {
var stack=p.getItemBySlot(slot);
return stack.is(item) && !stack.isEnchanted();
}
static boolean kit(ServerPlayer p) {
return equipped(p,EquipmentSlot.MAINHAND,Items.NETHERITE_SWORD) && p.getOffhandItem().isEmpty() &&
equipped(p,EquipmentSlot.HEAD,Items.NETHERITE_HELMET) && equipped(p,EquipmentSlot.CHEST,Items.NETHERITE_CHESTPLATE) &&
equipped(p,EquipmentSlot.LEGS,Items.NETHERITE_LEGGINGS) && equipped(p,EquipmentSlot.FEET,Items.NETHERITE_BOOTS);
}
private static String environmentIssue(MinecraftServer server,ServerPlayer human,EntityPlayerMPFake bot) {
if(!local(server)) return "Нужен одиночный мир без LAN.";
if(human==null || human instanceof EntityPlayerMPFake) return "Команду должен выполнить владелец мира.";
if(server.getPlayerList().getPlayers().size()!=2) return "В мире должны быть только вы и LOL_Arena.";
if(server.getPlayerList().getPlayer(human.getUUID())!=human || server.getPlayerList().getPlayer(bot.getUUID())!=bot) return "Игрок или бот отключился.";
if(human.level()!=bot.level()) return "Бот в другом измерении.";
if(!human.isAlive() || !bot.isAlive()) return "Игрок или бот погиб.";
if(human.gameMode.getGameModeForPlayer()!=net.minecraft.world.level.GameType.SURVIVAL) return "Переключите свой режим на выживание.";
if(bot.gameMode.getGameModeForPlayer()!=net.minecraft.world.level.GameType.SURVIVAL) return "Переключите LOL_Arena на выживание.";
if(human.distanceToSqr(bot)>256) return "Подойдите к LOL_Arena ближе 16 блоков.";
return null;
}
private static String kitIssue(ServerPlayer p,String who) {
if(!equipped(p,EquipmentSlot.MAINHAND,Items.NETHERITE_SWORD)) return who+": нужен незачарованный незеритовый меч в руке.";
if(!p.getOffhandItem().isEmpty()) return who+": освободите вторую руку.";
if(!equipped(p,EquipmentSlot.HEAD,Items.NETHERITE_HELMET)) return who+": нужен незачарованный незеритовый шлем.";
if(!equipped(p,EquipmentSlot.CHEST,Items.NETHERITE_CHESTPLATE)) return who+": нужен незачарованный незеритовый нагрудник.";
if(!equipped(p,EquipmentSlot.LEGS,Items.NETHERITE_LEGGINGS)) return who+": нужны незачарованные незеритовые поножи.";
if(!equipped(p,EquipmentSlot.FEET,Items.NETHERITE_BOOTS)) return who+": нужны незачарованные незеритовые ботинки.";
return null;
}
private static String issue(Duel d) {
String reason=environmentIssue(d.server,d.human,d.bot);
if(reason!=null) return reason;
reason=kitIssue(d.human,"Вы");
return reason!=null?reason:kitIssue(d.bot,"LOL_Arena");
}
private static int prepare(CommandSourceStack source) {
var server=source.getServer(); var human=source.getPlayer();
if(!local(server) || human==null || human instanceof EntityPlayerMPFake || NativeCollector.running() || duel!=null) {
source.sendFailure(Component.literal("Подготовка доступна только в одиночном мире вне активной дуэли.")); return 0;
}
var selected=server.getPlayerList().getPlayerByName(BOT);
if(!(selected instanceof EntityPlayerMPFake bot)) {
source.sendFailure(Component.literal("Сначала создайте Carpet-бота LOL_Arena.")); return 0;
}
String reason=environmentIssue(server,human,bot);
if(reason!=null) { source.sendFailure(Component.literal(reason)); return 0; }
pack(bot).stopAll();
bot.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.NETHERITE_SWORD));
bot.setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);
bot.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.NETHERITE_HELMET));
bot.setItemSlot(EquipmentSlot.CHEST,new ItemStack(Items.NETHERITE_CHESTPLATE));
bot.setItemSlot(EquipmentSlot.LEGS,new ItemStack(Items.NETHERITE_LEGGINGS));
bot.setItemSlot(EquipmentSlot.FEET,new ItemStack(Items.NETHERITE_BOOTS));
reason=kitIssue(human,"Вы");
human.sendSystemMessage(Component.literal("LOL_Arena экипирован. "+(reason!=null?reason:"Выберите модель в AI Arena.")));
return 1;
}
private static int stop(CommandSourceStack source) {
if(duel==null || duel.human!=source.getPlayer()) return 0;
finish("Stopped");
return 1;
}
private static void finish(String reason) {
Duel d=duel; duel=null; registration=null;
if(d==null) return;
pack(d.bot).stopAll();
String summary="Native Arena: "+reason+" | model "+d.agent+" | ticks "+d.tick+" | "+d.trace.summary();
d.human.sendSystemMessage(Component.literal(summary));
DuelExport.submit(d.agent,d.model.fingerprint(),reason,d.trace);
}
private static int start(CommandSourceStack source,int agent) {
if(NativeCollector.running()) { source.sendFailure(Component.literal("Stop collection first")); return 0; }
MinecraftServer server=source.getServer();
ServerPlayer human=source.getPlayer();
if(!local(server) || human==null || human instanceof EntityPlayerMPFake) return 0;
var selected=server.getPlayerList().getPlayerByName(BOT);
if(!(selected instanceof EntityPlayerMPFake bot)) {
source.sendFailure(Component.literal("Нет Carpet-бота LOL_Arena. Сначала создайте его.")); return 0;
}
Duel next=new Duel(server,human,bot,agent);
String reason=issue(next);
if(reason!=null) { source.sendFailure(Component.literal(reason)); return 0; }
finish("Replaced");
pack(bot).stopAll();
duel=next; registration=new LocalRegistration(server,bot.getUUID());
human.sendSystemMessage(Component.literal("Native Arena: Agent "+agent+" active. /lolarena stop ends the duel."));
return 1;
}
private static float clamp(double x,double low,double high) { return (float)Math.max(low,Math.min(high,x)); }
static float[] features(ServerPlayer p,ServerPlayer o,double floor) {
double dx=o.getX()-p.getX(),dz=o.getZ()-p.getZ(),dist=Math.max(.001,Math.hypot(dx,dz));
var v=p.getDeltaMovement(); var u=o.getDeltaMovement();
return new float[]{clamp(dist/6,0,2),p.getAttackStrengthScale(.5f),o.getAttackStrengthScale(.5f),
clamp(p.getHealth()/20,0,1),clamp(o.getHealth()/20,0,1),clamp((p.getY()-floor)/1.5,0,2),clamp(v.y*2,-1,1),
clamp((o.getY()-p.getY())/1.5,-1,1),clamp(((v.x-u.x)*dx+(v.z-u.z)*dz)/dist*2,-1,1),((lolarena.mixin.DamageCooldownView)o).lolarena$damageCooldown()>10?1f:0f};
}
static boolean running() { return duel!=null; }
static void act(ServerPlayer p,ServerPlayer o,int action) {
var ap=pack(p); int keys=KEYS[action];
ap.lookAt(new Vec3(o.getX(),o.getY()+.95,o.getZ()));
ap.setForward((keys&F)!=0?1:(keys&B)!=0?-1:0);
ap.setStrafing((keys&L)!=0?1:(keys&R)!=0?-1:0);
ap.setSprinting((keys&S)!=0);
if((keys&J)!=0 && p.onGround()) ap.start(ActionType.JUMP,Action.once());
if((keys&A)!=0 && p.hasLineOfSight(o) && p.getAttackRangeWith(p.getMainHandItem()).isInRange(p,o.getBoundingBox(),0.0)
&& Tracer.rayTrace(p,1,3,false) instanceof EntityHitResult hit && hit.getEntity()==o) ap.start(ActionType.ATTACK,Action.once());
}
private static void tick(MinecraftServer server) {
Duel d=duel;
if(d==null || d.server!=server) return;
try {
String reason=issue(d);
if(reason!=null) { finish(reason); return; }
d.trace.observe(d.tick,d.human.getHealth(),d.bot.getHealth(),Math.sqrt(d.human.distanceToSqr(d.bot)));
var ap=pack(d.bot);
ap.lookAt(new Vec3(d.human.getX(),d.human.getY()+.95,d.human.getZ()));
if(d.tick%4==0) {
d.keys=KEYS[d.model.action(features(d.bot,d.human,d.floor))];
ap.setForward((d.keys&F)!=0?1:(d.keys&B)!=0?-1:0);
ap.setStrafing((d.keys&L)!=0?1:(d.keys&R)!=0?-1:0);
ap.setSprinting((d.keys&S)!=0);
if((d.keys&J)!=0 && d.bot.onGround()) ap.start(ActionType.JUMP,Action.once());
if((d.keys&A)!=0 && d.bot.hasLineOfSight(d.human) &&
d.bot.getAttackRangeWith(d.bot.getMainHandItem()).isInRange(d.bot,d.human.getBoundingBox(),0.0) &&
Tracer.rayTrace(d.bot,1,3,false) instanceof EntityHitResult hit && hit.getEntity()==d.human) {
ap.start(ActionType.ATTACK,Action.once());
}
}
d.tick++;
} catch(RuntimeException ex) { finish("Stopped on runtime error"); ex.printStackTrace(); }
}
@Override public void onInitialize() {
net.fabricmc.loader.api.FabricLoader.getInstance().getObjectShare().put("lol_native_arena:local_opponent_v1",(java.util.function.BiPredicate<Object,java.util.UUID>)NativeArena::registered);
net.fabricmc.loader.api.FabricLoader.getInstance().getObjectShare().put("lol_native_arena:catalog_size_v1",Model.size());
CommandRegistrationCallback.EVENT.register((dispatcher,context,environment)->dispatcher.register(Commands.literal("lolarena")
.then(Commands.literal("start").then(Commands.argument("agent",IntegerArgumentType.integer(0,Model.size()-1)).executes(c->start(c.getSource(),IntegerArgumentType.getInteger(c,"agent")))))
.then(Commands.literal("prepare").executes(c->prepare(c.getSource())))
.then(Commands.literal("stop").executes(c->stop(c.getSource())))));
NativeCollector.register();
ServerTickEvents.START_SERVER_TICK.register(NativeArena::tick);
ServerLifecycleEvents.SERVER_STOPPING.register(server->{if(duel!=null && duel.server==server) finish("World closed");});
}
}
