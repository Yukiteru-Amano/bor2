package ru.mcfriend.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Память Бори: просто счётчики и даты в config/mcfriend_client_memory.json.
 * Никакого ИИ: реплики потом выбираются из заготовленных строк по этим числам.
 */
public final class Memory {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final int MAX_PLAYERS_PER_SERVER = 400;
	private static final int MAX_SERVERS = 200;

	public static final class PlayerRec {
		public int meetings;
		public long firstSeen;
		public long lastSeen;
		public long nearSeconds;
	}

	/** Метка места: Боря запоминает координаты, ты выбираешь в колесе, он ведёт. */
	public static final class Waypoint {
		public int id;
		public String name = "";
		public String dim = "";
		public int x;
		public int y;
		public int z;
		public long created;
	}

	public static final class ServerRec {
		public String name = "";
		public int visits;
		public long firstJoin;
		public long lastJoin;
		public long lastLeave;
		public long minutes;
		public int deaths;
		public Map<String, Integer> modes = new HashMap<>();
		public Map<String, PlayerRec> players = new LinkedHashMap<>();
		public List<Waypoint> waypoints = new ArrayList<>();
		public int nextWp = 1;

		public List<Waypoint> wps() {
			if (waypoints == null) {
				waypoints = new ArrayList<>();
			}
			return waypoints;
		}

		/** Добавить метку (одноимённые нумеруются; replace: заменить старую с тем же именем). */
		public Waypoint addWp(String name, String dim, int x, int y, int z, boolean replace) {
			if (replace) {
				wps().removeIf(w -> w.name.equals(name));
			}
			String unique = name;
			int n = 2;
			boolean clash = true;
			while (clash) {
				clash = false;
				for (Waypoint w : wps()) {
					if (w.name.equals(unique)) {
						unique = name + " " + n++;
						clash = true;
						break;
					}
				}
			}
			Waypoint w = new Waypoint();
			w.id = nextWp++;
			w.name = unique;
			w.dim = dim;
			w.x = x;
			w.y = y;
			w.z = z;
			w.created = System.currentTimeMillis();
			wps().add(w);
			while (wps().size() > 60) {
				wps().remove(0);
			}
			return w;
		}
	}

	public Map<String, ServerRec> servers = new LinkedHashMap<>();

	private transient Path file;

	public static Memory load() {
		Path file = FabricLoader.getInstance().getConfigDir().resolve("mcfriend_client_memory.json");
		Memory memory = new Memory();
		try {
			if (Files.exists(file)) {
				Memory read = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), Memory.class);
				if (read != null && read.servers != null) {
					memory = read;
				}
			}
		} catch (IOException | RuntimeException e) {
			// битый файл не должен ломать игру: сохраним его рядом и начнём с чистого
			BoryaOnServers.LOG.warn("Память Бори не прочиталась ({}), начинаю заново", e.toString());
			try {
				Files.move(file, file.resolveSibling("mcfriend_client_memory.broken.json"), StandardCopyOption.REPLACE_EXISTING);
			} catch (IOException ignored) {
			}
		}
		memory.file = file;
		return memory;
	}

	public ServerRec server(String key, String name) {
		ServerRec rec = servers.computeIfAbsent(key, k -> new ServerRec());
		if (name != null && !name.isBlank()) {
			rec.name = name;
		}
		return rec;
	}

	public PlayerRec player(ServerRec server, String nick) {
		PlayerRec rec = server.players.get(nick);
		if (rec == null) {
			if (server.players.size() >= MAX_PLAYERS_PER_SERVER) {
				List<Map.Entry<String, PlayerRec>> all = new ArrayList<>(server.players.entrySet());
				all.sort(Comparator.comparingLong(e -> e.getValue().lastSeen));
				for (int i = 0; i < 50 && i < all.size(); i++) {
					server.players.remove(all.get(i).getKey());
				}
			}
			rec = new PlayerRec();
			server.players.put(nick, rec);
		}
		return rec;
	}

	public void save() {
		if (file == null) {
			return;
		}
		try {
			if (servers.size() > MAX_SERVERS) {
				List<Map.Entry<String, ServerRec>> all = new ArrayList<>(servers.entrySet());
				all.sort(Comparator.comparingLong(e -> e.getValue().lastJoin));
				for (int i = 0; i < all.size() - MAX_SERVERS; i++) {
					servers.remove(all.get(i).getKey());
				}
			}
			Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
			Files.writeString(tmp, GSON.toJson(this), StandardCharsets.UTF_8);
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			BoryaOnServers.LOG.warn("Память Бори не сохранилась: {}", e.toString());
		}
	}
}
