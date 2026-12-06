package net.donila.friend.compat;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
import net.minecraft.world.item.consume_effects.ConsumeEffect;

/** Еда теперь описывается компонентом Consumable (время поедания и эффекты). */
public final class Eat {
   private Eat() {
   }

   public static boolean poisons(ItemStack stack) {
      Consumable c = stack.get(DataComponents.CONSUMABLE);
      if (c == null) {
         return false;
      }
      for (ConsumeEffect e : c.onConsumeEffects()) {
         if (e instanceof ApplyStatusEffectsConsumeEffect a) {
            for (var inst : a.effects()) {
               if (!inst.getEffect().value().isBeneficial()) {
                  return true;
               }
            }
         }
      }
      return false;
   }

   public static int chewTicks(ItemStack stack) {
      Consumable c = stack.get(DataComponents.CONSUMABLE);
      return c == null ? 0 : Math.max(1, c.consumeTicks());
   }

   public static void eat(LivingEntity who, ServerLevel level, ItemStack stack) {
      Consumable c = stack.get(DataComponents.CONSUMABLE);
      if (c != null) {
         c.onConsume(level, who, stack);
      }
   }
}
