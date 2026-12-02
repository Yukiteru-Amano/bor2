package ru.mcfriend.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.donila.friend.client.wheel.WheelScreen;
import net.donila.friend.entity.BoryaEntity;
import net.donila.friend.wheel.WheelShow;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;

/**
 * «Веди меня»: Боря запоминает места (координаты), ты выбираешь метку в колесе (клавиша R), и он идёт впереди.
 * Уходит слишком далеко вперёд: ждёт; ты отстал совсем: возвращается к тебе, потом снова ведёт.
 * Это только его прогулка: ты сам идёшь за ним, ничего за тебя не делается, и на сервер ничего не отправляется.
 */
public final class Guide {
	private enum State {
		LEAD, WAIT, RETURN
	}

	private static final String[] PRESETS = {"Дом", "База", "Шахта", "Портал", "Ферма", "Деревня", "Сундуки", "Интересное", "Другое"};
	private static final double WAIT_FROM = 9.0;
	private static final double RESUME_AT = 5.5;
	private static final double LOST_FROM = 30.0;
	private static final double ARRIVE_AT = 4.5;
	private static final int[] ANGLES = {0, 45, -45, 90, -90, 135};

	private static Memory.Waypoint target;
	private static State state = State.LEAD;
	private static Vec3d hop;
	private static long hopSince;
	private static long waitSince;
	private static long lastTalk;
	private static int blocked;
	private static double markDist = -1;
	private static long markAt;
	private static boolean compassOnly;
	private static boolean lookAtPlayer;
	private static int barAt;

	private Guide() {
	}

	public static boolean active() {
		return target != null;
	}

	public static boolean lookAtPlayer() {
		return lookAtPlayer;
	}

	public static void reset() {
		target = null;
		hop = null;
		compassOnly = false;
		lookAtPlayer = false;
	}

	private static String dimOf(ClientWorld w) {
		return w.getRegistryKey().getValue().toString();
	}

	private static void say(String tag, int prio, Map<String, String> vars) {
		Session s = BoryaOnServers.session();
		if (s != null) {
			s.speak(tag, prio, vars);
		}
	}

	// ---------- ведение ----------

	/** Заполняет план Бори, пока он ведёт. Возвращает false, если сейчас не ведёт (тогда он ходит обычным образом). */
	public static boolean tick(Reflexes.Plan plan, MinecraftClient mc, BoryaEntity b, ClientPlayerEntity p, long nowMs, int age) {
		lookAtPlayer = false;
		if (target == null) {
			return false;
		}
		ClientWorld w = mc.world;
		if (!target.dim.equals(dimOf(w))) {
			say("guide_other_dim", 1, Map.of("wp", target.name));
			reset();
			return false;
		}
		Vec3d goal = Vec3d.ofBottomCenter(new BlockPos(target.x, target.y, target.z));
		double dp = b.getPos().distanceTo(p.getPos());
		double pToGoal = p.getPos().distanceTo(goal);
		if (age >= barAt) {
			barAt = age + 20;
			compass(p, goal);
		}
		if (pToGoal < ARRIVE_AT) {
			say("guide_arrive", 2, Map.of("wp", target.name));
			Voice.playFace(b, 9, 3.0f);
			reset();
			return false;
		}
		if (compassOnly) {
			return false;
		}
		Map<String, String> vars = Map.of("wp", target.name, "dist", String.valueOf((int) pToGoal));
		switch (state) {
			case LEAD -> {
				if (dp > WAIT_FROM) {
					state = State.WAIT;
					waitSince = nowMs;
				}
			}
			case WAIT -> {
				if (dp <= RESUME_AT) {
					state = State.LEAD;
					say("guide_resume", 0, vars);
				} else if (dp > LOST_FROM) {
					state = State.RETURN;
					say("guide_lost", 1, vars);
				} else if (nowMs - waitSince > 7000 && nowMs - lastTalk > 14000) {
					lastTalk = nowMs;
					say("guide_wait", 0, vars);
				}
			}
			case RETURN -> {
				if (dp <= 5.0) {
					state = State.LEAD;
					hop = null;
					say("guide_found", 1, vars);
				}
			}
		}
		plan.mode = Reflexes.Mode.GUIDE;
		plan.crouch = false;
		switch (state) {
			case WAIT -> {
				plan.spot = b.getPos();
				plan.run = false;
				lookAtPlayer = true;
			}
			case RETURN -> {
				plan.spot = p.getPos();
				plan.run = true;
				lookAtPlayer = true;
			}
			default -> {
				plan.run = false;
				plan.spot = nextHop(w, b, goal, nowMs);
				if (compassOnly) {
					plan.mode = Reflexes.Mode.FOLLOW;
					plan.spot = null;
					return false;
				}
			}
		}
		return true;
	}

