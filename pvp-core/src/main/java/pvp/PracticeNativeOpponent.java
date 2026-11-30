package pvp;
import java.util.UUID;
import java.util.function.BiPredicate;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
/** Optional local server registration; never accepts a name or a remote server as proof. */
final class PracticeNativeOpponent {
@SuppressWarnings("unchecked")
static boolean registered(Minecraft mc,LivingEntity entity) {
if(!PracticeGhost.local(mc) || entity==null || !(entity instanceof Player) || entity==mc.player) return false;
Object share=FabricLoader.getInstance().getObjectShare().get("lol_native_arena:local_opponent_v1");
if(!(share instanceof BiPredicate<?,?>)) return false;
try { return ((BiPredicate<Object,UUID>)share).test(mc.getSingleplayerServer(),entity.getUUID()); }
catch(RuntimeException ex) { return false; }
}
static boolean catalogAvailable(Minecraft mc) {
return PracticeGhost.local(mc) && Integer.valueOf(ModelCatalog.size()).equals(FabricLoader.getInstance().getObjectShare().get("lol_native_arena:catalog_size_v1"));
}
private PracticeNativeOpponent() {}
}
