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

	private static String onOff(boolean v) {
		return v ? " · вкл" : " · выкл";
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
				hop = pickHop(w, b, goal, dx, dz);
			}
			hopSince = nowMs;
		}
		return hop;
	}

	/** Точка на ближайшем безопасном участке в сторону цели: чанк загружен, не вода и не обрыв, высота близка к его. */
	private static Vec3d pickHop(ClientWorld w, BoryaEntity b, Vec3d goal, double dx, double dz) {
		double base = Math.atan2(dz, dx) + Math.toRadians(ANGLES[Math.min(blocked, ANGLES.length - 1)]);
		double[] spread = {0, 20, -20, 40, -40};
		double[] steps = {12.0, 8.0, 5.0};
		for (double step : steps) {
			for (double sp : spread) {
				double ang = base + Math.toRadians(sp);
				int hx = (int) Math.floor(b.getX() + Math.cos(ang) * step);
				int hz = (int) Math.floor(b.getZ() + Math.sin(ang) * step);
				if (!w.getChunkManager().isChunkLoaded(hx >> 4, hz >> 4)) {
					continue;
				}
				int top = w.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, hx, hz);
				boolean underground = goal.y < top - 6;
				double hy = underground ? Math.min(goal.y, b.getY()) : top;
				if (!underground) {
					if (Math.abs(top - b.getY()) > 6 || !w.getFluidState(new BlockPos(hx, top - 1, hz)).isEmpty()) {
						continue;
					}
				}
				return new Vec3d(hx + 0.5, hy, hz + 0.5);
			}
		}
		// ничего подходящего: короткий шаг прямо
		double ang = base;
		return new Vec3d(b.getX() + Math.cos(ang) * 5.0, b.getY(), b.getZ() + Math.sin(ang) * 5.0);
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
		java.util.List<java.util.Map.Entry<String, Memory.PlayerRec>> known = new ArrayList<>(rec.players.entrySet());
		known.sort(java.util.Comparator.comparingLong((java.util.Map.Entry<String, Memory.PlayerRec> e) -> e.getValue().lastSeen).reversed());
		int pn = 0;
		for (java.util.Map.Entry<String, Memory.PlayerRec> e : known) {
			if (pn++ >= 8) {
				break;
			}
			String nick = e.getKey();
			int r = e.getValue().rel;
			String folder = "Игроки/" + nick + (r > 0 ? " ♥" : r < 0 ? " ✖" : "");
			list.add(new WheelShow.Ответ("rel:" + nick + ":friend", "Друг", r <= 0, "уже друг", folder));
			list.add(new WheelShow.Ответ("rel:" + nick + ":foe", "Недруг", r >= 0, "уже недруг", folder));
			list.add(new WheelShow.Ответ("rel:" + nick + ":none", "Обычный", r != 0, "и так обычный", folder));
		}
		list.add(new WheelShow.Ответ("game:rps:rock", "Камень", true, "", "Играем/Камень-ножницы-бумага"));
		list.add(new WheelShow.Ответ("game:rps:scissors", "Ножницы", true, "", "Играем/Камень-ножницы-бумага"));
		list.add(new WheelShow.Ответ("game:rps:paper", "Бумага", true, "", "Играем/Камень-ножницы-бумага"));
		for (int i = 1; i <= 5; i++) {
			list.add(new WheelShow.Ответ("game:guess:" + i, String.valueOf(i), true, "", "Играем/Угадай число 1-5"));
		}
		list.add(new WheelShow.Ответ("game:coin:heads", "Орёл", true, "", "Играем/Монетка"));
		list.add(new WheelShow.Ответ("game:coin:tails", "Решка", true, "", "Играем/Монетка"));
		list.add(new WheelShow.Ответ("game:yesno", "Да или нет?", true, "", "Играем"));
		boolean stay = s.companion().staying();
		list.add(new WheelShow.Ответ("ord:call", "Ко мне", true, "", "Приказы"));
		list.add(new WheelShow.Ответ(stay ? "ord:follow" : "ord:stay", stay ? "Иди за мной" : "Жди здесь", true, "", "Приказы"));
		list.add(new WheelShow.Ответ("ord:hide", BoryaOnServers.hidden ? "Показаться" : "Спрятаться", true, "", "Приказы"));
		Config cf = BoryaOnServers.config;
		list.add(new WheelShow.Ответ("cfg:lookAtPlayer", "Смотреть на меня" + onOff(cf.lookAtPlayer), true, "", "Настройки"));
		list.add(new WheelShow.Ответ("cfg:inspectMobs", "Осматривать мобов" + onOff(cf.inspectMobs), true, "", "Настройки"));
		list.add(new WheelShow.Ответ("cfg:rainShelter", "Прятаться от дождя" + onOff(cf.rainShelter), true, "", "Настройки"));
		list.add(new WheelShow.Ответ("cfg:care", "Заботиться (перерыв, сон)" + onOff(cf.care), true, "", "Настройки"));
		list.add(new WheelShow.Ответ("cfg:biomeComments", "Комментировать биомы" + onOff(cf.biomeComments), true, "", "Настройки"));
		list.add(new WheelShow.Ответ("cfg:storyLines", "Тёплые воспоминания" + onOff(cf.storyLines), true, "", "Настройки"));
		list.add(new WheelShow.Ответ("cfg:dist", "Держится: " + (cf.followScale < 0.9 ? "ближе" : cf.followScale > 1.2 ? "дальше" : "обычно"), true, "", "Настройки"));
		list.add(new WheelShow.Ответ("cfg:tp", "Телепорт к тебе от " + cf.teleportFrom + " бл", true, "", "Настройки"));
		list.add(new WheelShow.Ответ("cfg:talk", "Болтливость: " + (cf.talkativeness <= 0 ? "тихо" : cf.talkativeness >= 2 ? "много" : "обычно"), true, "", "Настройки"));
		list.add(new WheelShow.Ответ("diary:here", "Этот сервер", true, "", "Дневник"));
		list.add(new WheelShow.Ответ("diary:character", "Характер Бори", true, "", "Дневник"));
		list.add(new WheelShow.Ответ("diary:servers", "Серверы", true, "", "Дневник"));
		list.add(new WheelShow.Ответ("diary:players", "Игроки здесь", true, "", "Дневник"));
		list.add(new WheelShow.Ответ("diary:forget_server", "Забыть этот сервер", true, "", "Дневник/Забыть (осторожно)"));
		list.add(new WheelShow.Ответ("diary:forget_all", "Забыть вообще всё", true, "", "Дневник/Забыть (осторожно)"));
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
		} else if (id.startsWith("game:")) {
			Games.play(id.substring(5));
		} else if (id.equals("diary:here")) {
			Diary.here(mc, rec);
		} else if (id.equals("diary:character")) {
			Diary.character(mc);
		} else if (id.equals("diary:servers")) {
			Diary.servers(mc);
		} else if (id.startsWith("ord:")) {
			switch (id) {
				case "ord:call" -> s.companion().orderCall(mc);
				case "ord:stay" -> {
					s.companion().orderStay();
					p.sendMessage(Text.literal("[Боря] ждёт здесь"), true);
				}
				case "ord:follow" -> {
					s.companion().orderFollow();
					p.sendMessage(Text.literal("[Боря] идёт за тобой"), true);
				}
				case "ord:hide" -> {
					BoryaOnServers.hidden = !BoryaOnServers.hidden;
					p.sendMessage(Text.literal(BoryaOnServers.hidden ? "[Боря] спрятался" : "[Боря] вернулся"), true);
				}
				default -> {
				}
			}
		} else if (id.startsWith("cfg:")) {
			Config c = BoryaOnServers.config;
			switch (id.substring(4)) {
				case "lookAtPlayer" -> c.lookAtPlayer = !c.lookAtPlayer;
				case "inspectMobs" -> c.inspectMobs = !c.inspectMobs;
				case "rainShelter" -> c.rainShelter = !c.rainShelter;
				case "care" -> c.care = !c.care;
				case "biomeComments" -> c.biomeComments = !c.biomeComments;
				case "storyLines" -> c.storyLines = !c.storyLines;
				case "talk" -> c.talkativeness = (c.talkativeness + 1) % 3;
				case "dist" -> c.followScale = c.followScale < 0.9 ? 1.0 : c.followScale > 1.2 ? 0.7 : 1.5;
				case "tp" -> c.teleportFrom = c.teleportFrom <= 16 ? 26 : c.teleportFrom <= 26 ? 48 : 16;
				default -> {
				}
			}
			c.save();
			p.sendMessage(Text.literal("[Боря] настройка сохранена"), true);
		} else if (id.equals("diary:forget_server")) {
			rec.players.clear();
			rec.wps().clear();
			rec.visits = 1;
			rec.minutes = 0;
			rec.deaths = 0;
			s.saveSoon();
			p.sendMessage(Text.literal("Боря забыл всё про этот сервер"), false);
		} else if (id.equals("diary:forget_all")) {
			String curKey = null;
			for (Map.Entry<String, Memory.ServerRec> e : BoryaOnServers.memory.servers.entrySet()) {
				if (e.getValue() == rec) {
					curKey = e.getKey();
				}
			}
			BoryaOnServers.memory.servers.clear();
			rec.players.clear();
			rec.wps().clear();
			rec.visits = 1;
			rec.minutes = 0;
			rec.deaths = 0;
			if (curKey != null) {
				BoryaOnServers.memory.servers.put(curKey, rec);
			}
			BoryaOnServers.memory.biomeSet().clear();
			BoryaOnServers.memory.greetedMap().clear();
			s.saveSoon();
			p.sendMessage(Text.literal("Боря забыл вообще всё"), false);
		} else if (id.equals("diary:players")) {
			Diary.players(mc, rec);
		} else if (id.startsWith("rel:")) {
			String[] parts = id.split(":");
			if (parts.length == 3) {
				Memory.PlayerRec pr = rec.players.get(parts[1]);
				if (pr != null) {
					pr.rel = parts[2].equals("friend") ? 1 : parts[2].equals("foe") ? -1 : 0;
					s.saveSoon();
					say(pr.rel > 0 ? "rel_set_friend" : pr.rel < 0 ? "rel_set_foe" : "rel_set_none", 2, Map.of("player", parts[1], "meet", String.valueOf(pr.meetings)));
				}
			}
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
			rec.event("ты запоминал место «" + w.name + "»");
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
