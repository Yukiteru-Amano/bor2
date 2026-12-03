package ru.mcfriend.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.donila.friend.entity.BoryaEntity;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.mob.EndermanEntity;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.passive.CatEntity;
import net.minecraft.entity.passive.IronGolemEntity;
import net.minecraft.entity.passive.OcelotEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.entity.passive.WanderingTraderEntity;
import net.minecraft.entity.passive.WolfEntity;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.mob.ZombifiedPiglinEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;

/**
 * Повадки оригинального Бори, которые на сервере делают его «живым»:
 * 1) видит врага: становится ЗА тобой (с другой стороны от врага) и присаживается на шифт;
 * 2) ты ставишь или ломаешь блоки: смотрит на них, отходит чуть в сторону и присаживается, пока ты работаешь.
 * В оригинале это задачи Foe и Следит, они завязаны на серверные данные, поэтому здесь они повторены по смыслу
 * по обычным данным клиента. Ничего на сервер не отправляется.
 */
public final class Reflexes {
	public enum Mode {
		FOLLOW, HIDE, WATCH, INSPECT, SHELTER, GUIDE
	}

	/** Что Боря должен делать сейчас. */
	public static final class Plan {
		public Mode mode = Mode.FOLLOW;
		/** Куда встать (null: обычное следование за тобой). */
		public Vec3d spot;
		public boolean run;
		public boolean crouch;
	}

	private static final long WORK_RECENT_MS = 4000;
	private static final long WORK_WINDOW_MS = 10000;
	private long boredAfterMs = 20000 + (long) (Math.random() * 15000);
	private static final int THREAT_MEMORY_TICKS = 80;
	private static final double THREAT_RANGE = 16.0;
	private static final double HIDE_BEHIND = 1.9;
	private static final double WATCH_SIDE = 3.2;

	// события «игрок ставит/ломает блок»: приходят из событий Fabric (BoryaOnServers)
	private static final List<Long> WORK = new ArrayList<>();
	private static Vec3d lastWorkPos;
	private static long lastWorkMs;
	private static long lastWorkMoveMs;

	public static void noteWork(Vec3d pos) {
		long now = System.currentTimeMillis();
		WORK.add(now);
		if (lastWorkPos == null || now - lastWorkMoveMs >= 500) {
			lastWorkPos = pos; // как в оригинале: цель взгляда меняется не чаще, чем раз в полсекунды
			lastWorkMoveMs = now;
		}
		lastWorkMs = now;
		while (!WORK.isEmpty() && now - WORK.get(0) > WORK_WINDOW_MS) {
			WORK.remove(0);
		}
	}

	// стеснение: Боря прячется за тобой от НОВОГО игрока
	private static Entity shyTarget;
	private static long shyUntilMs;
	private static long shyCooldownMs;
	private static final long SHY_FOR_MS = 9000;
	private static final long SHY_COOLDOWN_MS = 90000;

	/** Вызывается, когда рядом впервые увидели незнакомого игрока. */
	public static void shyOf(Entity other, int playersNear) {
		long now = System.currentTimeMillis();
		if (playersNear > 3 || now < shyCooldownMs || Math.random() < 0.4 - BoryaOnServers.memory.caution * 0.3) {
			return; // в лобби с толпой не прячемся, а то будет сидеть за тобой весь день
		}
		shyTarget = other;
		shyUntilMs = now + SHY_FOR_MS;
		shyCooldownMs = now + SHY_COOLDOWN_MS;
	}

	private final Plan plan = new Plan();
	private Entity threat;
	private boolean threatShy;
	private int threatSeenAge = -1000;
	private int scanAt;
	private boolean hidSaid;
	private Vec3d watchSpot;
	private long watchSince;
	private long boredUntil;
	private Mode last = Mode.FOLLOW;
	private int lookAt;
	private boolean shyDone;

	// дождь: ищет сухое место под крышей, пока ты стоишь на месте
	private BlockPos shelter;
	private long shelterGiveUp;
	private long shelterCool;
	private int shelterScanAt;
	private boolean shelterArrived;
	private Vec3d pRef;
	private long stillSince;

