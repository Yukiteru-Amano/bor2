package net.donila.friend.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** Мост: сущности Бори по-прежнему пишут/читают CompoundTag, а игра теперь даёт ValueInput/ValueOutput. */
public final class NbtBridge {
   private NbtBridge() {
   }

   public static CompoundTag read(ValueInput in, String key) {
      return in.read(key, CompoundTag.CODEC).orElseGet(CompoundTag::new);
   }

   public static void write(ValueOutput out, String key, CompoundTag tag) {
      out.store(key, CompoundTag.CODEC, tag);
   }
}
