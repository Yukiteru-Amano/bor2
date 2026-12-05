package net.donila.friend.compat;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.syncher.EntityDataSerializer;
import net.minecraft.network.syncher.EntityDataSerializers;

/** Сериализатор CompoundTag для синхронизируемых данных сущности (в игре его убрали). */
public final class Serializers {
   public static final EntityDataSerializer<CompoundTag> COMPOUND = EntityDataSerializer.forValueType(ByteBufCodecs.COMPOUND_TAG);

   static {
      EntityDataSerializers.registerSerializer(COMPOUND);
   }

   private Serializers() {
   }
}