	private boolean sheltering(MinecraftClient mc, BoryaEntity b, ClientPlayerEntity p, boolean walking, long nowMs, int age, Plan plan) {
		ClientWorld w = mc.world;
		Vec3d pp = p.getPos();
		if (pRef == null || pp.squaredDistanceTo(pRef) > 0.04) {
			pRef = pp;
			stillSince = nowMs;
		}
		Session s = BoryaOnServers.session();
		boolean rain = BoryaOnServers.config.rainShelter && w.isRaining() && !b.isTouchingWater();
		if (!rain) {
			if (shelter != null && shelterArrived && s != null) {
				s.speak("rain_over", 0, Map.of());
			}
			shelter = null;
			return false;
		}
		BlockPos here = b.getBlockPos();
		if (shelter == null) {
			if (!w.hasRain(here.up()) || nowMs - stillSince < 3000 || nowMs < shelterCool || age < shelterScanAt) {
				return false;
			}
			shelterScanAt = age + 20;
			BlockPos best = null;
			double bestScore = Double.MAX_VALUE;
			BlockPos pb = p.getBlockPos();
			for (int dx = -10; dx <= 10; dx++) {
				for (int dz = -10; dz <= 10; dz++) {
					for (int dy = -2; dy <= 2; dy++) {
						BlockPos c = here.add(dx, dy, dz);
						if (c.getSquaredDistance(pb) > 196.0) {
							continue;
						}
						BlockPos up = c.up();
						BlockPos down = c.down();
						if (!w.getBlockState(c).getCollisionShape(w, c).isEmpty() || !w.getBlockState(up).getCollisionShape(w, up).isEmpty()
								|| !w.getFluidState(c).isEmpty() || !w.getBlockState(down).isSideSolidFullSquare(w, down, Direction.UP)
								|| w.hasRain(up)) {
							continue;
						}
						double score = Math.sqrt(c.getSquaredDistance(here)) + 0.5 * Math.sqrt(c.getSquaredDistance(pb));
						if (score < bestScore) {
							bestScore = score;
							best = c;
						}
					}
				}
			}
			if (best == null) {
				shelterCool = nowMs + 30000;
				return false;
			}
			shelter = best;
			shelterArrived = false;
			shelterGiveUp = nowMs + 25000;
			if (s != null) {
				s.speak("rain_shelter", 1, Map.of());
			}
			Voice.playFace(b, 14, 4.0f);
		}
		Vec3d spot = Vec3d.ofBottomCenter(shelter);
		boolean arrivedNow = b.getPos().distanceTo(spot) <= 1.4;
		if (!arrivedNow && nowMs > shelterGiveUp && !shelterArrived) {
			shelter = null;
			shelterCool = nowMs + 60000;
			return false;
		}
		// ты ушёл далеко от этого места: Боря не отстаёт
		if (pp.distanceTo(spot) > 9.0 && nowMs - stillSince < 1500) {
			shelter = null;
			shelterCool = nowMs + 20000;
			return false;
		}
		plan.mode = Mode.SHELTER;
		plan.spot = spot;
		if (arrivedNow && !shelterArrived) {
			shelterArrived = true;
			Voice.playFace(b, 14, 5.0f);
			if (s != null) {
				s.speak("rain_shelter_in", 1, Map.of());
			}
		}
		return true;
	}

	// «осматривается» (REST/SKY/MOON из оригинала): когда ты стоишь, иногда смотрит на небо, на луну или по сторонам
	private Vec3d glancePoint;
	private int glanceUntil;
	private int nextGlance = 200;

