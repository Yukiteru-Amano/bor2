package ru.mcfriend.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

/** Настройки: config/mcfriend_client.json. Правятся руками, перезапуск игры нужен. */
public final class Config {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

	/** Выключатель всего аддона. */
	public boolean enabled = true;
	/** Показывать клиентского Борю и в одиночной игре (там и так живёт настоящий, по умолчанию нет). */
	public boolean inSingleplayer = false;
	/** Запоминать игроков, которых видишь (только ники и счётчики встреч, в файле у тебя на компьютере). */
	public boolean rememberPlayers = true;
	/** Не говорить чаще, чем раз в столько секунд (кроме важного). */
	public int minSecondsBetweenLines = 10;
	/** Случайные реплики «от нечего делать»: не реже и не чаще, чем раз в столько секунд. */
	public int idleMinSeconds = 100;
	public int idleMaxSeconds = 260;
	/** Мимика Бори (моргание, взгляд, выражения) считается на твоём компьютере. Если он «трясётся», поставь false и перезапусти игру. */
	public boolean localFace = true;
	/** Боря смотрит на тебя и иногда отводит взгляд. Поставь false, если подозреваешь, что он от этого дёргается. */
	public boolean lookAtPlayer = true;
	/** Боря подходит осмотреть животных и жителей и присаживается рядом. */
	public boolean inspectMobs = true;
	/** Боря прячется от дождя под крышу, если ты стоишь на месте. */
	public boolean rainShelter = true;
	/** Болтливость: 0 тихо, 1 обычно, 2 много (меняет, как часто он говорит от нечего делать). */
	public int talkativeness = 1;
	/** Напоминания про перерыв и сон. */
	public boolean care = true;
	/** Комментарии про новые биомы. */
	public boolean biomeComments = true;
	/** Редкие тёплые реплики «из памяти» про тебя и твоих людей. */
	public boolean storyLines = true;
	/** Дистанция следования: 1.0 как раньше, меньше ближе к тебе, больше дальше (0.5..2.5). */
	public double followScale = 1.0;
	/** С какого расстояния (в блоках) его ставит рядом с тобой, если он отстал (12..80). */
	public int teleportFrom = 26;
	/** Радиус, в котором считаем игрока «увиденным». */
	public int seeRadius = 40;

	public static Config load() {
		Path file = FabricLoader.getInstance().getConfigDir().resolve("mcfriend_client.json");
		Config config = new Config();
		try {
			if (Files.exists(file)) {
				Config read = GSON.fromJson(Files.readString(file, StandardCharsets.UTF_8), Config.class);
				if (read != null) {
					config = read;
				}
			}
			Files.writeString(file, GSON.toJson(config), StandardCharsets.UTF_8);
		} catch (IOException | RuntimeException e) {
			BoryaOnServers.LOG.warn("Не удалось прочитать/записать {}: {}", file, e.toString());
		}
		return config;
	}

	public void save() {
		Path file = FabricLoader.getInstance().getConfigDir().resolve("mcfriend_client.json");
		try {
			Files.writeString(file, GSON.toJson(this), StandardCharsets.UTF_8);
		} catch (IOException e) {
			BoryaOnServers.LOG.warn("Не удалось сохранить {}: {}", file, e.toString());
		}
	}
}
