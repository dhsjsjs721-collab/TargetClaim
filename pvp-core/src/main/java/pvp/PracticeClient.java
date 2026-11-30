package pvp;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.Path;
import java.io.IOException;
public final class PracticeClient implements ClientModInitializer {
static boolean guiLocked;
static CombatSettings settings=CombatSettings.defaults();
private static ClientPreferences preferences=ClientPreferences.defaults();
private static Object hotkeyWorld,hotkeyPlayer;
private static boolean hotkeyActive,hotkeyHeld;
private static final ActionArbiter arbiter=new ActionArbiter();
private static final TickWatchdog watchdog=new TickWatchdog();
private static int hudTicks;
private static boolean orbitHeld,mobHeld;
static boolean hotkeyActive() { return hotkeyActive; }
static void stopPractice(Minecraft mc) {
var s=settings;
settings=new CombatSettings(false,false,s.horizontalSpeed(),s.verticalSpeed(),s.fov());
hotkeyActive=false; hotkeyWorld=null; hotkeyPlayer=null;
PracticeFreeLook.stop(mc,true);
PracticeCombat.finishPractice();
PracticeSupport.reset(); arbiter.reset(); hudTicks=0;
PracticeCombat.autoMove=false;
PracticeCombat.clearServerTarget();
PracticeCombat.releaseInput(mc);
}
private static void togglePractice(Minecraft mc) {
if(mc.player==null || mc.level==null) return;
if(hotkeyActive || !PracticeGhost.local(mc) && (settings.aimEnabled() || settings.triggerEnabled() || PracticeCombat.autoMove)) {
stopPractice(mc);
mc.gui.hud.setOverlayMessage(Component.literal("Land of Losers: OFF"),false);
return;
}
startPractice(mc,false);
}
private static void startPractice(Minecraft mc,boolean mob) {
boolean local=PracticeGhost.local(mc);
if(local && !preferences.hasLocalModules()) {
PracticeCombat.selectionReason("В меню выключены AimAssist и AutoCritical");
mc.gui.hud.setOverlayMessage(Component.literal(PracticeCombat.selectionReason()),false); return;
}
String name=PracticeCombat.selectNearestPracticeTarget(mc,mob);
if(name==null) {
mc.gui.hud.setOverlayMessage(Component.literal(PracticeCombat.selectionReason()),false);
return;
}
var s=settings;
settings=new CombatSettings(!local || preferences.localAim(),!local || preferences.localTrigger(),s.horizontalSpeed(),s.verticalSpeed(),s.fov());
PracticeCombat.autoMove=!local || preferences.localMove();
hotkeyActive=true; hotkeyWorld=mc.level; hotkeyPlayer=mc.player;
PracticeCombat.beginPractice(mc);
mc.gui.hud.setOverlayMessage(Component.literal("Land of Losers: ON | "+name),false);
}
private static void checkHotkeySession(Minecraft mc) {
if(hotkeyActive && ((!settings.aimEnabled() && !settings.triggerEnabled()) || mc.level!=hotkeyWorld || mc.player!=hotkeyPlayer || mc.player==null || !mc.player.isAlive() || mc.player.isSpectator() || mc.player.isCreative() || !PracticeCombat.hasLockedTarget(mc))) stopPractice(mc);
}
static Path calibrationFile() { return FabricLoader.getInstance().getConfigDir().resolve("land-of-losers-calibration.csv"); }
private static Path configFile() { return FabricLoader.getInstance().getConfigDir().resolve("land-of-losers.properties"); }
static void savePreferences() {
preferences=new ClientPreferences(settings.fov(),false,preferences.localAim(),preferences.localTrigger(),preferences.localMove());
try { preferences.write(configFile()); }
catch(IOException | IllegalArgumentException | SecurityException ex) { System.err.println("Land of Losers preferences: "+ex.getMessage()); }
}
private static void loadPreferences() {
ClientPreferences p=ClientPreferences.defaults();
try { p=ClientPreferences.read(configFile()); }
catch(IOException | IllegalArgumentException | SecurityException ex) { System.err.println("Land of Losers preferences: "+ex.getMessage()); }
preferences=p;
var s=CombatSettings.defaults();
settings=new CombatSettings(false,false,s.horizontalSpeed(),s.verticalSpeed(),p.fov());
PracticeCombat.autoMove=false;
}
static boolean menuAim(Minecraft mc) { return PracticeGhost.local(mc)?preferences.localAim():settings.aimEnabled(); }
static boolean menuTrigger(Minecraft mc) { return PracticeGhost.local(mc)?preferences.localTrigger():settings.triggerEnabled(); }
static boolean menuMove(Minecraft mc) { return PracticeGhost.local(mc)?preferences.localMove():PracticeCombat.autoMove; }
static void setMenuModules(Minecraft mc,boolean aim,boolean trigger,boolean move) {
var s=settings;
if(PracticeGhost.local(mc)) {
preferences=new ClientPreferences(s.fov(),false,aim,trigger,move);
savePreferences();
if(!hotkeyActive) return;
if(!aim && !trigger) { stopPractice(mc); return; }
}
settings=new CombatSettings(aim,trigger,s.horizontalSpeed(),s.verticalSpeed(),s.fov());
PracticeCombat.autoMove=move;
}
private static boolean modulesEnabled() { return settings.aimEnabled() || settings.triggerEnabled(); }
private static boolean manualInput(Minecraft mc) { return mc.options.keyAttack.isDown() || mc.options.keyUse.isDown(); }
private static void failClosed(Minecraft mc,String reason,RuntimeException failure) {
PracticeCombat.controlFault(reason);
try { stopPractice(mc); }
finally { watchdog.reset(); arbiter.reset(); PracticeCombat.releaseInput(mc); }
System.err.println("Land of Losers: "+reason);
if(failure!=null) failure.printStackTrace(System.err);
}
private static void guarded(Minecraft mc,boolean start,Runnable callback) {
boolean paired=start?watchdog.start():watchdog.end();
if(!paired) {
if(modulesEnabled() || hotkeyActive) failClosed(mc,start?"Missing END callback":"Missing START callback",null);
return;
}
long begin=System.nanoTime();
try { callback.run(); }
catch(RuntimeException failure) { failClosed(mc,start?"START callback failed":"END callback failed",failure); }
finally { PracticeCombat.callbackTime(start,TickWatchdog.elapsed(begin,System.nanoTime())); }
}
public void onInitializeClient() {
loadPreferences();
CalibrationHistory.load(calibrationFile());
PracticeGhost.register();
var category=KeyMapping.Category.register(Identifier.fromNamespaceAndPath("pvp_practice","practice"));
var key=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.pvp_practice.open",InputConstants.Type.KEYBOARD,InputConstants.KEY_DOWN,category));
var toggle=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.pvp_practice.toggle",InputConstants.Type.KEYBOARD,InputConstants.KEY_R,category));
var mob=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.pvp_practice.mob",InputConstants.Type.KEYBOARD,InputConstants.KEY_U,category));
var orbit=KeyMappingHelper.registerKeyMapping(new KeyMapping("key.pvp_practice.orbit",InputConstants.Type.KEYBOARD,InputConstants.KEY_F6,category));
ClientTickEvents.START_CLIENT_TICK.register(client -> guarded(client,true,()->{
checkHotkeySession(client);
boolean pressed=false;
while(toggle.consumeClick()) pressed=true;
if(pressed && !hotkeyHeld && client.gui.screen()==null) togglePractice(client);
hotkeyHeld=toggle.isDown();
boolean mobPressed=false;
while(mob.consumeClick()) mobPressed=true;
if(mobPressed && !mobHeld && !pressed && client.gui.screen()==null) {
if(!PracticeGhost.local(client) || manualInput(client)) {
PracticeCombat.selectionReason(!PracticeGhost.local(client)?"U: только одиночный мир без LAN":"U: отпустите ЛКМ и ПКМ");
client.gui.hud.setOverlayMessage(Component.literal(PracticeCombat.selectionReason()),false);
} else { stopPractice(client); startPractice(client,true); }
}
mobHeld=mob.isDown();
boolean orbitPressed=false;
while(orbit.consumeClick()) orbitPressed=true;
if(orbitPressed && !orbitHeld && client.gui.screen()==null) PracticeFreeLook.toggle(client);
orbitHeld=orbit.isDown();
boolean availableAtStart=PracticeCombat.controlAvailable(client),manualAtStart=manualInput(client);
if(hotkeyActive && !PracticeCombat.nativeOpponentLocked(client)) PracticeSupport.observe(client,!availableAtStart || manualAtStart);
var owner=arbiter.begin(modulesEnabled(),availableAtStart,manualAtStart);
if(owner==ActionArbiter.Owner.COMBAT) {
if(hotkeyActive && !PracticeCombat.nativeOpponentLocked(client) && arbiter.supportEligible() && PracticeSupport.tick(client,PracticeCombat.supportDistance(client))) {
arbiter.claimSupport();
PracticeCombat.supportPause(client,PracticeSupport.status());
} else PracticeCombat.startTick(client,settings);
} else if(owner!=ActionArbiter.Owner.IDLE) { PracticeSupport.idleTick(); PracticeCombat.controlPause(client,owner.name(),true); }
else PracticeCombat.finishPractice();
}));
ClientTickEvents.END_CLIENT_TICK.register(client -> guarded(client,false,()->{
PracticeCombat.releaseInput(client);
while(key.consumeClick()) {
if(!guiLocked && client.player != null && client.gui.screen()==null) client.gui.setScreen(new PracticeScreen());
}
checkHotkeySession(client);
var startOwner=arbiter.owner();
boolean active=modulesEnabled(),available=PracticeCombat.controlAvailable(client),manual=manualInput(client);
if(arbiter.finish(active,available,manual)) PracticeCombat.tick(client,settings);
else if(active && startOwner==ActionArbiter.Owner.COMBAT) PracticeCombat.controlPause(client,manual?"MANUAL":"PAUSED",false);
PracticeFreeLook.tick(client);
PracticeCombat.captureFrame(client);
if(hotkeyActive && client.gui.screen()==null && ++hudTicks>=20) {
hudTicks=0;
client.gui.hud.setOverlayMessage(Component.literal(PracticeCombat.targetSummary(client)+" | "+PracticeSupport.inventorySummary(client)),false);
}
}));
ScreenEvents.BEFORE_INIT.register((client,screen,w,h) -> {
if(screen instanceof PracticeScreen) ScreenKeyboardEvents.beforeKeyPress(screen).register((s,event) -> {
if(key.matches(event)) client.gui.setScreen(null);
});
});
}
}