	private void idleGlance(ClientWorld world, BoryaEntity b, Session s, int age) {
		java.util.Random rnd = new java.util.Random();
		nextGlance = age + (int) ((160 + rnd.nextInt(240)) * (1.5 - BoryaOnServers.memory.activity));
		glanceUntil = age + 40 + rnd.nextInt(40);
		Vec3d eye = b.getEyePos();
		boolean overworld = world.getRegistryKey().getValue().toString().equals("minecraft:overworld");
		double theta = world.getSkyAngle(1.0f) * Math.PI * 2.0;
		double sunY = Math.cos(theta);
		Vec3d sun = new Vec3d(-Math.sin(theta), sunY, 0.0);
		if (overworld && !world.isRaining() && rnd.nextInt(3) == 0) {
			if (sunY > 0.25) {
				glancePoint = eye.add(sun.multiply(30.0));
				if (rnd.nextInt(3) == 0) {
					s.speak("look_sun", 0, Map.of());
				}
				return;
			} else if (sunY < -0.25) {
				glancePoint = eye.add(sun.multiply(-30.0));
				if (rnd.nextInt(3) == 0) {
					s.speak("look_moon", 0, Map.of());
				}
				return;
			}
		}
		double ang = rnd.nextDouble() * Math.PI * 2.0;
		glancePoint = eye.add(Math.cos(ang) * 12.0, rnd.nextDouble() * 3.0 - 1.0, Math.sin(ang) * 12.0);
	}

	private static void lookAtPoint(BoryaEntity b, Vec3d at) {
		Vec3d now = b.eyes().точка();
		if (now == null || now.squaredDistanceTo(at) > 1.0E-4) {
			b.eyes().смотреть(at, false);
		}
	}

	private static void lookAtEntity(BoryaEntity b, Entity e) {
		if (b.eyes().кто() != e) {
			b.eyes().смотреть(e);
		}
	}

	// «ты на него уставился»: через пару секунд смотрит в ответ, секунд через шесть говорит (как Watched и «stare» в оригинале)
	private int stareCount;
	private int stareQuiet = 40;
	private boolean stareSaid;
	private boolean stareLooked;

	private static boolean staredAt(ClientPlayerEntity p, BoryaEntity b) {
		Vec3d to = b.getEyePos().subtract(p.getEyePos());
		double d = to.length();
		if (d < 0.5 || d > 16.0) {
			return false;
		}
		double cos = p.getRotationVec(1.0f).dotProduct(to.multiply(1.0 / d));
		double angle = Math.toDegrees(Math.acos(Math.max(-1.0, Math.min(1.0, cos))));
		return angle <= Math.toDegrees(Math.atan2(0.6, d)) && p.canSee(b);
	}

	private void stare(BoryaEntity b, ClientPlayerEntity p, Plan plan, int age) {
		Session s = BoryaOnServers.session();
		if (s == null || plan.mode == Mode.HIDE || plan.mode == Mode.WATCH) {
			stareCount = Math.max(0, stareCount - 1);
			return;
		}
		stareQuiet = s.talking() ? 0 : Math.min(40, stareQuiet + 1);
		boolean staring = staredAt(p, b);
		stareCount = staring && stareQuiet >= 40 ? Math.min(140, stareCount + 1) : Math.max(0, stareCount - 1);
		if (stareCount >= 40 && !stareLooked) {
			stareLooked = true;
			lookAtEntity(b, p);
			Voice.playFace(b, 3, 3.0f); // прищур, как у оригинала
		}
		if (stareCount >= 120 && !stareSaid) {
			stareSaid = true;
			s.speak("stared", 1, Map.of());
		}
		if (stareCount < 40) {
			stareSaid = false;
			stareLooked = false;
		}
	}

	// вода: заходит в воду нехотя, с недовольным лицом
	private boolean inWater;
	private long waterSince;
	private long waterCool;
	private int waterFaceAt;

	private void water(BoryaEntity b, long nowMs, int age) {
		boolean wet = b.isTouchingWater();
		Session s = BoryaOnServers.session();
		if (wet && !inWater) {
			inWater = true;
			waterSince = nowMs;
			if (nowMs >= waterCool && s != null) {
				waterCool = nowMs + 20000;
				s.speak("swim_in", 1, Map.of());
			}
		}
		if (wet && age >= waterFaceAt) {
			waterFaceAt = age + 50;
			Voice.playFace(b, 14, 3.0f);
		}
		if (!wet && inWater) {
			inWater = false;
			if (nowMs - waterSince > 1500 && s != null) {
				s.speak("swim_out", 0, Map.of());
			}
		}
	}

