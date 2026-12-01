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
