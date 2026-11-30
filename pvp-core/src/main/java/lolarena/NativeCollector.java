package lolarena;
import carpet.patches.EntityPlayerMPFake;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.Commands;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
/** Private integrated-world data collection. Only two reserved fake players are controlled. */
final class NativeCollector {
private static final int ROUND_TICKS=480,REST=30,STEP=4;
private static Run run;
private static final ThreadPoolExecutor writer=new ThreadPoolExecutor(1,1,0,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(8),r->{
var t=new Thread(r,"lol-native-dataset"); t.setDaemon(true); return t;
});
private record Start(Vec3 pos,float yaw,float pitch) {
Start(ServerPlayer p) { this(p.position(),p.getYRot(),p.getXRot()); }
}
private static final class Run {
final MinecraftServer server;
final ServerPlayer observer;
final EntityPlayerMPFake[] bot;
final Start[] spawn;
final Model[] model;
final Path file;
final AtomicBoolean failed=new AtomicBoolean();
final Random random=new Random(26503);
final int requested;
final StringBuilder rows=new StringBuilder(32768);
final float[][] old=new float[2][];
final int[] action=new int[2];
int round,tick,rest=REST,wins0,wins1,draws;
double floor;
Run(MinecraftServer server,ServerPlayer observer,EntityPlayerMPFake a,EntityPlayerMPFake b,int requested) {
this.server=server; this.observer=observer; bot=new EntityPlayerMPFake[]{a,b}; spawn=new Start[]{new Start(a),new Start(b)};
model=new Model[]{new Model(2),new Model(3)}; this.requested=requested;
floor=Math.min(a.getY(),b.getY());
file=FabricLoader.getInstance().getGameDir().resolve("logs").resolve("lol-native-"+UUID.randomUUID()+".jsonl");
}
}
static boolean running() { return run!=null; }
private static boolean valid(Run r) {
return NativeArena.local(r.server) && r.server.getPlayerList().getPlayers().size()==3 &&
r.server.getPlayerList().getPlayer(r.observer.getUUID())==r.observer && r.observer.isSpectator() &&
r.server.getPlayerList().getPlayer(r.bot[0].getUUID())==r.bot[0] && r.server.getPlayerList().getPlayer(r.bot[1].getUUID())==r.bot[1] &&
r.bot[0].level()==r.bot[1].level() && r.observer.level()==r.bot[0].level() &&
r.bot[0].isAlive() && r.bot[1].isAlive() && !r.bot[0].isCreative() && !r.bot[1].isCreative() &&
!r.bot[0].isSpectator() && !r.bot[1].isSpectator() &&
r.bot[0].position().distanceToSqr(r.spawn[0].pos())<=256 && r.bot[1].position().distanceToSqr(r.spawn[1].pos())<=256;
}
private static int start(CommandSourceStack source,int rounds) {
var server=source.getServer(); var p=source.getPlayer();
if(run!=null || NativeArena.running() || !NativeArena.local(server) || p==null || p instanceof EntityPlayerMPFake || !p.isSpectator()) return 0;
var a=server.getPlayerList().getPlayerByName("LOL_TrainA");
var b=server.getPlayerList().getPlayerByName("LOL_TrainB");
if(!(a instanceof EntityPlayerMPFake fa) || !(b instanceof EntityPlayerMPFake fb)) {
source.sendFailure(Component.literal("Spawn LOL_TrainA and LOL_TrainB first")); return 0;
}
Run next=new Run(server,p,fa,fb,rounds);
if(!valid(next) || !fa.onGround() || !fb.onGround() || fa.distanceToSqr(fb)<9 || fa.distanceToSqr(fb)>36 || Math.abs(fa.getY()-fb.getY())>.05) {
source.sendFailure(Component.literal("Requires private flat arena, spectator observer, exactly two grounded survival bots 3-6 blocks apart")); return 0;
}
run=next;
reset(next);
p.sendSystemMessage(Component.literal("Native collection started: "+rounds+" rounds. "+next.file.getFileName()));
return 1;
}
private static void reset(Run r) {
for(int i=0;i<2;i++) {
var p=r.bot[i]; var at=r.spawn[i];
NativeArena.pack(p).stopAll();
p.snapTo(at.pos().x,at.pos().y,at.pos().z,at.yaw(),at.pitch());
p.connection.resetPosition();
p.setDeltaMovement(Vec3.ZERO);
p.removeAllEffects(); p.setAbsorptionAmount(0); p.setHealth(p.getMaxHealth());
p.getFoodData().setFoodLevel(20); p.getFoodData().setSaturation(20);
p.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.NETHERITE_SWORD));
p.setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);
p.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.NETHERITE_HELMET));
p.setItemSlot(EquipmentSlot.CHEST,new ItemStack(Items.NETHERITE_CHESTPLATE));
p.setItemSlot(EquipmentSlot.LEGS,new ItemStack(Items.NETHERITE_LEGGINGS));
p.setItemSlot(EquipmentSlot.FEET,new ItemStack(Items.NETHERITE_BOOTS));
p.resetAttackStrengthTicker();
r.old[i]=null;
}
r.tick=0; r.rest=REST; r.rows.setLength(0);
}
private static void stop(String reason) {
Run r=run; run=null; if(r==null) return;
for(var bot:r.bot) NativeArena.pack(bot).stopAll();
r.observer.sendSystemMessage(Component.literal("Native collection: "+reason+" | rounds="+r.round+" A="+r.wins0+" B="+r.wins1+" draws="+r.draws));
}
private static boolean submit(Run r) {
String data=r.rows.toString();
try {
writer.execute(()->{
try {
Files.createDirectories(r.file.getParent());
Files.writeString(r.file,data,StandardOpenOption.CREATE,StandardOpenOption.APPEND);
} catch(java.io.IOException | RuntimeException ex) { r.failed.set(true); System.err.println("Native dataset: "+ex); }
});
return true;
} catch(RejectedExecutionException ex) { return false; }
}
private static void observe(Run r,boolean done,int winner) {
for(int i=0;i<2;i++) {
float[] now=NativeArena.features(r.bot[i],r.bot[1-i],r.floor);
if(r.old[i]!=null) {
float reward=(r.old[i][4]-now[4])-(r.old[i][3]-now[3])-.001f;
if(done && winner>=0) reward+=winner==i?1:-1;
r.rows.append("{\"round\":").append(r.round).append(",\"side\":").append(i).append(",\"state\":").append(Arrays.toString(r.old[i])).append(",\"action\":").append(r.action[i]).append(",\"reward\":").append(reward).append(",\"next\":").append(Arrays.toString(now)).append(",\"done\":").append(done).append("}\n");
}
r.old[i]=now;
}
}
private static void tick(MinecraftServer server) {
Run r=run;
if(r==null || r.server!=server) return;
try {
if(r.failed.get() || !valid(r)) { stop("Invalid environment or dataset writer error; incomplete round discarded"); return; }
if(r.rest>0) { r.rest--; return; }
if(!NativeArena.kit(r.bot[0]) || !NativeArena.kit(r.bot[1])) { stop("Equipment changed"); return; }
float a=r.bot[0].getHealth(),b=r.bot[1].getHealth();
boolean done=a<=5 || b<=5 || r.tick>=ROUND_TICKS;
if(done) {
int winner=a<=5&&b>5?1:b<=5&&a>5?0:-1;
observe(r,true,winner);
if(!submit(r)) { stop("Dataset queue full"); return; }
if(winner==0) r.wins0++; else if(winner==1) r.wins1++; else r.draws++;
r.round++;
if(r.round>=r.requested) { stop("Completed; dataset writes queued"); return; }
reset(r); return;
}
if(r.tick%STEP==0) {
observe(r,false,-1);
for(int i=0;i<2;i++) {
int action=r.random.nextFloat()<.12f?r.random.nextInt(11):r.model[i].action(r.old[i]);
r.action[i]=action;
}
for(int i=0;i<2;i++) NativeArena.act(r.bot[i],r.bot[1-i],r.action[i]);
}
r.tick++;
} catch(RuntimeException ex) { stop("Runtime exception"); ex.printStackTrace(); }
}
static void register() {
CommandRegistrationCallback.EVENT.register((dispatcher,context,environment)->dispatcher.register(Commands.literal("lolcollect")
.then(Commands.argument("rounds",IntegerArgumentType.integer(1,10000)).executes(c->start(c.getSource(),IntegerArgumentType.getInteger(c,"rounds"))))
.then(Commands.literal("stop").executes(c->{if(run==null || run.observer!=c.getSource().getPlayer()) return 0; stop("Stopped"); return 1;}))));
ServerTickEvents.START_SERVER_TICK.register(NativeCollector::tick);
ServerLifecycleEvents.SERVER_STOPPING.register(server->{if(run!=null && run.server==server) stop("World closed");});
}
private NativeCollector() {}
}
