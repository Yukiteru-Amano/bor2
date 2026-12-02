package ru.mcfriend.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Поздравления по настоящей дате. Готовые праздники плюс твои даты из файла config/mcfriend_client_dates.txt:
 * строка «ДД.ММ Название», например «15.03 Мой день рождения». Каждую дату в году Боря поздравляет один раз.
 */
public final class Holidays {
	private record Day(int d, int m, String key, String tag, String event) {
	}

	private static final List<Day> BUILTIN = List.of(
			new Day(31, 12, "ny_eve", "holiday_newyear", "Новый год"),
			new Day(1, 1, "ny_day", "holiday_newyear", "Новый год"),
			new Day(14, 2, "feb14", "holiday_feb14", "День всех влюблённых"),
			new Day(23, 2, "feb23", "holiday_feb23", "23 февраля"),
			new Day(8, 3, "mar8", "holiday_mar8", "8 марта"),
			new Day(1, 4, "apr1", "holiday_apr1", "1 апреля"),
			new Day(31, 10, "halloween", "holiday_halloween", "Хэллоуин"));

	private Holidays() {
	}

	private static Path file() {
		return FabricLoader.getInstance().getConfigDir().resolve("mcfriend_client_dates.txt");
	}

	/** Создаёт файл с подсказкой, если его ещё нет. */
	public static void ensureFile() {
		Path f = file();
		if (Files.exists(f)) {
			return;
		}
		try {
			Files.writeString(f, String.join("\n",
					"# Твои даты, которые Боря должен помнить и поздравлять.",
					"# Формат: ДД.ММ Название (одна дата на строку). Строки с # игнорируются.",
					"# Примеры (убери # чтобы включить):",
					"# 15.03 Мой день рождения",
					"# 09.05 День, когда мы начали играть на этом сервере",
					"# 20.07 День рождения друга",
					"") + "\n", StandardCharsets.UTF_8);
		} catch (IOException ignored) {
		}
	}

	private static List<Day> custom() {
		List<Day> out = new ArrayList<>();
		Path f = file();
		if (!Files.exists(f)) {
			return out;
		}
		try {
			for (String line : Files.readAllLines(f, StandardCharsets.UTF_8)) {
				String t = line.strip();
				if (t.isEmpty() || t.startsWith("#")) {
					continue;
				}
				String[] parts = t.split("\\s+", 2);
				String[] dm = parts[0].split("\\.");
				if (dm.length < 2 || parts.length < 2) {
					continue;
				}
				try {
					int d = Integer.parseInt(dm[0]);
					int m = Integer.parseInt(dm[1]);
					String name = parts[1].strip();
					boolean birthday = name.toLowerCase(Locale.ROOT).contains("рожд");
					out.add(new Day(d, m, "custom:" + t, birthday ? "holiday_birthday" : "holiday_custom", name));
				} catch (NumberFormatException ignored) {
				}
			}
		} catch (IOException ignored) {
		}
		return out;
	}

	/** Раз в несколько минут: не пора ли кого-то поздравить. Говорит максимум об одном событии за проверку. */
	public static void check(Session s) {
		LocalDate today = LocalDate.now();
		int year = today.getYear();
		Map<String, Integer> done = BoryaOnServers.memory.greetedMap();
		List<Day> all = new ArrayList<>(BUILTIN);
		all.addAll(custom());
		for (Day d : all) {
			if (d.d == today.getDayOfMonth() && d.m == today.getMonthValue() && done.getOrDefault(d.key, 0) != year) {
				done.put(d.key, year);
				s.saveSoon();
				s.speak(d.tag, 2, Map.of("event", d.event));
				return;
			}
		}
		// «скоро Новый год»: с 20 по 30 декабря, один раз за сезон
		if (today.getMonthValue() == 12 && today.getDayOfMonth() >= 20 && today.getDayOfMonth() < 31 && done.getOrDefault("ny_soon", 0) != year) {
			done.put("ny_soon", year);
			s.saveSoon();
			long left = ChronoUnit.DAYS.between(today, LocalDate.of(year, 12, 31)) + 1;
			s.speak("holiday_newyear_soon", 2, Map.of("days", String.valueOf(left)));
		}
	}
}
