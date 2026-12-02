package ru.mcfriend.client;

import java.util.Map;
import java.util.Random;

/** Мини-игры из колеса (R, «Играем»): камень-ножницы-бумага, угадай число, монетка, да или нет. */
public final class Games {
	private static final Random RND = new Random();
	private static final String[] RPS = {"камень", "ножницы", "бумага"};

	private Games() {
	}

	public static void play(String id) {
		Session s = BoryaOnServers.session();
		if (s == null) {
			return;
		}
		String[] p = id.split(":");
		switch (p[0]) {
			case "rps" -> {
				int yours = p.length > 1 ? Math.max(0, java.util.Arrays.asList("rock", "scissors", "paper").indexOf(p[1])) : 0;
				int mine = RND.nextInt(3);
				String tag = mine == yours ? "rps_draw" : (mine - yours + 3) % 3 == 1 ? "rps_win" : "rps_lose";
				s.speak(tag, 2, Map.of("mine", RPS[mine], "yours", RPS[yours]));
			}
			case "guess" -> {
				int n = p.length > 1 ? parse(p[1]) : 1;
				int secret = RND.nextInt(5) + 1;
				s.speak(secret == n ? "guess_win" : "guess_lose", 2, Map.of("n", String.valueOf(secret), "yours", String.valueOf(n)));
			}
			case "coin" -> {
				boolean heads = RND.nextBoolean();
				String side = heads ? "орёл" : "решка";
				if (p.length > 1) {
					boolean guessHeads = p[1].equals("heads");
					s.speak(guessHeads == heads ? "coin_win" : "coin_lose", 2, Map.of("side", side));
				} else {
					s.speak(heads ? "coin_heads" : "coin_tails", 2, Map.of("side", side));
				}
			}
			case "yesno" -> s.speak(RND.nextBoolean() ? "yesno_yes" : "yesno_no", 2, Map.of());
			default -> {
			}
		}
	}

	private static int parse(String v) {
		try {
			return Integer.parseInt(v);
		} catch (NumberFormatException e) {
			return 1;
		}
	}
}
