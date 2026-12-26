package com.tranquoc.swiftguide.data;

import java.util.List;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;

// Một món có thể rơi: mỗi lần rơi từ min tới max cái, xác suất có rơi là chance (0..1).
public record Drop(ItemStack item, int min, int max, float chance, List<Component> notes) {
	public static final StreamCodec<RegistryFriendlyByteBuf, List<Component>> NOTES = ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list());
	public static final StreamCodec<RegistryFriendlyByteBuf, Drop> STREAM_CODEC = StreamCodec.composite(
			ItemStack.STREAM_CODEC, Drop::item,
			ByteBufCodecs.VAR_INT, Drop::min,
			ByteBufCodecs.VAR_INT, Drop::max,
			ByteBufCodecs.FLOAT, Drop::chance,
			NOTES, Drop::notes,
			Drop::new);
	public static final StreamCodec<RegistryFriendlyByteBuf, List<Drop>> LIST = STREAM_CODEC.apply(ByteBufCodecs.list());
}
