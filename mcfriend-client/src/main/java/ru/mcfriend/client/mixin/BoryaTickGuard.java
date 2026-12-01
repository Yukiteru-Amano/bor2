package ru.mcfriend.client.mixin;

import net.donila.friend.entity.BoryaEntity;
import net.donila.friend.face.Eyes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import ru.mcfriend.client.Companion;

/**
 * Страховка: если расчёт лица на клиенте вдруг падает, то игра не вылетает, а мимика просто отключается.
 */
@Mixin(value = BoryaEntity.class, remap = false)
public abstract class BoryaTickGuard {
	@Redirect(method = {"method_5773", "tick"},
			at = @At(value = "INVOKE", target = "Lnet/donila/friend/face/Eyes;tick()V"), require = 0)
	private void mcfriendClient$safeEyes(Eyes eyes) {
		try {
			eyes.tick();
		} catch (RuntimeException e) {
			Companion.eyesFailed(e);
		}
	}
}
