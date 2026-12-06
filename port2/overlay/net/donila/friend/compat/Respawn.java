package net.donila.friend.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;

/** Точка возрождения игрока (в новой версии лежит в RespawnConfig). */
public final class Respawn {
   private Respawn() {
   }

   public static BlockPos pos(ServerPlayer p) {
      var c = p.getRespawnConfig();
      return c == null ? null : c.respawnData().pos();
   }

   public static ResourceKey<Level> dim(ServerPlayer p) {
      var c = p.getRespawnConfig();
      return c == null ? null : c.respawnData().dimension();
   }
}
