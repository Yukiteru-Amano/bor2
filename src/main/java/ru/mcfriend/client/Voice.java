package ru.mcfriend.client;

import java.lang.reflect.Field;
import java.util.ArrayDeque;
import net.donila.friend.entity.BoryaEntity;
import net.minecraft.entity.data.TrackedData;
import net.minecraft.nbt.NbtCompound;

/**
 * Речь Бори. Пузырь над головой в оригинальном моде живёт в синхронизируемом поле SAYS
 * (текст, настроение, номер реплики). На сервере его пишет сервер, здесь мы пишем его сами:
 * оригинальный рендерер, пузырь над инвентарём и «мяу» подхватят это без изменений.
 */
public final class Voice {
	private record Chunk(String text, String mood, int face, int ticks) {
	}

	private static final TrackedData<NbtCompound> SAYS = findSays();

	private final ArrayDeque<Chunk> queue = new ArrayDeque<>();
	private int left;
	private boolean shown;
	private int number;
	private int faceNow;
	private long nextAllowed;

	@SuppressWarnings("unchecked")
	private static TrackedData<NbtCompound> findSays() {
		try {
			Field f = BoryaEntity.class.getDeclaredField("SAYS");
			f.setAccessible(true);
			return (TrackedData<NbtCompound>) f.get(null);
		} catch (Throwable t) {
			BoryaOnServers.LOG.error("Не нашёл поле SAYS у Бори (версия мода другая?). Реплики показываться не будут.", t);
			return null;
		}
	}

	public boolean busy() {
		return shown || !queue.isEmpty();
	}

	/**
	 * priority: 0 — «от нечего делать» (пропускается, если занято), 1 — обычная, 2 — важная (ждёт очереди, паузу игнорирует).
	 */
	public boolean say(String text, String mood, int face, int priority, long now, int gapTicks) {
		if (SAYS == null || text == null || text.isBlank()) {
			return false;
		}
		if (priority < 2 && now < nextAllowed) {
			return false;
		}
		if (busy() && (priority == 0 || (priority == 1 && queue.size() >= 2))) {
			return false;
		}
		// очередь не должна расти без конца даже у важных реплик (иначе он говорит давно прошедшее)
		if (queue.size() >= 4) {
			return false;
		}
		int curFace = face;
		String curMood = mood;
		for (String part : split(LineBook.encodeMarks(text))) {
			// метка лица действует на это предложение и на все следующие, пока не встретится другая
			StringBuilder clean = new StringBuilder();
			for (int i = 0; i < part.length(); i++) {
				char ch = part.charAt(i);
				if (ch == '\uE000' && i + 1 < part.length()) {
					curFace = part.charAt(++i) - '\uE100';
					curMood = LineBook.voiceForFace(curFace);
				} else {
					clean.append(ch);
				}
			}
			String shown = clean.toString().trim();
			if (shown.isEmpty() || shown.chars().noneMatch(Character::isLetterOrDigit)) {
				continue;
			}
			int ticks = Math.max(24, Math.min(240, 10 + Math.round(shown.length() * 3.2f)));
			queue.add(new Chunk(shown, curMood, curFace, ticks));
		}
		nextAllowed = now + gapTicks;
		return true;
	}

	public void clear(BoryaEntity b) {
		queue.clear();
		left = 0;
		if (shown) {
			put(b, "", "спокойно");
			shown = false;
		}
		endFace(b);
	}

	// Публичные методы Eyes для лица на клиенте ничего не делают (они серверные), поэтому запускаем выражение приватным начать(...)
	private static final java.lang.reflect.Method FACE_START = findFaceStart();
	private static final Field FACE_FROM_LINE = findFaceFlag();

	private static java.lang.reflect.Method findFaceStart() {
		try {
			java.lang.reflect.Method m = net.donila.friend.face.Eyes.class.getDeclaredMethod("начать", int.class, float.class);
			m.setAccessible(true);
			return m;
		} catch (Throwable t) {
			BoryaOnServers.LOG.warn("Мимика под реплики недоступна: {}", t.toString());
			return null;
		}
	}

	private static Field findFaceFlag() {
		try {
			Field f = net.donila.friend.face.Eyes.class.getDeclaredField("выходкаРеплики");
			f.setAccessible(true);
			return f;
		} catch (Throwable t) {
			return null;
		}
	}

	/** Запустить выражение лица на заданное время. Работает и вне реплик (для плавания, дождя и т. п.). */
	public static boolean playFace(BoryaEntity b, int face, float secs) {
		if (b == null || FACE_START == null || !Companion.eyesLocal || face == 0) {
			return false;
		}
		try {
			FACE_START.invoke(b.eyes(), face, secs);
			if (FACE_FROM_LINE != null) {
				FACE_FROM_LINE.setBoolean(b.eyes(), true);
			}
			return true;
		} catch (Throwable ignored) {
			return false; // лицо — украшение, из-за него ничего не должно ломаться
		}
	}

	/** Лицо во время реплики. */
	private void showFace(BoryaEntity b, int face, int ticks) {
		if (face == 0 || b.eyes().выходкаСейчас() == face) {
			return;
		}
		if (playFace(b, face, ticks / 20.0f)) {
			faceNow = face;
		}
	}

	private void endFace(BoryaEntity b) {
		faceNow = 0; // выражение само вернётся через заданное время
	}

	public void tick(BoryaEntity b, long now, int gapTicks) {
		if (b == null || SAYS == null) {
			return;
		}
		if (shown) {
			if (--left > 0) {
				return;
			}
			put(b, "", "спокойно");
			shown = false;
			if (queue.isEmpty()) {
				endFace(b);
			}
			left = 8; // короткая пауза между кусками
			nextAllowed = Math.max(nextAllowed, now + gapTicks);
			return;
		}
		if (left > 0) {
			left--;
			return;
		}
		Chunk next = queue.poll();
		if (next != null) {
			put(b, next.text, next.mood);
			showFace(b, next.face, next.ticks + 10);
			shown = true;
			left = next.ticks;
		}
	}

	private void put(BoryaEntity b, String text, String mood) {
		NbtCompound c = new NbtCompound();
		c.putString("т", text);
		c.putString("как", mood);
		c.putInt("н", ++number);
		b.getDataTracker().set(SAYS, c);
	}

	/** Режем реплику на предложения, как это делает сам мод, чтобы в пузыре влезало. */
	static java.util.List<String> split(String phrase) {
		java.util.List<String> parts = new java.util.ArrayList<>();
		StringBuilder cur = new StringBuilder();
		for (int i = 0; i < phrase.length(); i++) {
			char ch = phrase.charAt(i);
			cur.append(ch);
			if (ch == '.' || ch == '!' || ch == '?' || ch == '…') {
				while (i + 1 < phrase.length() && ".!?…".indexOf(phrase.charAt(i + 1)) >= 0) {
					cur.append(phrase.charAt(++i));
				}
				flush(parts, cur);
			}
		}
		flush(parts, cur);
		return parts;
	}

	private static void flush(java.util.List<String> parts, StringBuilder cur) {
		String done = cur.toString().trim();
		if (!done.isEmpty() && done.chars().anyMatch(Character::isLetterOrDigit)) {
			parts.add(done);
		}
		cur.setLength(0);
	}
}
