package ru.mcfriend.client.mixin;

import net.donila.friend.entity.WalkerEntity;
import net.donila.friend.move.Move;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ru.mcfriend.client.Companion;

/**
 * Третий замок: у оригинального ходока есть «копать» (трещины на блоке, ломание), «класть» и «шахта вниз».
 * Пока у нас локальный Боря, эти действия не выполняются совсем: ни трещин на блоках, ни изменений мира.
 */
@Mixin(value = WalkerEntity.class, remap = false)
public abstract class WalkerWorkGuard {
	@Inject(method = "mine", at = @At("HEAD"), cancellable = true, require = 0)
	private void mcfriendClient$noMine(Move move, CallbackInfoReturnable<Boolean> cir) {
		if (Companion.noWork) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "lay", at = @At("HEAD"), cancellable = true, require = 0)
	private void mcfriendClient$noLay(Move move, CallbackInfoReturnable<Boolean> cir) {
		if (Companion.noWork) {
			cir.setReturnValue(false);
		}
	}

	@Inject(method = "dryShaft", at = @At("HEAD"), cancellable = true, require = 0)
	private void mcfriendClient$noShaft(Move move, CallbackInfoReturnable<Boolean> cir) {
		if (Companion.noWork) {
			cir.setReturnValue(false);
		}
	}
}
