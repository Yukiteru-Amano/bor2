package net.donila.friend.compat;

import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** Таблица топлива убрана из печи (теперь это компонент предмета) - берём приблизительное время горения. */
public final class Fuel {
   private Fuel() {
   }

   public static boolean isFuel(ItemStack s) {
      return burn(s) > 0;
   }

   public static int burn(Item item) {
      return burn(new ItemStack(item));
   }

   public static int burn(ItemStack s) {
      if (s.isEmpty()) {
         return 0;
      } else if (s.is(Items.COAL) || s.is(Items.CHARCOAL)) {
         return 1600;
      } else if (s.is(Items.COAL_BLOCK)) {
         return 16000;
      } else if (s.is(Items.LAVA_BUCKET)) {
         return 20000;
      } else if (s.is(Items.BLAZE_ROD)) {
         return 2400;
      } else if (s.is(Items.DRIED_KELP_BLOCK)) {
         return 4001;
      } else if (s.is(Items.STICK)) {
         return 100;
      } else if (s.is(ItemTags.LOGS_THAT_BURN) || s.is(ItemTags.PLANKS)) {
         return 300;
      } else if (s.is(ItemTags.SAPLINGS)) {
         return 100;
      } else {
         return s.has(DataComponents.COOKING_FUEL) ? 200 : 0;
      }
   }
}
