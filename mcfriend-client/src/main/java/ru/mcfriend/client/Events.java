package ru.mcfriend.client;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import net.donila.friend.entity.BoryaEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.LightningEntity;
import net.minecraft.entity.mob.CreeperEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.util.math.Box;

/**
 * Мелкие события вокруг: цветы, молния, шипящий крипер, ценные находки в твоём инвентаре, сон.
 * Только смотрит и комментирует, в мире ничего не трогает и на сервер ничего не шлёт.
 */
public final class Events {
	private static final Set<String> FLOWERS = Set.of("dandelion", "poppy", "blue_orchid", "allium", "azure_bluet", "red_tulip", "orange_tulip",
			"white_tulip", "pink_tulip", "oxeye_daisy", "cornflower", "lily_of_the_valley", "wither_rose", "sunflower", "lilac", "rose_bush",
			"peony", "torchflower", "pitcher_plant");
	private static final Set<String> ITEMS = Set.of("diamond", "emerald", "ancient_debris", "netherite_scrap", "netherite_ingot", "elytra",
			"totem_of_undying", "nether_star", "dragon_egg", "trident", "enchanted_golden_apple", "heart_of_the_sea", "beacon", "ender_pearl",
			"golden_apple", "shulker_box", "amethyst_shard", "echo_shard", "disc_fragment_5", "music_disc_pigstep", "sniffer_egg", "wind_charge");

	private final Session session;
	private long flowerHoldAt = -100000;
	private final Map<String, Integer> counts = new HashMap<>();
	private boolean countsKnown;
	private final Map<String, Long> itemAt = new HashMap<>();
	private long itemAnyAt = -100000;
	private final Set<Integer> strikes = new HashSet<>();
	private long lightningAt = -100000;
	private long fuseAt = -100000;
	private boolean wasSleeping;
	private long sleepStart = -1;

	private final long startMs = System.currentTimeMillis();
	private long nextCareMin = 60;
	private boolean lateSaid;
	private String lastBiome = "";
	private long biomeAt = -100000;

	public Events(Session session) {
		this.session = session;
	}

	public void tick(MinecraftClient mc, long now) {
		ClientPlayerEntity me = mc.player;
		ClientWorld world = mc.world;
		BoryaEntity b = session.companion().entity();
		if (me == null || world == null || b == null || !session.companion().present()) {
			return;
		}
		if (now % 5 == 0) {
			lightningAndCreepers(world, me, b, now);
		}
		if (now % 10 == 0) {
			items(me, now);
			sleep(me, now);
		}
		if (now % 20 == 0) {
			ambient(world, me, b, now);
			biome(world, me, now);
		}
		if (now % 1200 == 300) {
			care();
			Holidays.check(session);
			story(now);
		}
	}

	private void lightningAndCreepers(ClientWorld world, ClientPlayerEntity me, BoryaEntity b, long now) {
		Box box = me.getBoundingBox().expand(48);
		for (LightningEntity l : world.getEntitiesByClass(LightningEntity.class, box, e -> true)) {
			if (strikes.add(l.getId()) && now - lightningAt > 160) {
				lightningAt = now;
				session.speak("lightning", 2, Map.of());
				Voice.playFace(b, 16, 2.5f);
			}
		}
		if (strikes.size() > 200) {
			strikes.clear();
		}
		if (now - fuseAt > 240) {
			for (CreeperEntity c : world.getEntitiesByClass(CreeperEntity.class, me.getBoundingBox().expand(10), e -> e.isAlive())) {
				if (c.isIgnited() || c.getClientFuseTime(1.0f) > 0.3f) {
					fuseAt = now;
					session.speak("creeper_fuse", 2, Map.of());
					Voice.playFace(b, 16, 2.5f);
					break;
				}
			}
		}
	}

	private void items(ClientPlayerEntity me, long now) {
		Map<String, Integer> now_ = new HashMap<>();
		for (java.util.List<ItemStack> part : java.util.List.of(me.getInventory().main, me.getInventory().offHand)) {
			for (ItemStack st : part) {
				if (st.isEmpty()) {
					continue;
				}
				String id = Registries.ITEM.getId(st.getItem()).getPath();
				if (id.endsWith("shulker_box")) {
					id = "shulker_box";
				}
				if (ITEMS.contains(id)) {
					now_.merge(id, st.getCount(), Integer::sum);
				}
			}
		}
		if (countsKnown && now - itemAnyAt > 400) {
			for (Map.Entry<String, Integer> e : now_.entrySet()) {
				int was = counts.getOrDefault(e.getKey(), 0);
				Long last = itemAt.get(e.getKey());
				if (e.getValue() > was && (last == null || now - last > 20L * 300)) {
					String tag = "item_" + e.getKey();
					if (session.lines().has(tag)) {
						itemAt.put(e.getKey(), now);
						itemAnyAt = now;
						session.speak(tag, 1, Map.of());
						break;
					}
				}
			}
		}
		counts.clear();
		counts.putAll(now_);
		countsKnown = true;
	}

