package net.donila.friend.compat;

import com.mojang.serialization.Codec;
import java.util.function.BiFunction;
import java.util.function.Supplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

/** Мост: старые SavedData на CompoundTag работают через новый SavedDataType + Codec. */
public final class Saved {
   private Saved() {
   }

   public interface Nbt {
      CompoundTag save(CompoundTag tag, HolderLookup.Provider provider);
   }

   public static <T extends SavedData & Nbt> SavedDataType<T> type(String name, Supplier<T> ctor, BiFunction<CompoundTag, HolderLookup.Provider, T> load) {
      Codec<T> codec = CompoundTag.CODEC.xmap(tag -> load.apply(tag, null), t -> t.save(new CompoundTag(), null));
      return new SavedDataType<>(Identifier.fromNamespaceAndPath("mcfriend", name), ctor, codec, DataFixTypes.LEVEL);
   }
}
