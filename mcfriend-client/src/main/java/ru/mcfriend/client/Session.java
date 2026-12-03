package ru.mcfriend.client;

import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import net.donila.friend.entity.BoryaEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;

/** Одно подключение к серверу: тут живёт клиентский Боря, пока ты на этом сервере. */
public final class Session {
	private final String serverKey;
	private final String serverName;
	private final Memory.ServerRec rec;
	private final long previousVisits;
	private final long previousJoin;
	private final long previousLeave;
	private final Companion companion = new Companion();
	private final Voice voice = new Voice();
	private final Random random = new Random();
	private final long joinedMs = System.currentTimeMillis();

	private Watcher watcher;
	private long ticks;
	private int presentFor;
	private boolean greeted;
	private boolean realBoryaHere;
	private long saveAt = -1;
	private long pokeAllowedAt;

	public Session(String serverKey, String serverName) {
		this.serverKey = serverKey;
		this.serverName = serverName;
		this.rec = BoryaOnServers.memory.server(serverKey, serverName);
		this.previousVisits = rec.visits;
		this.previousJoin = rec.lastJoin;
		this.previousLeave = rec.lastLeave;
		rec.visits++;
		if (rec.firstJoin == 0) {
			rec.firstJoin = joinedMs;
		}
		rec.lastJoin = joinedMs;
		BoryaOnServers.memory.save();
	}

	public static Session forCurrent(MinecraftClient client) {
		if (client.isIntegratedServerRunning()) {
			return BoryaOnServers.config.inSingleplayer ? new Session("singleplayer", "этот мир") : null;
		}
		ServerInfo info = client.getCurrentServerEntry();
		if (info == null) {
			return new Session("lan", "эта сеть");
		}
		String key = info.address == null ? "?" : info.address.trim().toLowerCase();
		if (key.endsWith(":25565")) {
			key = key.substring(0, key.length() - 6);
		}
		String name = info.name == null || info.name.isBlank() || info.name.equals("Minecraft Server") ? key : info.name;
		return new Session(key, name);
	}

	public String serverKey() {
		return serverKey;
	}

	public Memory.ServerRec record() {
		return rec;
	}

	public LineBook lines() {
		return BoryaOnServers.lines;
	}

	/** Боря сейчас говорит или готовится говорить. */
	public boolean talking() {
		return voice.busy();
	}

	public Random random() {
		return random;
	}

	public Companion companion() {
		return companion;
	}

	public void saveSoon() {
		if (saveAt < 0) {
			saveAt = ticks + 20 * 15;
		}
	}

	/** Сказать реплику по тегу (если такого тега нет или Боря сейчас занят, ничего не будет). */
	public boolean speak(String tag, int priority, Map<String, String> extra) {
		LineBook book = BoryaOnServers.lines;
		if (!companion.present() || !book.has(tag)) {
			return false;
		}
		Map<String, String> vars = new HashMap<>(extra);
		vars.putIfAbsent("server", serverName);
		vars.putIfAbsent("n", String.valueOf(rec.visits));
		String text = book.pick(tag, vars);
		return voice.say(text, LineBook.moodFor(tag), LineBook.faceFor(tag), priority, ticks, BoryaOnServers.config.minSecondsBetweenLines * 20);
	}

	/** Строка чата или системного сообщения (только прочитать, на сервер ничего не уходит). */
	public void chatSeen(String text) {
		if (watcher != null && ticks > 100) {
			watcher.events().onChat(text, ticks);
		}
	}

	public void tick(MinecraftClient mc) {
		ClientWorld world = mc.world;
		if (world == null || mc.player == null) {
			return;
		}
		ticks++;

		if (!BoryaOnServers.config.enabled || BoryaOnServers.hidden) {
			if (companion.present()) {
				voice.clear(companion.entity());
				companion.despawn();
			}
			return;
		}

		// на сервере с настоящим модом Борей и так есть: не плодим двойников
		if (ticks % 20 == 0) {
			realBoryaHere = false;
			for (Entity e : world.getEntities()) {
				if (e instanceof BoryaEntity && !Companion.isOurs(e)) {
					realBoryaHere = true;
					break;
				}
			}
		}
		if (realBoryaHere) {
			companion.despawn();
			return;
		}

		// сменился мир (другое измерение): появляемся заново
		if (companion.entity() != null && !companion.present()) {
			companion.despawn();
			presentFor = 0;
		}
		if (!companion.present()) {
			if (ticks > 80) {
				companion.spawn(mc);
			}
			return;
		}

		presentFor++;
		companion.tick(mc);
		voice.tick(companion.entity(), ticks, BoryaOnServers.config.minSecondsBetweenLines * 20);

		if (watcher == null) {
			watcher = new Watcher(this, ticks);
		}
		if (!greeted && presentFor > 60) {
			greeted = true;
			greet();
		}
		if (greeted) {
			watcher.tick(mc, ticks);
		}
		if (saveAt >= 0 && ticks >= saveAt) {
			saveAt = -1;
			BoryaOnServers.memory.save();
		}
	}

