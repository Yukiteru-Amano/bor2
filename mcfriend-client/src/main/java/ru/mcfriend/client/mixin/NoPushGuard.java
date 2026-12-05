package ru.mcfriend.client.mixin;

import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.mcfriend.client.Companion;

/**
 * Локальный Боря существует только у тебя на экране, сервер о нём не знает. Если он толкает тебя или других
 * (а он ходит вплотную), толчок виден только клиенту: тебя «двигает» и откатывает. Поэтому никого не толкаем
 * и сами не толкаемся.
 */
@Mixin(Entity.class)
public abstract class NoPushGuard {
	@Inject(method = "pushAwayFrom(Lnet/minecraft/entity/Entity;)V", at = @At("HEAD"), cancellable = true, require = 0)
	private void mcfriendClient$noPush(Entity other, CallbackInfo ci) {
		if (Companion.isOurs((Entity) (Object) this) || Companion.isOurs(other)) {
			ci.cancel();
		}
	}
}
