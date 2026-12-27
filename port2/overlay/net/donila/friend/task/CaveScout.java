package net.donila.friend.task;

import com.mojang.brigadier.context.CommandContext;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BuiltinStructures;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/** Порт, этап 1: разведка больших пещер и заброшенных шахт вокруг (только в загруженных кусках мира). */
public final class CaveScout {
   public record Find(String kind, BlockPos pos, int score) {
   }

   private CaveScout() {
   }

   public static void register() {
      CommandRegistrationCallback.EVENT.register((dispatcher, registry, environment) -> dispatcher.register(
         Commands.literal("пещеры").requires(кто -> кто.getServer() != null).executes(c -> run(c, 8))
            .then(Commands.argument("кусков", com.mojang.brigadier.arguments.IntegerArgumentType.integer(1, 16))
               .executes(c -> run(c, com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(c, "кусков"))))
      ));
   }

   private static int run(CommandContext<CommandSourceStack> c, int радиус) {
      CommandSourceStack src = c.getSource();
      ServerLevel w = src.getLevel();
      BlockPos я = BlockPos.containing(src.getPosition());
      long t0 = System.nanoTime();
      List<Find> все = scan(w, я, радиус);
      long мс = (System.nanoTime() - t0) / 1000000L;
      src.sendSuccess(() -> Component.literal("Разведка: куски в радиусе " + радиус + ", найдено " + все.size() + ", за " + мс + " мс"), false);
      int n = 0;
      for (Find f : все) {
         if (n++ >= 8) {
            break;
         }
         double d = Math.sqrt(f.pos().distSqr(я));
         String s = "  " + f.kind() + " в " + f.pos().toShortString() + ", " + (int)d + " бл, вес " + f.score();
         src.sendSuccess(() -> Component.literal(s), false);
      }
      return все.size();
   }

   public static List<Find> scan(ServerLevel w, BlockPos центр, int радиус) {
      List<Find> res = new ArrayList<>();
      var реестр = w.registryAccess().lookupOrThrow(Registries.STRUCTURE);
      ChunkPos cc = ChunkPos.containing(центр);
      BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
      for (int dx = -радиус; dx <= радиус; dx++) {
         for (int dz = -радиус; dz <= радиус; dz++) {
            LevelChunk ch = w.getChunkSource().getChunkNow(cc.x() + dx, cc.z() + dz);
            if (ch == null) {
               continue;
            }
            for (Map.Entry<Structure, StructureStart> e : ch.getAllStarts().entrySet()) {
               if (!e.getValue().isValid()) {
                  continue;
               }
               Optional<ResourceKey<Structure>> ключ = реестр.getResourceKey(e.getKey());
               if (ключ.isPresent() && (ключ.get().equals(BuiltinStructures.MINESHAFT) || ключ.get().equals(BuiltinStructures.MINESHAFT_MESA))) {
                  var b = e.getValue().getBoundingBox();
                  res.add(new Find("заброшенная шахта", new BlockPos(b.getCenter().getX(), b.minY(), b.getCenter().getZ()), (b.maxX() - b.minX()) + (b.maxZ() - b.minZ())));
               }
            }
            int воздуха = 0;
            long sx = 0L;
            long sy = 0L;
            long sz = 0L;
            int baseX = ch.getPos().getMinBlockX();
            int baseZ = ch.getPos().getMinBlockZ();
            for (int x = 1; x < 16; x += 4) {
               for (int z = 1; z < 16; z += 4) {
                  int пов = ch.getHeight(Heightmap.Types.WORLD_SURFACE, baseX + x, baseZ + z);
                  int верх = Math.min(пов - 6, 56);
                  for (int y = верх; y > 0; y -= 2) {
                     p.set(baseX + x, y, baseZ + z);
                     BlockState s = ch.getBlockState(p);
                     if (s.isAir()) {
                        воздуха++;
                        sx += baseX + x;
                        sy += y;
                        sz += baseZ + z;
                     }
                  }
               }
            }
            if (воздуха >= 40) {
               res.add(new Find("большая пещера", new BlockPos((int)(sx / воздуха), (int)(sy / воздуха), (int)(sz / воздуха)), воздуха));
            }
         }
      }
      res.sort(Comparator.comparingDouble((Find f) -> f.pos().distSqr(центр)));
      return res;
   }
}
