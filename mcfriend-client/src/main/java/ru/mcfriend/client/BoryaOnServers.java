package ru.mcfriend.client;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.item.BlockItem;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Клиентский Боря для любых серверов. Подробности в README.md. */
public final class BoryaOnServers implements ClientModInitializer {
	public static final Logger LOG = LoggerFactory.getLogger("mcfriend_client");

	public static Config config;
	public static Memory memory;
	public static LineBook lines;
	/** Спрятан кнопкой (до конца сессии игры). */
	public static boolean hidden;

	private static Session session;
	private static KeyBinding toggle;

	/** Текущая сессия, если она есть (нужна миксинам). */
	private static void chatSeen(String text) {
		Session s = session;
		if (s != null) {
			s.chatSeen(text);
		}
	}

	public static Session session() {
		return session;
	}

	@Override
	public void onInitializeClient() {
		config = Config.load();
		memory = Memory.load();
		Holidays.ensureFile();
		lines = LineBook.load();

		toggle = KeyBindingHelper.registerKeyBinding(
				new KeyBinding("key.mcfriend_client.toggle", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_J, "category.mcfriend_client"));

		// кто-то написал в чат «Боря»: он откликается (читаем сообщение, ничего не отправляем)
		ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, ts) -> chatSeen(message.getString()));
		ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
			if (!overlay) {
				chatSeen(message.getString());
			}
		});

		// «ты ставишь или ломаешь блоки»: Боря присаживается и смотрит (см. Reflexes)
		AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) -> {
			if (world.isClient && player == MinecraftClient.getInstance().player) {
				Reflexes.noteWork(Vec3d.ofCenter(pos));
				if (session != null) {
					session.hits++;
				}
			}
			return ActionResult.PASS;
		});
		UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
			if (world.isClient && player == MinecraftClient.getInstance().player
					&& player.getStackInHand(hand).getItem() instanceof BlockItem) {
				Reflexes.noteWork(Vec3d.ofCenter(hit.getBlockPos().offset(hit.getSide())));
				if (session != null) {
					session.placed++;
				}
			}
			return ActionResult.PASS;
		});

		ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> client.execute(() -> {
			if (session != null) {
				session.end();
			}
			session = Session.forCurrent(client);
		}));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			if (session != null) {
				session.end();
				session = null;
			}
		});
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (toggle.wasPressed()) {
				hidden = !hidden;
				if (client.player != null) {
					client.player.sendMessage(Text.literal(hidden ? "[Боря] спрятался" : "[Боря] вернулся"), true);
				}
			}
			try {
				PushProbe.tick(client, session == null ? null : session.companion());
			} catch (RuntimeException ignored) {
			}
			if (session != null) {
				try {
					session.tick(client);
				} catch (RuntimeException e) {
					// чтобы одна ошибка не заспамила лог и не уронила игру: выключаем Борю до перезахода
					LOG.error("Клиентский Боря сломался и выключен до следующего захода на сервер", e);
					session.end();
					session = null;
				}
			}
		});
		LOG.info("Боря на серверах: готов (реплик в книге: {})", lines != null ? "загружены" : "нет");
	}
}
