package ru.mcfriend.client;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.text.Text;

/** Дневник Бори: что он помнит, выводится в локальный чат (на сервер не уходит). */
public final class Diary {
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy").withZone(ZoneId.systemDefault());

	private Diary() {
	}

	private static void line(ClientPlayerEntity p, String text) {
		p.sendMessage(Text.literal(text), false);
	}

	public static void servers(MinecraftClient mc) {
		ClientPlayerEntity p = mc.player;
		if (p == null) {
			return;
		}
		line(p, "§6— Дневник Бори: серверы —");
		List<Map.Entry<String, Memory.ServerRec>> list = new ArrayList<>(BoryaOnServers.memory.servers.entrySet());
		list.sort(Comparator.comparingLong((Map.Entry<String, Memory.ServerRec> e) -> e.getValue().lastJoin).reversed());
		int shown = 0;
		for (Map.Entry<String, Memory.ServerRec> e : list) {
			if (shown++ >= 8) {
				break;
			}
			Memory.ServerRec r = e.getValue();
			String name = r.name == null || r.name.isBlank() ? e.getKey() : r.name;
			String last = r.lastJoin > 0 ? DATE.format(Instant.ofEpochMilli(r.lastJoin)) : "—";
			line(p, "§e" + name + "§7 · заходов " + r.visits + " · " + (r.minutes / 60) + " ч " + (r.minutes % 60) + " мин · смертей " + r.deaths
					+ " · был " + last + (r.wps().isEmpty() ? "" : " · меток " + r.wps().size()));
		}
		line(p, "§7Биомов открыто: " + BoryaOnServers.memory.biomeSet().size());
	}

	public static void players(MinecraftClient mc, Memory.ServerRec rec) {
		ClientPlayerEntity p = mc.player;
		if (p == null) {
			return;
		}
		line(p, "§6— Дневник Бори: игроки здесь —");
		List<Map.Entry<String, Memory.PlayerRec>> list = new ArrayList<>(rec.players.entrySet());
		list.sort(Comparator.comparingInt((Map.Entry<String, Memory.PlayerRec> e) -> e.getValue().meetings).reversed());
		if (list.isEmpty()) {
			line(p, "§7Пока никого не запомнил.");
			return;
		}
		int shown = 0;
		for (Map.Entry<String, Memory.PlayerRec> e : list) {
			if (shown++ >= 10) {
				break;
			}
			Memory.PlayerRec r = e.getValue();
			String mark = r.rel > 0 ? " §a♥" : r.rel < 0 ? " §c✖" : "";
			line(p, "§e" + e.getKey() + mark + "§7 · встреч " + r.meetings + " · рядом " + (r.nearSeconds / 60) + " мин");
		}
	}

	private static String bar(double v) {
		int n = (int) Math.round(v * 10);
		return "§a" + "█".repeat(Math.max(0, n)) + "§8" + "█".repeat(Math.max(0, 10 - n));
	}

	public static void character(MinecraftClient mc) {
		ClientPlayerEntity p = mc.player;
		if (p == null) {
			return;
		}
		Memory m = BoryaOnServers.memory;
		line(p, "§6— Характер Бори —");
		line(p, "§eЛюбопытство " + bar(m.curiosity));
		line(p, "§eОсторожность " + bar(m.caution));
		line(p, "§eАктивность " + bar(m.activity));
		line(p, "§7Меняется медленно: новые биомы и осмотры мобов будят любопытство, смерти делают осторожнее.");
	}

	public static void here(MinecraftClient mc, Memory.ServerRec r) {
		ClientPlayerEntity p = mc.player;
		if (p == null) {
			return;
		}
		line(p, "§6— Что Боря помнит про этот сервер —");
		line(p, "§7Заходов: " + r.visits + " · времени: " + (r.minutes / 60) + " ч " + (r.minutes % 60) + " мин · смертей: " + r.deaths);
		if (r.lastEvent != null) {
			line(p, "§eПоследнее событие: §7" + r.lastEvent + " (" + DATE.format(Instant.ofEpochMilli(r.lastEventAt)) + ")");
		}
		if (r.lastSummary != null) {
			line(p, "§eПрошлая сессия: §7ты " + r.lastSummary);
		}
		if (r.modeTrail != null && !r.modeTrail.isEmpty()) {
			line(p, "§eРежимы: §7" + String.join("; ", r.modeTrail));
		}
		if (r.unknownModes != null && !r.unknownModes.isEmpty()) {
			line(p, "§eНе понял режимы: §7" + String.join(", ", r.unknownModes));
		}
		line(p, "§7Меток: " + r.wps().size() + " · игроков запомнено: " + r.players.size());
	}
}
