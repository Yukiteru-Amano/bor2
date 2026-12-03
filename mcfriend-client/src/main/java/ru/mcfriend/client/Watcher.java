package ru.mcfriend.client;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.DeathScreen;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.scoreboard.ScoreboardDisplaySlot;
import net.minecraft.scoreboard.ScoreboardObjective;

/**
 * Наблюдает за игрой и решает, когда Боре что-то сказать: режим сервера (бедварс и т. п.),
 * знакомые игроки, время суток, погода, здоровье, смерть, скука.
 * Всё считается по обычным данным клиента, на сервер ничего не отправляется.
 */
public final class Watcher {
	private final Session session;

	// режим сервера
	private String mode = "";
	private String candidate = "";
	private int candidateCount;
	private String unknownSaid = "";
	private long modeSince;
	private final Map<String, Long> modeSpokeAt = new HashMap<>();

	// игроки
	private final Map<String, Integer> nearSecs = new HashMap<>();
	private final Map<String, Long> lastNearTick = new HashMap<>();
	private final Set<String> nearNow = new HashSet<>();
	private final Set<String> longNearSaid = new HashSet<>();
	private long crowdAt = -100000;

	// ты
	private boolean wasDead;
	private boolean deadHandled = true;
	private long respawnAt = -1;
	private double lastX, lastY, lastZ;
	private int stillTicks;
	private long afkAt = -100000;
	private long lowHpAt = -100000;
	private long hungerAt = -100000;
	private long nightDay = -1;
	private long rainAt = -100000;
	private long thunderAt = -100000;
	private long deepAt = -100000;
	private long highAt = -100000;
	private String lastDimension = "";
	private long idleAt;
	private final Events events;

	public Watcher(Session session, long now) {
		this.session = session;
		this.events = new Events(session);
		this.idleAt = now + 20L * 60;
	}

	public Events events() {
		return events;
	}

	public void tick(MinecraftClient mc, long now) {
		ClientPlayerEntity me = mc.player;
		ClientWorld world = mc.world;
		if (me == null || world == null) {
			return;
		}
		Config cfg = BoryaOnServers.config;

		if (now % 40 == 0) {
			detectMode(world, now);
		}
		if (now % 20 == 0) {
			scanPlayers(world, me, now, cfg);
			scanSelf(world, me, now);
		}
		deathWatch(mc, me, now);
		events.tick(mc, now);

		if (now >= idleAt) {
			double talk = cfg.talkativeness <= 0 ? 2.5 : cfg.talkativeness >= 2 ? 0.5 : 1.0;
			idleAt = now + (long) (20L * talk * (cfg.idleMinSeconds + session.random().nextInt(Math.max(1, cfg.idleMaxSeconds - cfg.idleMinSeconds))));
			session.speak("idle", 0, Map.of());
		}
	}

	// ---------- режим сервера ----------

	private void detectMode(ClientWorld world, long now) {
		String title = "";
		try {
			ScoreboardObjective side = world.getScoreboard().getObjectiveForSlot(ScoreboardDisplaySlot.SIDEBAR);
			if (side != null) {
				title = side.getDisplayName().getString();
			}
		} catch (RuntimeException ignored) {
		}
		String lowTitle = title.toLowerCase(Locale.ROOT);
		String address = session.serverKey();
		String found = "";
		for (String[] row : MODES) {
			for (int i = 1; i < row.length; i++) {
				String kw = row[i];
				// короткие слова («hub», «хаб») ищем только в заголовке таблицы, длинные ещё и в адресе сервера
				if (lowTitle.contains(kw) || (kw.length() >= 6 && address.contains(kw))) {
					found = row[0];
					break;
				}
			}
			if (!found.isEmpty()) {
				break;
			}
		}
		// режим подтверждается только после ~6 секунд подряд (дальше не мигаем лобби/игра на каждом экране загрузки)
		if (!found.equals(candidate)) {
			candidate = found;
			candidateCount = 1;
			return;
		}
		if (candidateCount < 3) {
			candidateCount++;
			return;
		}
		if (found.isEmpty() && !title.isBlank() && !title.equals(unknownSaid) && now - modeSince > 20L * 30 && mode.isEmpty()) {
			// режим не узнал: честно говорим один раз за заголовок и сохраняем название, чтобы потом научить
			unknownSaid = title;
			Memory.ServerRec urec = session.record();
			if (urec.unknownModes == null) {
				urec.unknownModes = new java.util.ArrayList<>();
			}
			if (!urec.unknownModes.contains(title.strip()) && urec.unknownModes.size() < 20) {
				urec.unknownModes.add(title.strip());
				session.saveSoon();
			}
			session.speak("mode_unknown", 0, Map.of("mode", title.strip()));
		}
		if (found.equals(mode)) {
			return;
		}
		String previous = mode;
		mode = found;
		modeSince = now;
		if (found.isEmpty()) {
			return;
		}
		if (!previous.isEmpty()) {
			Memory.ServerRec trail = session.record();
			if (trail.modeTrail == null) {
				trail.modeTrail = new java.util.ArrayList<>();
			}
			trail.modeTrail.add(previous + " → " + found);
			while (trail.modeTrail.size() > 10) {
				trail.modeTrail.remove(0);
			}
		}
		Long last = modeSpokeAt.get(found);
		if (last != null && now - last < 20L * 60 * 3) {
			return;
		}
		modeSpokeAt.put(found, now);
		Memory.ServerRec rec = session.record();
		int seen = rec.modes.merge(found, 1, Integer::sum);
		session.modesNow.add(found);
		String tag = "mode_" + found;
		if (seen > 1 && session.lines().has(tag + "_again")) {
			tag = tag + "_again";
		}
		if (!session.lines().has(tag)) {
			tag = "mode_other";
		}
		session.speak(tag, 1, Map.of("mode", title.isBlank() ? found : title.strip(), "n", String.valueOf(seen), "last_mode", previous.isEmpty() ? "лобби" : previous));
		session.saveSoon();
	}

