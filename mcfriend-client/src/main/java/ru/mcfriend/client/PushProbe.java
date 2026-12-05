package ru.mcfriend.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;

/**
 * Диагностика «меня что-то толкает»: если твоя скорость резко изменилась за один тик, а ты ничего не нажимал,
 * пишем в лог, где был Боря и кто ещё рядом. Лог mcfriend_client / WARN «ТОЛЧОК». Не больше 25 записей за запуск.
 */
public final class PushProbe {
	private static Vec3d lastVel = Vec3d.ZERO;
	private static Vec3d lastPos = Vec3d.ZERO;
	private static int written;

	private PushProbe() {
	}

	public static void tick(MinecraftClient mc, Companion c) {
		ClientPlayerEntity p = mc.player;
		if (p == null || mc.world == null) {
			return;
		}
		Vec3d vel = p.getPos().subtract(lastPos);
		Vec3d prevVel = lastVel;
		lastVel = vel;
		lastPos = p.getPos();
		if (written >= 25 || mc.currentScreen != null || p.hasVehicle()) {
			return;
		}
		boolean keys = mc.options.forwardKey.isPressed() || mc.options.backKey.isPressed() || mc.options.leftKey.isPressed()
				|| mc.options.rightKey.isPressed() || mc.options.jumpKey.isPressed();
		double dv = Math.hypot(vel.x - prevVel.x, vel.z - prevVel.z);
		if (!keys && dv > 0.12) {
			written++;
			Entity b = c == null ? null : c.entity();
			String near = "нет";
			double best = 99;
			for (Entity e : mc.world.getEntities()) {
				if (e == p || e == b) {
					continue;
				}
				double d = e.distanceTo(p);
				if (d < best) {
					best = d;
					near = e.getType().getUntranslatedName() + " " + String.format("%.1f", d) + " бл";
				}
			}
			BoryaOnServers.LOG.warn("ТОЛЧОК: скорость за тик +{} (без клавиш); Боря {}; ближайший другой: {}; на земле={}",
					String.format("%.2f", dv),
					b == null ? "нет" : String.format("%.1f бл%s", b.distanceTo(p), BoryaOnServers.hidden ? " (скрыт)" : ""),
					near, p.isOnGround());
		}
	}
}
