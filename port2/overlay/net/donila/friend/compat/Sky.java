package net.donila.friend.compat;

import net.minecraft.world.level.Level;

/** Фаза луны и угол солнца считаются по времени мира (старые методы уровня убрали). */
public final class Sky {
   private Sky() {
   }

   public static int moonPhase(Level level) {
      return (int)(Math.floorDiv(level.getOverworldClockTime(), 24000L) % 8L + 8L) % 8;
   }

   public static float sunAngle(Level level) {
      long t = level.getOverworldClockTime();
      double d0 = (((double)(t % 24000L)) / 24000.0 - 0.25 + 1.0) % 1.0;
      double d1 = 0.5 - Math.cos(d0 * Math.PI) / 2.0;
      return (float)((d0 * 2.0 + d1) / 3.0);
   }

   public static void weather(net.minecraft.server.level.ServerLevel l, int clear, int rain, boolean raining, boolean thunder) {
      var w = l.getWeatherData();
      w.setClearWeatherTime(clear);
      w.setRainTime(rain);
      w.setThunderTime(rain);
      w.setRaining(raining);
      w.setThundering(thunder);
   }
}
