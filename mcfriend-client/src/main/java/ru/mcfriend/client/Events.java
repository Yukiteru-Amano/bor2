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
import net.minecraft.util.math.BlockPos;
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
	private final Map<String, Long> flowerAt = new HashMap<>();
	private long flowerAnyAt = -100000;
	private final Map<String, Integer> counts = new HashMap<>();
	private boolean countsKnown;
	private final Map<String, Long> itemAt = new HashMap<>();
	private long itemAnyAt = -100000;
	private final Set<Integer> strikes = new HashSet<>();
	private long lightningAt = -100000;
	private long fuseAt = -100000;
	private boolean wasSleeping;
	private long sleepStart = -1;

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
		if (now % 40 == 0) {
			flowers(world, me, b, now);
		}
		if (now % 20 == 0) {
			ambient(world, me, b, now);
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

	private void flowers(ClientWorld world, ClientPlayerEntity me, BoryaEntity b, long now) {
		if (now - flowerAnyAt < 20L * 40 || b.squaredDistanceTo(me) > 100.0) {
			return;
		}
		BlockPos c = b.getBlockPos();
		for (int dx = -3; dx <= 3; dx++) {
			for (int dz = -3; dz <= 3; dz++) {
				for (int dy = -1; dy <= 2; dy++) {
					BlockPos pos = c.add(dx, dy, dz);
					var state = world.getBlockState(pos);
					if (state.isAir()) {
						continue;
					}
					String id = Registries.BLOCK.getId(state.getBlock()).getPath();
					if (!FLOWERS.contains(id)) {
						continue;
					}
					Long last = flowerAt.get(id);
					if (last != null && now - last < 20L * 240) {
						continue;
					}
					flowerAt.put(id, now);
					flowerAnyAt = now;
					String tag = "flower_" + id;
					session.speak(session.lines().has(tag) ? tag : "flower_other", 0, Map.of());
					b.eyes().смотреть(net.minecraft.util.math.Vec3d.ofCenter(pos), false);
					return;
				}
			}
		}
	}
}