	/** {тег, ключевые слова...}: ищем в заголовке таблицы справа и в адресе сервера. */
	private static final String[][] MODES = {
			{"bedwars", "bed wars", "bedwars", "бедварс", "бед варс", "bed-wars"},
			{"skywars", "sky wars", "skywars", "скайварс", "скай варс"},
			{"duels", "duels", "дуэли"},
			{"murder", "murder mystery", "мардер", "мирдер"},
			{"hungergames", "survival games", "hunger games", "голодные игры"},
			{"buildbattle", "build battle", "битва строителей"},
			{"skyblock", "skyblock", "скайблок", "sky block"},
			{"prison", "prison", "тюрьма"},
			{"anarchy", "anarchy", "анархия", "анархи"},
			{"lobby", "lobby", "лобби", "hub", "хаб"},
			{"survival", "survival", "выживание"},
	};

	// ---------- игроки ----------

	private void scanPlayers(ClientWorld world, ClientPlayerEntity me, long now, Config cfg) {
		if (!cfg.rememberPlayers) {
			return;
		}
		Memory.ServerRec rec = session.record();
		double r2 = (double) cfg.seeRadius * cfg.seeRadius;
		nearNow.clear();
		for (AbstractClientPlayerEntity other : world.getPlayers()) {
			if (other == me) {
				continue;
			}
			UUID id = other.getUuid();
			// у настоящих игроков UUID версии 4; у NPC, голограмм и ботов лобби обычно другой
			if (id.version() != 4) {
				continue;
			}
			if (other.squaredDistanceTo(me) > r2 || other.isInvisible()) {
				continue;
			}
			String nick = other.getGameProfile().getName();
			if (nick == null || nick.isBlank()) {
				continue;
			}
			nearNow.add(nick);
			Long lastTick = lastNearTick.get(nick);
			lastNearTick.put(nick, now);
			boolean fresh = lastTick == null || now - lastTick > 20L * 120;
			Memory.PlayerRec pr = BoryaOnServers.memory.player(rec, nick, other.getUuid());
			long wall = System.currentTimeMillis();
			if (pr.firstSeen == 0) {
				pr.firstSeen = wall;
			}
			long prevSeen = pr.lastSeen;
			pr.lastSeen = wall;
			pr.nearSeconds++;
			int secs = nearSecs.merge(nick, 1, Integer::sum);
			if (fresh) {
				nearSecs.put(nick, 1);
				longNearSaid.remove(nick);
				pr.meetings++;
				if (pr.meetings == 1) {
					session.newPlayers++;
				}
				if (pr.meetings == 1 || pr.rel < 0) {
					Reflexes.shyOf(other, nearNow.size());
				}
				reactToMeeting(nick, pr, prevSeen);
				session.saveSoon();
			} else if (secs >= 200 && longNearSaid.add(nick)) {
				session.speak("player_long_near", 0, playerVars(nick, pr));
			}
		}
		if (nearNow.size() >= 6 && now - crowdAt > 20L * 240) {
			crowdAt = now;
			session.speak("player_crowd", 0, Map.of("count", String.valueOf(nearNow.size())));
		}
	}

