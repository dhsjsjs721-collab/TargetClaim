package pvp;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Checkbox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.ChatFormatting;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.Files;
import java.io.IOException;
import net.minecraft.network.chat.Component;
public final class PracticeScreen extends Screen {
public PracticeScreen() { super(Component.literal("Land of Losers")); }
private Button hitStatus,combatStatus;
private static final java.util.concurrent.atomic.AtomicBoolean exporting=new java.util.concurrent.atomic.AtomicBoolean();
private static Component status(String name, boolean value) { return Component.literal(name+": ").append(Component.literal(value?"ON":"OFF").withStyle(value?ChatFormatting.GREEN:ChatFormatting.GRAY)); }
private static Component hitLabel() { return Component.literal("Hits: "+PracticeCombat.confirmedHits()+"/"+PracticeCombat.readyTicks()+" | Jump: "+PracticeCombat.jumpCount()); }
private static Component combatLabel() { return Component.literal(PracticeCombat.status()+" | Timeout: "+PracticeCombat.expiredHits()); }
@Override public void tick() { super.tick(); if(hitStatus!=null) hitStatus.setMessage(hitLabel()); if(combatStatus!=null) combatStatus.setMessage(combatLabel()); }
@Override protected void init() {
var mc=net.minecraft.client.Minecraft.getInstance();
int x=width/2-110;
int step=Math.max(16,Math.min(24,(height-34)/10)), h=step-2;
int y=Math.max(30,(height-(10*step+30))/2+30);
addRenderableOnly(new StringWidget(x,y-28,220,12,Component.literal("LAND OF LOSERS").withStyle(ChatFormatting.GOLD,ChatFormatting.BOLD),font));
addRenderableOnly(new StringWidget(x,y-15,220,10,Component.literal("Body Practice | 1.12.8 | R / U / F6").withStyle(ChatFormatting.GRAY),font));
addRenderableWidget(Button.builder(status("AimAssist",PracticeClient.menuAim(mc)),button -> {
PracticeClient.setMenuModules(mc,!PracticeClient.menuAim(mc),PracticeClient.menuTrigger(mc),PracticeClient.menuMove(mc));
button.setMessage(status("AimAssist",PracticeClient.menuAim(mc)));
}).tooltip(Tooltip.create(Component.literal("Local practice: Ghost or registered Native Arena bot. Keeps aim within the hitbox."))).bounds(x,y,220,h).build());
addRenderableWidget(Button.builder(status("AutoCritical",PracticeClient.menuTrigger(mc)),button -> {
PracticeClient.setMenuModules(mc,PracticeClient.menuAim(mc),!PracticeClient.menuTrigger(mc),PracticeClient.menuMove(mc));
button.setMessage(status("AutoCritical",PracticeClient.menuTrigger(mc)));
}).tooltip(Tooltip.create(Component.literal("Adaptive sprint hits at range; critical jumps when close. Uses normal weapon cooldown."))).bounds(x,y+1*step,220,h).build());
addRenderableWidget(Button.builder(Component.literal("FOV: "+(int)PracticeClient.settings.fov()),button -> {
var s=PracticeClient.settings;
double fov=s.fov()>=360?35:s.fov()<60?60:s.fov()<90?90:s.fov()<150?150:s.fov()<180?180:s.fov()<270?270:360;
PracticeClient.settings=new CombatSettings(s.aimEnabled(),s.triggerEnabled(),s.horizontalSpeed(),s.verticalSpeed(),fov);
button.setMessage(Component.literal("FOV: "+(int)fov));
PracticeClient.savePreferences();
}).tooltip(Tooltip.create(Component.literal("Field of view for target selection."))).bounds(x,y+2*step,220,h).build());
var spawn=Button.builder(Component.literal("Spawn Ghost"),button -> {
if(PracticeGhost.request(mc,true)) onClose();
}).tooltip(Tooltip.create(Component.literal("Create or replace a temporary damageable NPC in front of you. Local world only."))).bounds(x,y+3*step,112,h).build();
spawn.active=PracticeGhost.local(mc);
addRenderableWidget(spawn);
addRenderableWidget(Checkbox.builder(Component.literal("Auto Move"),font).pos(x+120,y+3*step).selected(PracticeClient.menuMove(mc)).onValueChange((checkbox,value)->PracticeClient.setMenuModules(mc,PracticeClient.menuAim(mc),PracticeClient.menuTrigger(mc),value)).build());
addRenderableWidget(Button.builder(Component.literal(PracticeCombat.serverTargetLabel(mc)),button -> {
if(PracticeGhost.local(mc)) { if(PracticeGhost.request(mc,false)) onClose(); }
else button.setMessage(Component.literal(PracticeCombat.toggleServerTarget(mc)));
}).tooltip(Tooltip.create(Component.literal("Local: remove Ghost NPC. Permitted server practice: select your bot before opening the menu; click again to clear."))).bounds(x,y+4*step,220,h).build());
addRenderableWidget(Button.builder(Component.literal("Disable all & close"),button -> {
PracticeClient.stopPractice(net.minecraft.client.Minecraft.getInstance());
onClose();
}).bounds(x,y+5*step,220,h).build());
hitStatus=Button.builder(hitLabel(),button -> {}).bounds(x,y+6*step,220,h).build();
hitStatus.active=false;
addRenderableWidget(hitStatus);
combatStatus=Button.builder(combatLabel(),button -> {}).bounds(x,y+7*step,220,h).build();
combatStatus.active=false;
addRenderableWidget(combatStatus);
addRenderableWidget(Button.builder(Component.literal("Save diagnostics"),button -> {
if(!exporting.compareAndSet(false,true)) return;
button.active=false;
String report=PracticeCombat.diagnostics();
var snapshot=PracticeCombat.replaySnapshot();
var logs=FabricLoader.getInstance().getGameDir().resolve("logs");
Thread worker=new Thread(()->{
boolean success=false;
try {
Files.createDirectories(logs);
Files.writeString(logs.resolve("land-of-losers-diagnostics.txt"),report);
Files.writeString(logs.resolve("land-of-losers-replay.csv"),snapshot.csv());
success=true;
} catch(IOException | RuntimeException ex) { System.err.println("Land of Losers export: "+ex.getMessage()); }
finally {
boolean saved=success;
exporting.set(false);
mc.execute(()->{ button.active=true; button.setMessage(Component.literal(saved?"Report saved":"Save failed").withStyle(saved?ChatFormatting.GREEN:ChatFormatting.RED)); });
}
},"land-of-losers-export");
worker.setDaemon(true);
try { worker.start(); } catch(RuntimeException ex) { exporting.set(false); button.active=true; button.setMessage(Component.literal("Save failed")); }
}).tooltip(Tooltip.create(Component.literal("Save diagnostics and replay CSV locally. Local training preferences are saved automatically when changed. No upload."))).bounds(x,y+8*step,136,h).build());
addRenderableWidget(Button.builder(Component.literal("Close"),button -> onClose()).bounds(x+140,y+8*step,80,h).build());
var opponents=Button.builder(Component.literal("AI Arena - opponent catalog"),button -> mc.gui.setScreen(new OpponentScreen())).tooltip(Tooltip.create(Component.literal("Choose one of eight local opponents. Native Arena built in. Requires Carpet and a prepared local bot."))).bounds(x,y+9*step,220,h).build();
opponents.active=PracticeNativeOpponent.catalogAvailable(mc);
addRenderableWidget(opponents);
}
@Override public boolean isPauseScreen() { return false; }
}
