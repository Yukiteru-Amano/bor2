package net.donila.friend.task;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** Порт: надёжная высота «ног» на поверхности (не зависит от того, как карта высот считает верхний блок). */
public final class SurfacePort {
   private static int логов;

   private static int почемуЛогов;

   public static void почему(BlockState пол, BlockPos ноги) {
      if (почемуЛогов < 4) {
         почемуЛогов++;
         net.donila.friend.McFriend.LOGGER.info("ПОРТ: вход в шахту — под ногами {} на {}", пол.getBlock(), ноги.toShortString());
      }
   }

   private SurfacePort() {
   }

   public static int y(ServerLevel w, int x, int z) {
      int h = w.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
      int верх = Math.min(h + 3, w.getMinY() + w.getHeight() - 2);
      int низ = Math.max(h - 8, w.getMinY() + 1);
      BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
      for (int y = верх; y > низ; y--) {
         p.set(x, y - 1, z);
         BlockState пол = w.getBlockState(p);
         p.set(x, y, z);
         BlockState над = w.getBlockState(p);
         p.set(x, y - 1, z);
         if (!пол.isAir() && !пол.is(BlockTags.LEAVES) && !пол.getCollisionShape(w, p).isEmpty()) {
            p.set(x, y, z);
            if (над.getCollisionShape(w, p).isEmpty() && w.getFluidState(p).isEmpty()) {
               if (y != h && логов < 3) {
                  логов++;
                  net.donila.friend.McFriend.LOGGER.info("ПОРТ: высота поверхности {} {}: карта {}, по блокам {}", x, z, h, y);
               }
               return y;
            }
         }
      }
      return h;
   }
}