	private void reactToMeeting(String nick, Memory.PlayerRec pr, long prevSeen) {
		long away = prevSeen == 0 ? 0 : (System.currentTimeMillis() - prevSeen) / 86400000L;
		if (away >= 3 && pr.meetings >= 2 && session.random().nextInt(2) == 0) {
			Map<String, String> v = new java.util.HashMap<>(playerVars(nick, pr));
			v.put("time_since_seen", away + " дн.");
			session.speak("player_back", 0, v);
			return;
		}
		if (pr.rel != 0 && session.random().nextInt(2) == 0) {
			session.speak(pr.rel > 0 ? "friend_seen" : "foe_seen", 0, playerVars(nick, pr));
			return;
		}
		String tag;
		if (pr.meetings >= 25) {
			tag = "player_always";
		} else if (pr.meetings >= 8) {
			tag = "player_often";
		} else if (pr.meetings >= 3) {
			tag = "player_again";
		} else if (pr.meetings == 2) {
			tag = "player_second";
		} else {
			tag = "player_new";
		}
		// про «нового» говорим не каждому: в лобби их десятки
		if (tag.equals("player_new") && session.random().nextInt(3) != 0) {
			return;
		}
		session.speak(tag, 0, playerVars(nick, pr));
	}

	private static Map<String, String> playerVars(String nick, Memory.PlayerRec pr) {
		return Map.of("player", nick, "meet", String.valueOf(pr.meetings));
	}

	// ---------- ты и мир ----------

	private void scanSelf(ClientWorld world, ClientPlayerEntity me, long now) {
		long time = world.getTimeOfDay();
		long day = time / 24000L;
		long tod = time % 24000L;
		if (tod >= 13000 && tod <= 22000 && nightDay != day && !isNetherOrEnd(world)) {
			nightDay = day;
			session.speak("night", 0, Map.of());
		}
		if (world.isThundering()) {
			if (now - thunderAt > 20L * 300) {
				thunderAt = now;
				session.speak("thunder", 1, Map.of());
			}
		} else if (world.isRaining() && now - rainAt > 20L * 360) {
			rainAt = now;
			session.speak("rain", 0, Map.of());
		}
		float hp = me.getHealth();
		if (hp > 0 && hp <= 6.0f && now - lowHpAt > 20L * 90) {
			lowHpAt = now;
			session.speak("low_hp", 1, Map.of());
		}
		if (me.getHungerManager().getFoodLevel() <= 6 && now - hungerAt > 20L * 240) {
			hungerAt = now;
			session.speak("hungry", 0, Map.of());
		}
		double y = me.getY();
		if (!isNetherOrEnd(world) && y < 20 && now - deepAt > 20L * 420) {
			deepAt = now;
			session.speak("deep", 0, Map.of());
		}
		if (y > 180 && now - highAt > 20L * 420) {
			highAt = now;
			session.speak("high", 0, Map.of());
		}
		String dim = world.getRegistryKey().getValue().toString();
		if (!dim.equals(lastDimension)) {
			boolean first = lastDimension.isEmpty();
			lastDimension = dim;
			if (!first) {
				if (dim.endsWith("the_nether")) {
					session.speak("dim_nether", 1, Map.of());
				} else if (dim.endsWith("the_end")) {
					session.speak("dim_end", 1, Map.of());
				} else if (dim.endsWith("overworld")) {
					session.speak("dim_overworld", 1, Map.of());
				}
			}
		}
		// стоишь без движения
		if (Math.abs(me.getX() - lastX) + Math.abs(me.getY() - lastY) + Math.abs(me.getZ() - lastZ) < 0.05) {
			stillTicks += 20;
		} else {
			stillTicks = 0;
		}
		lastX = me.getX();
		lastY = me.getY();
		lastZ = me.getZ();
		if (stillTicks >= 20 * 150 && now - afkAt > 20L * 400) {
			afkAt = now;
			session.speak("afk", 0, Map.of());
		}
	}

	private static boolean isNetherOrEnd(ClientWorld world) {
		String dim = world.getRegistryKey().getValue().toString();
		return dim.endsWith("the_nether") || dim.endsWith("the_end");
	}

	private void deathWatch(MinecraftClient mc, ClientPlayerEntity me, long now) {
		boolean dead = me.isDead() || me.getHealth() <= 0 || mc.currentScreen instanceof DeathScreen;
		if (dead && !wasDead) {
			deadHandled = false;
			Memory.ServerRec rec = session.record();
			rec.deaths++;
			rec.event("ты тут погибал");
			session.deathsNow++;
			BoryaOnServers.memory.bump("caution", 0.03);
			try {
				net.minecraft.util.math.BlockPos dp = me.getBlockPos();
				rec.addWp("Смерть", mc.world.getRegistryKey().getValue().toString(), dp.getX(), dp.getY(), dp.getZ(), true);
			} catch (RuntimeException ignored) {
			}
			session.saveSoon();
		}
		if (!dead && wasDead) {
			respawnAt = now + 50;
		}
		wasDead = dead;
		if (!dead && !deadHandled && respawnAt > 0 && now >= respawnAt) {
			deadHandled = true;
			respawnAt = -1;
			int deaths = session.record().deaths;
			String tag = deaths >= 5 && session.random().nextBoolean() ? "death_often" : "death";
			session.speak(tag, 2, Map.of("deaths", String.valueOf(deaths)));
		}
	}
}