	// мелочи вокруг: рассвет/закат, холод и жара, уровни опыта, рыба в руке, лодка/лошадь/элитры
	private long lastDay = -1;
	private long duskDay = -1;
	private long coldAt = -100000;
	private long hotAt = -100000;
	private long fishAt = -100000;
	private long rideAt = -100000;
	private int lastLevel = -1;
	private int lastRide;

	private void ambient(ClientWorld world, ClientPlayerEntity me, BoryaEntity b, long now) {
		boolean overworld = world.getRegistryKey().getValue().toString().equals("minecraft:overworld");
		long tod = world.getTimeOfDay() % 24000L;
		long day = world.getTimeOfDay() / 24000L;
		if (overworld && !world.isRaining()) {
			if (tod < 300 && day != lastDay) {
				lastDay = day;
				session.speak("dawn", 0, Map.of());
			}
			if (tod >= 12000 && tod < 12300 && day != duskDay) {
				duskDay = day;
				session.speak("dusk", 0, Map.of());
			}
		}
		if (overworld) {
			float temp = world.getBiome(me.getBlockPos()).value().getTemperature();
			if (temp < 0.1f && now - coldAt > 20L * 240) {
				coldAt = now;
				session.speak("cold", 0, Map.of());
			} else if (temp >= 1.5f && now - hotAt > 20L * 240) {
				hotAt = now;
				session.speak("hot", 0, Map.of());
			}
		}
		int level = me.experienceLevel;
		if (lastLevel >= 0 && level > lastLevel) {
			for (int mark : new int[]{10, 20, 30, 40, 50}) {
				if (lastLevel < mark && level >= mark) {
					session.speak("xp_level", 1, Map.of("level", String.valueOf(mark)));
				}
			}
		}
		lastLevel = level;
		String hand = Registries.ITEM.getId(me.getMainHandStack().getItem()).getPath();
		if (FLOWERS.contains(hand) && now - flowerHoldAt > 20L * 240 && b.squaredDistanceTo(me) < 64.0) {
			flowerHoldAt = now;
			session.speak(hand.equals("wither_rose") ? "flower_hold_wither" : "flower_hold", 1, Map.of());
		}
		if ((hand.equals("cod") || hand.equals("salmon") || hand.equals("cooked_cod") || hand.equals("cooked_salmon") || hand.equals("tropical_fish"))
				&& now - fishAt > 20L * 240 && b.squaredDistanceTo(me) < 64.0) {
			fishAt = now;
			session.speak("fish_hold", 1, Map.of());
			Voice.playFace(b, 4, 3.0f);
		}
		int ride = me.isFallFlying() ? 3 : me.getVehicle() instanceof net.minecraft.entity.vehicle.BoatEntity ? 1
				: me.getVehicle() instanceof net.minecraft.entity.passive.AbstractHorseEntity ? 2 : 0;
		if (ride != 0 && ride != lastRide && now - rideAt > 20L * 120) {
			rideAt = now;
			session.speak(ride == 1 ? "ride_boat" : ride == 2 ? "ride_horse" : "fly_elytra", 1, Map.of());
		}
		lastRide = ride;
	}

