package net.donila.friend.compat;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * Замена удалённым в новых версиях классам TieredItem / ArmorItem / PickaxeItem / SwordItem / BedItem.
 * Теперь предметы описываются компонентами и тегами, поэтому «тип» и «ступень» определяются здесь.
 */
public final class Gear {
   private Gear() {
   }

   public enum Tier {
      WOOD(0.0F), STONE(1.0F), IRON(2.0F), GOLD(0.0F), DIAMOND(3.0F), NETHERITE(4.0F);

      private final float bonus;

      Tier(float bonus) {
         this.bonus = bonus;
      }

      public float getAttackDamageBonus() {
         return this.bonus;
      }
   }

   public enum Mat {
      LEATHER, CHAIN, IRON, GOLD, DIAMOND, TURTLE, NETHERITE
   }

   public record Tiered(Tier tier) {
      public Tier getTier() {
         return this.tier;
      }
   }

   public record Armored(EquipmentSlot slot, Mat mat) {
      public Mat getMaterial() {
         return this.mat;
      }

      public EquipmentSlot getEquipmentSlot() {
         return this.slot;
      }

      public int getDefense() {
         int i = switch (this.slot) {
            case HEAD -> 0;
            case CHEST -> 1;
            case LEGS -> 2;
            default -> 3;
         };
         int[] v = switch (this.mat) {
            case LEATHER -> new int[]{1, 3, 2, 1};
            case CHAIN -> new int[]{2, 5, 4, 1};
            case IRON -> new int[]{2, 6, 5, 2};
            case GOLD -> new int[]{2, 5, 3, 1};
            case DIAMOND, NETHERITE -> new int[]{3, 8, 6, 3};
            case TURTLE -> new int[]{2, 0, 0, 0};
         };
         return v[i];
      }

      public float getToughness() {
         return switch (this.mat) {
            case DIAMOND -> 2.0F;
            case NETHERITE -> 3.0F;
            default -> 0.0F;
         };
      }
   }

   private static String path(ItemStack s) {
      return BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
   }

   public static boolean isPickaxe(ItemStack s) {
      return !s.isEmpty() && s.is(ItemTags.PICKAXES);
   }

   public static boolean isPickaxeItem(Item i) {
      return i != null && isPickaxe(new ItemStack(i));
   }

   public static boolean isSword(ItemStack s) {
      return !s.isEmpty() && s.is(ItemTags.SWORDS);
   }

   public static boolean isAxe(ItemStack s) {
      return !s.isEmpty() && s.is(ItemTags.AXES);
   }

   public static boolean isBed(ItemStack s) {
      return !s.isEmpty() && s.is(ItemTags.BEDS);
   }

   public static boolean isDigger(ItemStack s) {
      return !s.isEmpty() && (s.is(ItemTags.PICKAXES) || s.is(ItemTags.AXES) || s.is(ItemTags.SHOVELS) || s.is(ItemTags.HOES));
   }

   public static Block bedBlock(ItemStack s) {
      return s.getItem() instanceof BlockItem b ? b.getBlock() : Blocks.AIR;
   }

   /** Инструмент или оружие с «ступенью» (дерево, камень, железо, золото, алмаз, незерит) или null. */
   public static Tiered tiered(ItemStack s) {
      if (s.isEmpty() || !(isDigger(s) || isSword(s))) {
         return null;
      }
      String p = path(s);
      Tier t = p.startsWith("wooden_") ? Tier.WOOD
         : p.startsWith("stone_") ? Tier.STONE
         : p.startsWith("iron_") ? Tier.IRON
         : p.startsWith("golden_") ? Tier.GOLD
         : p.startsWith("diamond_") ? Tier.DIAMOND
         : p.startsWith("netherite_") ? Tier.NETHERITE : null;
      return t == null ? null : new Tiered(t);
   }

   /** Часть брони или null. */
   public static Armored armored(ItemStack s) {
      if (s.isEmpty()) {
         return null;
      }
      var eq = s.get(DataComponents.EQUIPPABLE);
      if (eq == null || !eq.slot().isArmor()) {
         return null;
      }
      String p = path(s);
      Mat m = p.startsWith("leather_") ? Mat.LEATHER
         : p.startsWith("chainmail_") ? Mat.CHAIN
         : p.startsWith("iron_") ? Mat.IRON
         : p.startsWith("golden_") ? Mat.GOLD
         : p.startsWith("diamond_") ? Mat.DIAMOND
         : p.startsWith("turtle_") ? Mat.TURTLE
         : p.startsWith("netherite_") ? Mat.NETHERITE : null;
      return m == null ? null : new Armored(eq.slot(), m);
   }
}
