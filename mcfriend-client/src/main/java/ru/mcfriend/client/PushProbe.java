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
	private static net.minecraft.entity.Entity lastPlayer;
	private static int sinceJoin;
	private static long lastLogTick;

	private PushProbe() {
	}

	public static void tick(MinecraftClient mc, Companion c) {
		ClientPlayerEntity p = mc.player;
		if (p == null || mc.world == null) {
			return;
		}
		if (p != lastPlayer) {
			lastPlayer = p;
			sinceJoin = 0;
			lastPos = p.getPos();
			lastVel = Vec3d.ZERO;
			return;
		}
		sinceJoin++;
		Vec3d vel = p.getPos().subtract(lastPos);
		Vec3d prevVel = lastVel;
		lastVel = vel;
		lastPos = p.getPos();
		// первые 20 секунд после входа не смотрим: там сервер сам расставляет тебя и грузит чанки
		if (written >= 12 || sinceJoin < 400 || mc.currentScreen != null || p.hasVehicle() || sinceJoin - lastLogTick < 40) {
			return;
		}
		boolean keys = mc.options.forwardKey.isPressed() || mc.options.backKey.isPressed() || mc.options.leftKey.isPressed()
				|| mc.options.rightKey.isPressed() || mc.options.jumpKey.isPressed();
		double dv = Math.hypot(vel.x - prevVel.x, vel.z - prevVel.z);
		if (!keys && dv > 0.12) {
			written++;
			lastLogTick = sinceJoin;
			Entity b = c == null ? null : c.entity();
			StringBuilder sb = new StringBuilder();
			for (Entity e : mc.world.getEntities()) {
				if (e == p || e == b) {
					continue;
				}
				double d = e.distanceTo(p);
				if (d < 2.0) {
					sb.append("\n    ").append(e.getClass().getName()).append(" id=").append(e.getId())
							.append(" имя=").append(e.getName().getString())
							.append(" uuid=").append(e.getUuid().equals(p.getUuid()) ? "ТВОЙ" : "чужой")
							.append(" расстояние=").append(String.format("%.2f", d))
							.append(" камера=").append(e == mc.getCameraEntity())
							.append(" пассажир=").append(e.hasVehicle())
							.append(" сдвиг=").append(String.format("(%.2f; %.2f; %.2f)", e.getX() - p.getX(), e.getY() - p.getY(), e.getZ() - p.getZ()));
				}
			}
			BoryaOnServers.LOG.warn("ТОЛЧОК: скорость за тик +{} (без клавиш); Боря {}; на земле={}; камера={}; рядом (до 2 бл):{}",
					String.format("%.2f", dv),
					b == null ? "нет" : String.format("%.1f бл%s", b.distanceTo(p), BoryaOnServers.hidden ? " (скрыт)" : ""),
					p.isOnGround(), mc.getCameraEntity() == p ? "ты" : "другая", sb.length() == 0 ? " никого" : sb.toString());
		}
	}
}