	// осмотр животных и жителей: подходит, приседает, смотрит и говорит
	private static final long INSPECT_FOR_MS = 11000;
	private static final long INSPECT_COOLDOWN_MS = 60000;
	private LivingEntity inspect;
	private long inspectUntilMs;
	private long inspectCooldownMs;
	private boolean inspectSaid;
	private int inspectScanAt;
	private final java.util.LinkedHashSet<java.util.UUID> inspected = new java.util.LinkedHashSet<>();

	private static String inspectTag(LivingEntity e) {
		if (e instanceof CatEntity || e instanceof OcelotEntity) {
			return "inspect_cat";
		}
		if (e instanceof WolfEntity) {
			return "inspect_dog";
		}
		if (e instanceof VillagerEntity || e instanceof WanderingTraderEntity) {
			return "inspect_villager";
		}
		if (e instanceof IronGolemEntity) {
			return "inspect_golem";
		}
		if (e instanceof AnimalEntity) {
			return "inspect_animal";
		}
		return "inspect_other";
	}

	/** Выбрать, кого осмотреть, и вести осмотр. Возвращает true, пока осмотр идёт. */
	private boolean inspecting(MinecraftClient mc, BoryaEntity b, ClientPlayerEntity p, boolean walking, long nowMs, int age, Plan plan) {
		if (!BoryaOnServers.config.inspectMobs) {
			return false;
		}
		if (inspect != null && (nowMs > inspectUntilMs || !inspect.isAlive() || inspect.isRemoved() || inspect.squaredDistanceTo(p) > 196.0)) {
			inspect = null;
			inspectCooldownMs = nowMs + (long) (INSPECT_COOLDOWN_MS * (1.5 - BoryaOnServers.memory.curiosity));
		}
		if (inspect == null) {
			if (nowMs < inspectCooldownMs || age < inspectScanAt || b.squaredDistanceTo(p) > 64.0) {
				return false;
			}
			inspectScanAt = age + 20;
			LivingEntity best = null;
			double bestD = 49.0;
			for (MobEntity e : mc.world.getEntitiesByClass(MobEntity.class, b.getBoundingBox().expand(7.0), m -> m != b && m.isAlive() && !(m instanceof Monster))) {
				if (inspected.contains(e.getUuid()) || e.isBaby() && !(e instanceof AnimalEntity) || e.squaredDistanceTo(p) > 144.0) {
					continue;
				}
				double d = e.squaredDistanceTo(b);
				if (d < bestD) {
					best = e;
					bestD = d;
				}
			}
			if (best == null) {
				return false;
			}
			inspect = best;
			inspectUntilMs = nowMs + INSPECT_FOR_MS;
			BoryaOnServers.memory.bump("curiosity", 0.004);
			inspectSaid = false;
			inspected.add(best.getUuid());
			while (inspected.size() > 60) {
				inspected.remove(inspected.iterator().next());
			}
		}
		plan.mode = Mode.INSPECT;
		Vec3d to = b.getPos().subtract(inspect.getPos());
		to = new Vec3d(to.x, 0, to.z);
		if (to.lengthSquared() < 0.01) {
			to = new Vec3d(1, 0, 0);
		}
		plan.spot = inspect.getPos().add(to.normalize().multiply(1.9));
		boolean near = b.getPos().distanceTo(plan.spot) <= 1.6;
		plan.crouch = near && !walking;
		if (plan.crouch && !inspectSaid) {
			inspectSaid = true;
			Session s = BoryaOnServers.session();
			if (s != null) {
				s.speak(inspectTag(inspect), 1, Map.of("mob", inspect.getName().getString()));
			}
		}
		return true;
	}

