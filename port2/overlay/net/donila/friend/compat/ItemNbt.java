package net.donila.friend.compat;

import java.util.Optional;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/** ItemStack.save/parse убрали: теперь через Codec. */
public final class ItemNbt {
   private ItemNbt() {
   }

   public static Tag save(HolderLookup.Provider reg, ItemStack stack) {
      return ItemStack.CODEC.encodeStart(reg.createSerializationContext(NbtOps.INSTANCE), stack).getOrThrow();
   }

   public static Optional<ItemStack> load(HolderLookup.Provider reg, Tag tag) {
      return ItemStack.CODEC.parse(reg.createSerializationContext(NbtOps.INSTANCE), tag).result();
   }
}
