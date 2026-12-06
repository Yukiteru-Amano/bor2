package net.donila.friend.compat;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.core.BlockPos;

/** BlockPos.withinManhattan(pos, rx, ry, rz) убрали: считаем сами, ближние сначала. */
public final class Near {
   private Near() {
   }

   public static List<BlockPos> manhattan(BlockPos c, int rx, int ry, int rz) {
      List<BlockPos> out = new ArrayList<>();
      for (int x = -rx; x <= rx; x++) {
         for (int y = -ry; y <= ry; y++) {
            for (int z = -rz; z <= rz; z++) {
               out.add(c.offset(x, y, z));
            }
         }
      }
      out.sort(Comparator.comparingInt(p -> Math.abs(p.getX() - c.getX()) + Math.abs(p.getY() - c.getY()) + Math.abs(p.getZ() - c.getZ())));
      return out;
   }
}
