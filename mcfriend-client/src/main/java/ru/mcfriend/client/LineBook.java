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
		String text = null;
		int index = 0;
		// не повторяем недавнее и не говорим строку, в которой остались неподставленные {переменные}
		for (int tries = 0; tries < 12; tries++) {
			index = random.nextInt(list.size());
			if (last.contains(index) && tries < 8) {
				continue;
			}
			String t = list.get(index);
			for (Map.Entry<String, String> e : vars.entrySet()) {
				t = t.replace("{" + e.getKey() + "}", e.getValue());
			}
			text = t;
			if (!t.matches("(?s).*\\{[a-z_]+\\}.*")) {
				break;
			}
		}
		last.add(index);
		while (last.size() > keep) {
			last.remove(0);
		}
		if (text != null) {
			text = text.replaceAll("\\s*\\{[a-z_]+\\}", "");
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
		emo("inspect_cat, inspect_dog", 1, 9);
		emo("inspect_animal, inspect_villager, inspect_other", 3, 8);
		emo("inspect_golem", 2, 6);
		emo("rain_shelter, rain_shelter_in, swim_in", 4, 14);
		emo("swim_out", 4, 13);
		emo("rain_over", 1, 10);
		emo("stared", 4, 3);
		emo("friend_seen, rel_set_friend, holiday_newyear, holiday_newyear_soon, holiday_feb14, holiday_feb23, holiday_mar8, holiday_custom, holiday_birthday, biome_jungle, biome_forest, biome_cherry, biome_plains, biome_meadow, biome_beach, rps_win, guess_lose, coin_win, yesno_yes", 1, 9);
		emo("foe_seen, biome_deep_dark, biome_nether_biome", 2, 15);
		emo("rel_set_foe, biome_desert, biome_snow, biome_swamp, care_late, yesno_no", 4, 14);
		emo("rel_set_none, care_break, care_long, biome_ocean, biome_badlands, biome_savanna, biome_river, biome_new, rps_draw, coin_heads, coin_tails", 3, 8);
		emo("biome_taiga", 0, 8);
		emo("biome_mountain, biome_mushroom", 1, 6);
		emo("biome_caves", 3, 6);
		emo("biome_end_biome", 2, 6);
		emo("story", 0, 9);
		emo("story_recap, join_summary", 1, 9);
		emo("mode_unknown", 3, 8);
		emo("join_recall", 3, 8);
		emo("player_back", 1, 9);
		emo("holiday_apr1", 1, 4);
		emo("holiday_halloween", 1, 3);
		emo("rps_lose, guess_win, coin_lose", 4, 13);
		emo("look_sun", 1, 9);
		emo("look_moon", 0, 6);
		emo("dawn, xp_level, ride_horse", 1, 9);
		emo("dusk", 0, 6);
		emo("cold, hot, ride_boat", 4, 14);
		emo("fish_hold", 1, 4);
		emo("fly_elytra", 2, 16);
		emo("called", 3, 8);
		emo("chat_server, chat_time, chat_players, chat_deaths", 1, 9);
		emo("chat_players_none, chat_deaths_none", 3, 8);
		emo("guide_start, guide_arrive, guide_found, guide_resume, guide_saved", 1, 9);
		emo("guide_wait", 3, 8);
		emo("guide_lost, guide_stuck", 4, 13);
		emo("guide_stop, guide_deleted, guide_other_dim", 0, 2);
		emo("lightning, creeper_fuse", 2, 16);
		emo("sleep_start", 0, 2);
		emo("sleep_wake, flower_hold", 1, 9);
		emo("left_behind", 4, 13);
		emo("item_diamond, item_emerald, item_golden_apple, item_ender_pearl, item_amethyst_shard, item_wind_charge", 1, 9);
		emo("item_ancient_debris, item_netherite_scrap, item_netherite_ingot, item_elytra, item_nether_star, item_dragon_egg, item_trident, item_heart_of_the_sea, item_beacon, item_enchanted_golden_apple, item_totem_of_undying, item_echo_shard, item_disc_fragment_5, item_music_disc_pigstep, item_sniffer_egg, item_shulker_box", 1, 6);
		emo("flower_hold_wither", 2, 15);
		emo("shy_new", 2, 15);
		emo("shy_done", 1, 10);
		emo("host_aternos, host_aternos_again, host_free, host_free_again, host_ip, host_local, host_big, host_big_again", 3, 8);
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

	private static final Map<String, Integer> FACE_NAMES = Map.ofEntries(
			Map.entry("радость", 9), Map.entry("грусть", 12), Map.entry("удивление", 6), Map.entry("вопрос", 8),
			Map.entry("страх", 16), Map.entry("злость", 11), Map.entry("обида", 13), Map.entry("недовольно", 14),
			Map.entry("настороженно", 15), Map.entry("прищур", 3), Map.entry("кот", 4), Map.entry("спокойно", 0),
			Map.entry("смелый", 10), Map.entry("вниз", 2));

	private static final java.util.regex.Pattern MARK = java.util.regex.Pattern.compile("~([а-яё]+)~");

	/** Метки лица в тексте реплики: «Что за дешёвый сервер? ~радость~ Ладно, играем!». Превращаем в служебные символы для Voice. */
	public static String encodeMarks(String text) {
		java.util.regex.Matcher m = MARK.matcher(text);
		StringBuilder sb = new StringBuilder();
		while (m.find()) {
			Integer id = FACE_NAMES.get(m.group(1));
			m.appendReplacement(sb, id == null ? "" : ("\uE000" + (char) ('\uE100' + id)));
		}
		m.appendTail(sb);
		return sb.toString();
	}

	/** Какой голос подходит к выражению лица. */
	public static String voiceForFace(int face) {
		return switch (face) {
			case 9, 4 -> "радость";
			case 16, 15, 6 -> "испуг";
			case 8 -> "вопрос";
			case 14, 13, 12 -> "ворчит";
			case 11 -> "злой";
			default -> "спокойно";
		};
	}
}
