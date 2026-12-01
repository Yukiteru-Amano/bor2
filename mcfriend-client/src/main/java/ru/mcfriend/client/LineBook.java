package ru.mcfriend.client;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Реплики. Формат файла lines.txt:
 *   [тег]            начало группы
 *   текст реплики    одна реплика на строку; можно {server} {n} {days} {player} {meet} {mode}
 *   # комментарий
 * Свои реплики можно положить в config/mcfriend_client_lines.txt: они ДОБАВЯТСЯ к встроенным.
 */
public final class LineBook {
	private final Map<String, List<String>> byTag = new HashMap<>();
	private final Map<String, List<Integer>> recent = new HashMap<>();
	private final Random random = new Random();

	public static LineBook load() {
		LineBook book = new LineBook();
		try (InputStream in = LineBook.class.getResourceAsStream("/assets/mcfriend_client/lines.txt")) {
			if (in != null) {
				book.read(new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)));
			}
		} catch (IOException e) {
			BoryaOnServers.LOG.warn("Встроенные реплики не прочитались: {}", e.toString());
		}
		Path extra = FabricLoader.getInstance().getConfigDir().resolve("mcfriend_client_lines.txt");
		if (Files.exists(extra)) {
			try (BufferedReader r = Files.newBufferedReader(extra, StandardCharsets.UTF_8)) {
				book.read(r);
			} catch (IOException e) {
				BoryaOnServers.LOG.warn("Твои реплики не прочитались: {}", e.toString());
			}
		}
		return book;
	}

	private void read(BufferedReader reader) throws IOException {
		String tag = null;
		String line;
		while ((line = reader.readLine()) != null) {
			line = line.strip();
			if (line.isEmpty() || line.startsWith("#")) {
				continue;
			}
			if (line.startsWith("[") && line.endsWith("]")) {
				tag = line.substring(1, line.length() - 1).strip().toLowerCase();
				continue;
			}
			if (tag != null) {
				byTag.computeIfAbsent(tag, t -> new ArrayList<>()).add(line);
			}
		}
	}

	public boolean has(String tag) {
		List<String> list = byTag.get(tag);
		return list != null && !list.isEmpty();
	}

	/** Выбрать реплику по тегу, не повторяя последние несколько. null, если тега нет. */
	public String pick(String tag, Map<String, String> vars) {
		List<String> list = byTag.get(tag);
		if (list == null || list.isEmpty()) {
			return null;
		}
		List<Integer> last = recent.computeIfAbsent(tag, t -> new ArrayList<>());
		int keep = Math.min(list.size() - 1, 4);
		int index = random.nextInt(list.size());
		for (int tries = 0; tries < 8 && last.contains(index); tries++) {
			index = random.nextInt(list.size());
		}
		last.add(index);
		while (last.size() > keep) {
			last.remove(0);
		}
		String text = list.get(index);
		for (Map.Entry<String, String> e : vars.entrySet()) {
			text = text.replace("{" + e.getKey() + "}", e.getValue());
		}
		return text;
	}

	/**
	 * Эмоции по тегу реплики: {голос из SAYS, выражение лица}. Голоса (как в оригинале): спокойно, радость, испуг, вопрос, ворчит, злой.
	 * Выражения лица (номера из Trick оригинала): 2 опустить взгляд, 3 прищур, 4 кошачий, 6 удивление, 8 вопрос, 9 радость,
	 * 10 не испугался, 11 злость, 12 грусть, 13 обида, 14 недовольный, 15 настороженный, 16 страх, 0 без выражения.
	 */
	private static final Map<String, int[]> FACES = new java.util.HashMap<>();
	private static final String[] VOICES = {"спокойно", "радость", "испуг", "вопрос", "ворчит", "злой"};

	private static void emo(String tags, int voice, int face) {
		for (String t : tags.split(",")) {
			FACES.put(t.trim(), new int[]{voice, face});
		}
	}

	static {
		// 0 спокойно, 1 радость, 2 испуг, 3 вопрос, 4 ворчит, 5 злой
		emo("join_first, join_again, join_longtime, player_long_near, mode_bedwars, mode_bedwars_again, mode_skywars, mode_duels, mode_buildbattle, dim_overworld", 1, 9);
		emo("join_often, player_often", 1, 4);
		emo("join_quick, afk, watch_build, player_second", 3, 8);
		emo("player_new, deep, mode_murder, mode_anarchy, dim_nether", 2, 15);
		emo("player_again", 0, 9);
		emo("player_always, rain, prison, mode_prison, mode_hungergames", 4, 14);
		emo("player_crowd, poke, mode_skyblock, dim_end", 0, 6);
		emo("night", 0, 3);
		emo("thunder, low_hp, mob_seen", 2, 16);
		emo("high", 2, 6);
		emo("hungry", 4, 12);
		emo("death", 0, 12);
		emo("death_often, poke_hit", 4, 13);
		emo("mob_gone", 1, 10);
	}

	public static String moodFor(String tag) {
		int[] e = FACES.get(tag);
		return e == null ? "спокойно" : VOICES[e[0]];
	}

	/** Выражение лица для тега (0 — без выражения). */
	public static int faceFor(String tag) {
		int[] e = FACES.get(tag);
		return e == null ? 0 : e[1];
	}
}