	private void greet() {
		long nowMs = System.currentTimeMillis();
		long daysAway = previousLeave > 0 ? (nowMs - previousLeave) / 86_400_000L : 0;
		long minutesAway = previousLeave > 0 ? (nowMs - previousLeave) / 60_000L : 0;
		String tag;
		if (previousVisits == 0) {
			tag = "join_first";
		} else if (previousLeave > 0 && minutesAway < 10) {
			tag = "join_quick";
		} else if (daysAway >= 14) {
			tag = "join_longtime";
		} else if (previousVisits >= 10) {
			tag = "join_often";
		} else {
			tag = "join_again";
		}
		// у особых серверов (aternos, бесплатные хосты, голый IP, большие проекты) свои реплики; иногда всё же обычное приветствие
		String kind = hostKind(serverKey);
		if (kind != null && random.nextInt(10) < 7) {
			String hostTag = "host_" + kind + (previousVisits > 0 && BoryaOnServers.lines.has("host_" + kind + "_again") ? "_again" : "");
			if (BoryaOnServers.lines.has(hostTag)) {
				tag = hostTag;
			}
		}
		Memory.ServerRec rec = record();
		Map<String, String> vars = new java.util.HashMap<>();
		vars.put("days", String.valueOf(daysAway));
		vars.put("hours", String.valueOf(rec.minutes / 60));
		// «а помнишь…»: только про реально сохранённое событие и не старше месяца
		if (previousVisits > 0 && rec.lastEvent != null && nowMs - rec.lastEventAt < 30L * 86_400_000L
				&& tag.startsWith("join_") && !tag.equals("join_quick") && random.nextInt(10) < 4) {
			vars.put("last_event", rec.lastEvent);
			tag = "join_recall";
		}
		speak(tag, 2, vars);
	}

	/** Что за сервер по адресу: aternos / free / ip / local / big / null (обычный). */
	static String hostKind(String key) {
		String k = key == null ? "" : key.toLowerCase();
		if (k.equals("lan") || k.equals("singleplayer")) {
			return null;
		}
		if (k.contains("aternos")) {
			return "aternos";
		}
		for (String f : new String[]{"minehut", "falixsrv", "joinmc.link", "playit.gg", "ploudos", "freemcserver", "server.pro", "serv.gs",
				"meinserver.host", "mc-host24", "magmanode", "shockbyte.net", "bedrockhost", "exaroton", "sparkedhost", "ngrok", "radmin", "hamachi"}) {
			if (k.contains(f)) {
				return "free";
			}
		}
		if (k.equals("localhost") || k.startsWith("127.") || k.startsWith("192.168.") || k.startsWith("10.") || k.startsWith("172.16.")) {
			return "local";
		}
		if (k.matches("^\\d{1,3}(\\.\\d{1,3}){3}(:\\d+)?$")) {
			return "ip";
		}
		for (String f : new String[]{"hypixel", "cubecraft", "mineplex", "funtime", "spookytime", "holyworld", "reallyworld", "mineland",
				"vimeworld", "cristalix", "sunrise", "mc.hypixel", "2b2t", "minecraft.menu", "dexland", "jartex", "pvp.land", "lifeboat"}) {
			if (k.contains(f)) {
				return "big";
			}
		}
		return null;
	}

	public void poke(boolean hit) {
		if (!companion.present() || ticks < pokeAllowedAt || voice.busy()) {
			return; // зажатая кнопка мыши шлёт удары каждые несколько тиков: отвечаем не чаще раза в 3 секунды
		}
		pokeAllowedAt = ticks + 60;
		speak(hit ? "poke_hit" : "poke", 2, Map.of());
	}

	public void end() {
		long now = System.currentTimeMillis();
		rec.lastLeave = now;
		rec.minutes += Math.max(0, (now - joinedMs) / 60_000L);
		BoryaOnServers.memory.save();
		if (companion.present()) {
			voice.clear(companion.entity());
		}
		companion.despawn();
	}
}
