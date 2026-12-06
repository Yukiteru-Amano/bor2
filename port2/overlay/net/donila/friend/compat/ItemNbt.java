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

   public static net.minecraft.nbt.ListTag saveContainer(HolderLookup.Provider reg, net.minecraft.world.SimpleContainer c) {
      net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
      for (int i = 0; i < c.getContainerSize(); i++) {
         ItemStack s = c.getItem(i);
         if (!s.isEmpty()) {
            net.minecraft.nbt.CompoundTag t = new net.minecraft.nbt.CompoundTag();
            t.putInt("Slot", i);
            t.put("Item", save(reg, s));
            list.add(t);
         }
      }
      return list;
   }

   public static void loadContainer(HolderLookup.Provider reg, net.minecraft.world.SimpleContainer c, net.minecraft.nbt.ListTag list) {
      c.clearContent();
      for (net.minecraft.nbt.Tag e : list) {
         if (e instanceof net.minecraft.nbt.CompoundTag t) {
            int slot = t.getIntOr("Slot", -1);
            if (slot >= 0 && slot < c.getContainerSize() && t.get("Item") != null) {
               load(reg, t.get("Item")).ifPresent(st -> c.setItem(slot, st));
            }
         }
      }
   }
}
