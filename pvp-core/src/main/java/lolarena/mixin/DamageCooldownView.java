package lolarena.mixin;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
/** Read-only observation for the private training opponent; never alters damage immunity. */
@Mixin(LivingEntity.class)
public interface DamageCooldownView {
@Accessor("damageCooldownTime")
int lolarena$damageCooldown();
}
