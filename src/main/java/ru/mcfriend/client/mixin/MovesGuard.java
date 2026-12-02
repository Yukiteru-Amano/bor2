package ru.mcfriend.client.mixin;

import java.util.List;
import net.donila.friend.move.Move;
import net.donila.friend.move.Moves;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import ru.mcfriend.client.Companion;

/**
 * Оригинальный Боря умеет в пути ломать блоки, ставить столбы и мосты и копать шахты. На чужом сервере это
 * превратилось бы в «призрачные» блоки только у тебя на экране, да и вообще так нельзя. Пока у нас есть
 * локальный Боря, выкидываем из планировщика все ходы, которые что-то ломают, ставят или открывают.
 * Ходить, прыгать, плавать и лазить он продолжает как раньше.
 */
@Mixin(value = Moves.class, remap = false)
public abstract class MovesGuard {
	@Inject(method = "from", at = @At("TAIL"), require = 0)
	private static void mcfriendClient$noWork(BlockView level, BlockPos at, Moves.Body body, List<Move> out, CallbackInfo ci) {
		if (!Companion.noWork) {
			return;
		}
		out.removeIf(m -> {
			Move.Kind k = m.kind();
			return k == Move.Kind.DIG || k == Move.Kind.DRY_SHAFT || k == Move.Kind.PILLAR || k == Move.Kind.BRIDGE
					|| k == Move.Kind.DOOR || !m.breaks().isEmpty();
		});
	}
}
