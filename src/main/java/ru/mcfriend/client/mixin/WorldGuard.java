package ru.mcfriend.client.mixin;

import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.mcfriend.client.Companion;

/** Второй замок: пока тикает локальный Боря, он не может поменять ни одного блока в клиентском мире (двери, блоки, всё). */
@Mixin(World.class)
public abstract class WorldGuard {
	@Inject(method = "setBlockState(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/BlockState;II)Z", at = @At("HEAD"), cancellable = true, require = 0)
	private void mcfriendClient$noEdits(BlockPos pos, BlockState state, int flags, int depth, CallbackInfoReturnable<Boolean> cir) {
		if (Companion.ticking && ((World) (Object) this).isClient) {
			cir.setReturnValue(false);
		}
	}
}