	private static Vec3d nextHop(ClientWorld w, BoryaEntity b, Vec3d goal, long nowMs) {
		// прогресс: раз в 8 секунд ход к цели должен сократиться хотя бы на 2 блока, иначе пробуем обойти иначе
		double toGoal = b.getPos().distanceTo(goal);
		if (markDist < 0 || nowMs - markAt > 8000) {
			if (markDist >= 0 && markDist - toGoal < 2.0) {
				blocked++;
				hop = null;
				if (blocked >= ANGLES.length) {
					compassOnly = true;
					say("guide_stuck", 1, Map.of("wp", target.name));
					return null;
				}
			} else if (markDist >= 0) {
				blocked = Math.max(0, blocked - 1);
			}
			markDist = toGoal;
			markAt = nowMs;
		}
		if (hop == null || b.getPos().distanceTo(hop) < 3.0 || nowMs - hopSince > 10000) {
			double dx = goal.x - b.getX();
			double dz = goal.z - b.getZ();
			double dist = Math.hypot(dx, dz);
			if (dist <= 16.0) {
				hop = goal;
			} else {
				double ang = Math.atan2(dz, dx) + Math.toRadians(ANGLES[Math.min(blocked, ANGLES.length - 1)]);
				double step = 15.0;
				double hx = b.getX() + Math.cos(ang) * step;
				double hz = b.getZ() + Math.sin(ang) * step;
				while (step > 6.0 && !w.getChunkManager().isChunkLoaded(((int) Math.floor(hx)) >> 4, ((int) Math.floor(hz)) >> 4)) {
					step -= 3.0;
					hx = b.getX() + Math.cos(ang) * step;
					hz = b.getZ() + Math.sin(ang) * step;
				}
				int top = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, (int) Math.floor(hx), (int) Math.floor(hz));
				// под землёй (цель глубже поверхности) идём на высоте цели, иначе по поверхности
				double hy = goal.y < top - 6 ? Math.min(goal.y, b.getY()) : top;
				hop = new Vec3d(hx, hy, hz);
			}
			hopSince = nowMs;
		}
		return hop;
	}

	private static void compass(ClientPlayerEntity p, Vec3d goal) {
		double dx = goal.x - p.getX();
		double dz = goal.z - p.getZ();
		double bearing = Math.toDegrees(Math.atan2(dz, dx)) - 90.0;
		double rel = ((bearing - p.getYaw()) % 360.0 + 540.0) % 360.0 - 180.0;
		String[] arrows = {"↑", "↗", "→", "↘", "↓", "↙", "←", "↖"};
		int i = (int) Math.round(((rel + 360.0) % 360.0) / 45.0) % 8;
		int dist = (int) Math.hypot(dx, dz);
		String vert = Math.abs(goal.y - p.getY()) > 6 ? (goal.y > p.getY() ? " ⬆" : " ⬇") : "";
		p.sendMessage(Text.literal(arrows[i] + " " + target.name + " · " + dist + " бл" + vert + (compassOnly ? " · дальше без Бори" : "")), true);
	}

	public static void start(Memory.Waypoint w) {
		target = w;
		state = State.LEAD;
		hop = null;
		blocked = 0;
		markDist = -1;
		compassOnly = false;
		lastTalk = 0;
	}

	public static void stop() {
		reset();
	}

	// ---------- колесо ----------

	/** Открывает колесо оригинального мода со своим содержимым (вместо ответа сервера, которого нет). */
	public static void openWheel(MinecraftClient mc) {
		Session s = BoryaOnServers.session();
		ClientPlayerEntity p = mc.player;
		if (s == null || p == null || mc.world == null || mc.currentScreen != null) {
			return;
		}
		if (!s.companion().present()) {
			p.sendMessage(Text.literal("Боря сейчас не рядом"), true);
			return;
		}
		Memory.ServerRec rec = s.record();
		String dim = dimOf(mc.world);
		List<WheelShow.Ответ> list = new ArrayList<>();
		if (active()) {
			list.add(new WheelShow.Ответ("stop", "Хватит вести", true, ""));
		}
		if (rec.wps().isEmpty()) {
			list.add(new WheelShow.Ответ("none", "Меток пока нет", false, "запомни первую", "Вести к метке"));
		}
		for (Memory.Waypoint w : rec.wps()) {
			boolean same = w.dim.equals(dim);
			int d = (int) Math.hypot(w.x - p.getX(), w.z - p.getZ());
			list.add(new WheelShow.Ответ("go:" + w.id, same ? w.name + " · " + d + " бл" : w.name, same, same ? "" : "другое измерение", "Вести к метке"));
		}
		for (String name : PRESETS) {
			list.add(new WheelShow.Ответ("mem:" + name, name, true, "", "Запомнить здесь"));
		}
		for (Memory.Waypoint w : rec.wps()) {
			list.add(new WheelShow.Ответ("del:" + w.id, "Забыть: " + w.name, true, "", "Забыть метку"));
		}
		list.add(new WheelShow.Ответ("chat:server", "Где мы?", true, "", "Поболтать"));
		list.add(new WheelShow.Ответ("chat:time", "Сколько мы вместе?", true, "", "Поболтать"));
		list.add(new WheelShow.Ответ("chat:players", "Кого ты знаешь?", true, "", "Поболтать"));
		list.add(new WheelShow.Ответ("chat:deaths", "Как я играю?", true, "", "Поболтать"));
		mc.setScreen(new WheelScreen(new WheelShow(active() ? "Ведём к: " + target.name : "Что делаем?", list, Long.MIN_VALUE)));
	}

	/** Выбор в колесе (приходит вместо пакета на сервер). */
	public static void pick(String id) {
		MinecraftClient mc = MinecraftClient.getInstance();
		Session s = BoryaOnServers.session();
		ClientPlayerEntity p = mc.player;
		if (s == null || p == null || mc.world == null) {
			return;
		}
		Memory.ServerRec rec = s.record();
		if (id.equals("stop")) {
			stop();
			say("guide_stop", 1, Map.of());
		} else if (id.startsWith("chat:")) {
			chat(s, rec, id.substring(5));
		} else if (id.startsWith("go:")) {
			int n = parse(id.substring(3));
			for (Memory.Waypoint w : rec.wps()) {
				if (w.id == n) {
					start(w);
					say("guide_start", 2, Map.of("wp", w.name, "dist", String.valueOf((int) Math.hypot(w.x - p.getX(), w.z - p.getZ()))));
					Voice.playFace(s.companion().entity(), 9, 3.0f);
					return;
				}
			}
		} else if (id.startsWith("mem:")) {
			BlockPos pos = p.getBlockPos();
			Memory.Waypoint w = rec.addWp(id.substring(4), dimOf(mc.world), pos.getX(), pos.getY(), pos.getZ(), false);
			s.saveSoon();
			say("guide_saved", 2, Map.of("wp", w.name, "dist", "0"));
		} else if (id.startsWith("del:")) {
			int n = parse(id.substring(4));
			String name = "";
			for (Memory.Waypoint w : rec.wps()) {
				if (w.id == n) {
					name = w.name;
				}
			}
			rec.wps().removeIf(w -> w.id == n);
			if (target != null && target.id == n) {
				stop();
			}
			s.saveSoon();
			say("guide_deleted", 1, Map.of("wp", name, "dist", "0"));
		}
	}

	/** Разговор по памяти: просто строки с подставленными числами из config/mcfriend_client_memory.json. */
	private static void chat(Session s, Memory.ServerRec rec, String topic) {
		long now = System.currentTimeMillis();
		switch (topic) {
			case "server" -> {
				long days = rec.firstJoin == 0 ? 0 : Math.max(0, (now - rec.firstJoin) / 86_400_000L);
				say("chat_server", 2, Map.of("n", String.valueOf(rec.visits), "days", String.valueOf(days), "mc", String.valueOf(rec.wps().size())));
			}
			case "time" -> say("chat_time", 2, Map.of("h", String.valueOf(rec.minutes / 60), "m", String.valueOf(rec.minutes % 60)));
			case "players" -> {
				String best = null;
				int meet = 0;
				for (Map.Entry<String, Memory.PlayerRec> e : rec.players.entrySet()) {
					if (e.getValue().meetings > meet) {
						meet = e.getValue().meetings;
						best = e.getKey();
					}
				}
				if (best == null) {
					say("chat_players_none", 2, Map.of());
				} else {
					say("chat_players", 2, Map.of("player", best, "meet", String.valueOf(meet), "count", String.valueOf(rec.players.size())));
				}
			}
			case "deaths" -> say(rec.deaths == 0 ? "chat_deaths_none" : "chat_deaths", 2, Map.of("deaths", String.valueOf(rec.deaths)));
			default -> {
			}
		}
	}

	private static int parse(String s) {
		try {
			return Integer.parseInt(s);
		} catch (NumberFormatException e) {
			return -1;
		}
	}
}