	public Plan tick(MinecraftClient mc, BoryaEntity b, ClientPlayerEntity p, boolean walking) {
		ClientWorld world = mc.world;
		int age = b.age;
		long nowMs = System.currentTimeMillis();
		Plan plan = this.plan;
		plan.mode = Mode.FOLLOW;
		plan.spot = null;
		plan.run = false;
		plan.crouch = false;

		// ---- враги ----
		if (age >= scanAt) {
			scanAt = age + 10;
			MobEntity best = null;
			double bestD = Double.MAX_VALUE;
			Box box = p.getBoundingBox().expand(THREAT_RANGE);
			for (MobEntity e : world.getEntitiesByClass(MobEntity.class, box, m -> m instanceof Monster && m.isAlive())) {
				if ((e instanceof EndermanEntity || e instanceof ZombifiedPiglinEntity) && e.getTarget() == null) {
					continue; // нейтральные, пока не злые
				}
				double d = e.squaredDistanceTo(p);
				if (d < bestD && (b.canSee(e) || p.canSee(e))) {
					best = e;
					bestD = d;
				}
			}
			if (best != null) {
				threat = best;
				threatShy = false;
				threatSeenAge = age;
			}
		}
		// ---- стесняется нового игрока ----
		Entity shyT = shyTarget;
		boolean shy = shyT != null && nowMs < shyUntilMs && shyT.isAlive() && !shyT.isRemoved() && shyT.squaredDistanceTo(p) < 400.0;
		if (shy && (threat == null || threatShy || age - threatSeenAge >= THREAT_MEMORY_TICKS)) {
			threat = shyT;
			threatShy = true;
			threatSeenAge = age;
		} else if (!shy && threatShy) {
			threat = null;
			threatShy = false;
			shyTarget = null;
		}
		boolean threatened = threat != null && threat.isAlive() && !threat.isRemoved() && age - threatSeenAge < THREAT_MEMORY_TICKS;

		// ---- ты строишь ----
		// Колбэк атаки срабатывает один раз в начале удара, а ломаешь ты секундами: проверяем каждый тик, что кнопка удара зажата
		// и ты реально бьёшь блок под прицелом.
		if (mc.options.attackKey.isPressed() && mc.interactionManager != null && mc.interactionManager.isBreakingBlock()
				&& mc.crosshairTarget instanceof net.minecraft.util.hit.BlockHitResult hit
				&& hit.getType() == net.minecraft.util.hit.HitResult.Type.BLOCK) {
			noteWork(Vec3d.ofCenter(hit.getBlockPos()));
		}
		boolean fresh = nowMs - lastWorkMs < WORK_RECENT_MS && lastWorkPos != null;
		boolean working = fresh && (last == Mode.WATCH || WORK.size() >= 3) && nowMs >= boredUntil;
		if (working && last != Mode.WATCH) {
			watchSince = nowMs;
		}
		if (working && nowMs - watchSince > boredAfterMs) {
			boredUntil = nowMs + boredAfterMs; // насмотрелся: занимается своим (на столько же)
			boredAfterMs = 20000 + (long) (Math.random() * 15000);
			working = false;
		}

		if (plan.mode == Mode.FOLLOW && last != Mode.HIDE) {
			shyDone = false;
		}
		if (threatened) {
			shyDone = threatShy;
			plan.mode = Mode.HIDE;
			plan.run = !threatShy;
			Vec3d pp = p.getPos();
			Vec3d away = new Vec3d(pp.x - threat.getX(), 0, pp.z - threat.getZ());
			if (away.lengthSquared() < 0.01) {
				away = Vec3d.fromPolar(0, p.getYaw() + 180f).multiply(1, 0, 1); // враг прямо на тебе: просто за спину
			}
			plan.spot = pp.add(away.normalize().multiply(HIDE_BEHIND));
			boolean there = b.getPos().distanceTo(plan.spot) <= 1.8;
			plan.crouch = there && !walking;
		} else if (Guide.active() && Guide.tick(plan, mc, b, p, nowMs, age)) {
			watchSpot = null;
		} else if (working) {
			plan.mode = Mode.WATCH;
			if (watchSpot == null || last != Mode.WATCH) {
				Vec3d pp = p.getPos();
				Vec3d toBlock = new Vec3d(lastWorkPos.x - pp.x, 0, lastWorkPos.z - pp.z);
				if (toBlock.lengthSquared() < 0.01) {
					toBlock = Vec3d.fromPolar(0, p.getYaw());
				}
				Vec3d perp = new Vec3d(-toBlock.z, 0, toBlock.x).normalize();
				Vec3d mine = b.getPos().subtract(pp);
				if (mine.x * perp.x + mine.z * perp.z < 0) {
					perp = perp.multiply(-1); // отходим в ту сторону, где он уже стоит
				}
				watchSpot = pp.add(perp.multiply(WATCH_SIDE));
			}
			plan.spot = watchSpot;
			plan.crouch = b.getPos().distanceTo(watchSpot) <= 1.6 && !walking;
		} else if (sheltering(mc, b, p, walking, nowMs, age, plan)) {
			watchSpot = null;
		} else {
			watchSpot = null;
			inspecting(mc, b, p, walking, nowMs, age, plan);
		}
		water(b, nowMs, age);

		// ---- взгляд и реплики при смене состояния ----
		boolean wasShy = shyDone;
		if (plan.mode != last) {
			Session s = BoryaOnServers.session();
			if (plan.mode == Mode.HIDE && s != null && !hidSaid) {
				hidSaid = true;
				s.speak(threatShy ? "shy_new" : "mob_seen", 1, Map.of());
			} else if (plan.mode == Mode.WATCH && s != null && b.getRandom().nextInt(2) == 0) {
				s.speak("watch_build", 0, Map.of());
			} else if (last == Mode.HIDE && plan.mode == Mode.FOLLOW && s != null) {
				hidSaid = false;
				s.speak(wasShy ? "shy_done" : "mob_gone", 0, Map.of());
			}
			if (plan.mode == Mode.FOLLOW) {
				b.eyes().отпустить();
			}
			last = plan.mode;
		}
		// Взгляд: повторные вызовы смотреть() с той же целью сбрасывают плавный поворот головы и дают подёргивание,
		// поэтому, как в оригинале (Gaze.глазами), задаём цель только когда она сменилась.
		if (plan.mode != Mode.FOLLOW && age >= lookAt) {
			lookAt = age + 5;
			if (plan.mode == Mode.HIDE && threat != null) {
				lookAtEntity(b, threat);
			} else if (plan.mode == Mode.GUIDE) {
				if (Guide.lookAtPlayer()) {
					lookAtEntity(b, p);
				}
			} else if (plan.mode == Mode.SHELTER) {
				lookAtEntity(b, p);
			} else if (plan.mode == Mode.INSPECT && inspect != null) {
				lookAtEntity(b, inspect);
			} else if (plan.mode == Mode.WATCH && lastWorkPos != null) {
				// как в оригинале (Следит): свежий блок (последние полторы секунды) смотрит на блок, пока пауза смотрит на тебя
				if (nowMs - lastWorkMs < 1500) {
					lookAtPoint(b, lastWorkPos);
				} else {
					lookAtEntity(b, p);
				}
				lookAt = age + 3;
			}
		}
		if (plan.mode == Mode.FOLLOW && age >= lookAt && BoryaOnServers.config.lookAtPlayer) {
			lookAt = age + 4;
			if (b.squaredDistanceTo(p) < 144.0) {
				if (age < glanceUntil && glancePoint != null) {
					lookAtPoint(b, glancePoint); // держит взгляд в сторону, пока не пройдёт время
				} else {
					glancePoint = null;
					Session gs = BoryaOnServers.session();
					if (nowMs - stillSince > 3000 && age >= nextGlance && gs != null && !gs.talking() && !p.isSneaking()) {
						idleGlance(mc.world, b, gs, age);
					} else {
						lookAtEntity(b, p);
					}
				}
			} else if (b.eyes().кто() != null || b.eyes().точка() != null) {
				b.eyes().отпустить();
			}
		}
		stare(b, p, plan, age);
		return plan;
	}

	public void reset(BoryaEntity b) {
		Guide.reset();
		glancePoint = null;
		threat = null;
		shelter = null;
		inWater = false;
		inspect = null;
		watchSpot = null;
		last = Mode.FOLLOW;
		hidSaid = false;
		if (b != null) {
			try {
				b.eyes().отпустить();
			} catch (RuntimeException ignored) {
			}
		}
	}
}