	private static String biomeGroup(String id) {
		String[][] groups = {{"jungle", "jungle"}, {"desert", "desert"}, {"badlands", "badlands"}, {"snow", "snow"}, {"frozen", "snow"}, {"ice_", "snow"},
				{"grove", "snow"}, {"peaks", "snow"}, {"ocean", "ocean"}, {"beach", "beach"}, {"swamp", "swamp"}, {"mangrove", "swamp"}, {"cherry", "cherry"},
				{"deep_dark", "deep_dark"}, {"dripstone", "caves"}, {"lush", "caves"}, {"mushroom", "mushroom"}, {"nether_wastes", "nether_biome"},
				{"crimson", "nether_biome"}, {"warped", "nether_biome"}, {"soul_sand", "nether_biome"}, {"basalt", "nether_biome"}, {"end_", "end_biome"},
				{"the_end", "end_biome"}, {"savanna", "savanna"}, {"taiga", "taiga"}, {"meadow", "meadow"}, {"flower", "meadow"}, {"forest", "forest"},
				{"birch", "forest"}, {"plains", "plains"}, {"river", "river"}, {"windswept", "mountain"}, {"stony", "mountain"}, {"hills", "mountain"}};
		for (String[] g : groups) {
			if (id.contains(g[0])) {
				return g[1];
			}
		}
		return "new";
	}

	/** Новый для тебя биом: Боря впервые комментирует (запоминает биомы на всех серверах). */
	private void biome(ClientWorld world, ClientPlayerEntity me, long now) {
		if (!BoryaOnServers.config.biomeComments) {
			return;
		}
		var entry = world.getBiome(me.getBlockPos());
		var key = entry.getKey();
		if (key.isEmpty()) {
			return;
		}
		String full = key.get().getValue().toString();
		if (full.equals(lastBiome)) {
			return;
		}
		lastBiome = full;
		if (now - biomeAt < 20L * 60 || BoryaOnServers.memory.biomeSet().contains(full)) {
			return;
		}
		BoryaOnServers.memory.biomeSet().add(full);
		session.newBiomes++;
		BoryaOnServers.memory.bump("curiosity", 0.02);
		BoryaOnServers.memory.bump("activity", 0.01);
		biomeAt = now;
		session.saveSoon();
		String group = biomeGroup(key.get().getValue().getPath());
		String name = net.minecraft.text.Text.translatable("biome." + key.get().getValue().getNamespace() + "." + key.get().getValue().getPath()).getString();
		String tag = "biome_" + group;
		session.speak(session.lines().has(tag) ? tag : "biome_new", 1, Map.of("biome", name));
	}

	private long storyAt = 20L * 60 * 25;

	/** Редкая тёплая реплика «из памяти» примерно раз в полчаса игры. */
	private void story(long now) {
		if (!BoryaOnServers.config.storyLines || now < storyAt || session.talking()) {
			return;
		}
		storyAt = now + 20L * 60 * (25 + session.random().nextInt(20));
		session.speak("story", 0, Map.of());
	}

	/** Забота: напоминания размяться и лечь спать (по настоящему времени). */
	private void care() {
		if (!BoryaOnServers.config.care) {
			return;
		}
		long minutes = (System.currentTimeMillis() - startMs) / 60000L;
		if (minutes >= nextCareMin) {
			nextCareMin = (minutes / 60 + 1) * 60;
			String recap = session.recap();
			if (recap != null && session.random().nextInt(2) == 0) {
				session.speak("story_recap", 1, Map.of("recap", recap, "h", String.valueOf(minutes / 60)));
			} else {
				session.speak(minutes >= 180 ? "care_long" : "care_break", 1, Map.of("h", String.valueOf(minutes / 60)));
			}
			return;
		}
		int hour = java.time.LocalTime.now().getHour();
		if (!lateSaid && hour >= 1 && hour < 5 && minutes >= 5) {
			lateSaid = true;
			session.speak("care_late", 1, Map.of());
		}
	}

	/** Кто-то написал в чат «Боря»: он откликается. */
	public void onChat(String text, long now) {
		if (now - calledAt > 20L * 25 && CALLED.matcher(text).find()) {
			calledAt = now;
			session.speak("called", 1, Map.of());
		}
	}

	private long calledAt = -100000;
	private static final java.util.regex.Pattern CALLED = java.util.regex.Pattern.compile("(?iu)(?<![а-яёa-z])(бор[яеюи]|борь\\p{L}*|borya)(?![а-яёa-z])");

	private void sleep(ClientPlayerEntity me, long now) {
		boolean sleeping = me.isSleeping();
		if (sleeping && !wasSleeping) {
			sleepStart = now;
		}
		if (sleeping && sleepStart >= 0 && now - sleepStart > 40) {
			sleepStart = -1;
			session.speak("sleep_start", 1, Map.of());
		}
		if (!sleeping && wasSleeping && sleepStart < 0) {
			session.speak("sleep_wake", 0, Map.of());
		}
		if (!sleeping) {
			sleepStart = -1;
		}
		wasSleeping = sleeping;
	}
}
