package pvp;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.network.chat.Component;
import java.util.Locale;
/** Chooses a model for the separate server-side bot; never enables client modules. */
final class OpponentScreen extends Screen {
OpponentScreen() { super(Component.literal("Local AI opponents")); }
@Override protected void init() {
var mc=Minecraft.getInstance();
int x=width/2-120, step=Math.max(16,Math.min(24,(height-30)/10)), y=Math.max(16,(height-10*step)/2);
addRenderableOnly(new StringWidget(x,y-14,240,12,Component.literal("Local AI opponents | simulated score"),font));
for(int i=0;i<ModelCatalog.size();i++) {
final int id=i;
String label=String.format(Locale.ROOT,"%s  %.1f%%",ModelCatalog.label(id),ModelCatalog.score(id));
var button=Button.builder(Component.literal(label),b->{
if(!PracticeNativeOpponent.catalogAvailable(mc) || mc.player==null) return;
PracticeClient.stopPractice(mc);
mc.gui.setScreen(null);
mc.player.connection.sendCommand("lolarena start "+id);
}).bounds(x,y+i*step,240,step-2).build();
button.active=PracticeNativeOpponent.catalogAvailable(mc);
addRenderableWidget(button);
}
var prepare=Button.builder(Component.literal("Prepare LOL_Arena kit"),b->{
if(!PracticeNativeOpponent.catalogAvailable(mc) || mc.player==null) return;
mc.player.connection.sendCommand("lolarena prepare");
mc.gui.setScreen(null);
}).bounds(x,y+8*step,240,step-2).build();
prepare.active=PracticeNativeOpponent.catalogAvailable(mc);
addRenderableWidget(prepare);
addRenderableWidget(Button.builder(Component.literal("Back"),b->onClose()).bounds(x,y+9*step,240,step-2).build());
}
@Override public void onClose() { Minecraft.getInstance().gui.setScreen(new PracticeScreen()); }
@Override public boolean isPauseScreen() { return false; }
}
