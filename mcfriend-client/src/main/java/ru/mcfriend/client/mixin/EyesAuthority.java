package ru.mcfriend.client.mixin;

import net.donila.friend.face.Eyes;
import net.minecraft.world.World;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import ru.mcfriend.client.Companion;

/**
 * В оригинале лицо Бори (моргание, куда смотрят зрачки, выражения) считает сервер, а клиент только читает готовое.
 * У нас сервера нет, поэтому для нашего Бори говорим этим методам, что «мы не на клиенте», и они считают лицо у нас.
 * (Методы с русскими именами Mixin выбрать не умеет, поэтому здесь только tick; выражения лица запускает Voice напрямую.)
 * Результат пишется в то же синхронизируемое поле, которое рисует оригинальный рендерер.
 */
@Mixin(value = Eyes.class, remap = false)
public abstract class EyesAuthority {
	@Redirect(method = "tick",
			at = @At(value = "FIELD", target = "Lnet/minecraft/world/World;isClient:Z", remap = true), require = 0)
	private boolean mcfriendClient$notClient(World world) {
		return world.isClient && !Companion.ownsWorld(world);
	}
}
