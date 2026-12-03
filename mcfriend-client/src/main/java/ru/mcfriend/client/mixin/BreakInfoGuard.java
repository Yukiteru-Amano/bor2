package ru.mcfriend.client.mixin;

import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.mcfriend.client.Companion;

/** Трещины на блоке (прогресс ломания) от локального Бори не показываем, даже если что-то проскочит. */
@Mixin(ClientWorld.class)
public abstract class BreakInfoGuard {
	@Inject(method = "setBlockBreakingInfo", at = @At("HEAD"), cancellable = true, require = 0)
	private void mcfriendClient$noCracks(int entityId, BlockPos pos, int progress, CallbackInfo ci) {
		if (Companion.ticking) {
			ci.cancel();
		}
	}
}
