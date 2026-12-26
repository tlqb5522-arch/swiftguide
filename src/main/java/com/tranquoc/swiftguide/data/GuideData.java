package com.tranquoc.swiftguide.data;

import com.tranquoc.swiftguide.SwiftGuide;
import java.util.List;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

// Toàn bộ dữ liệu tra cứu, đọc ở máy chủ rồi gửi cho máy chơi.
public record GuideData(List<Ore> ores, List<Mob> mobs, List<Loot> loot, List<BlockDrops> blocks, List<Trades> trades) implements CustomPacketPayload {
	public static final Type<GuideData> TYPE = new Type<>(SwiftGuide.id("data"));

	private static final StreamCodec<RegistryFriendlyByteBuf, List<ItemStack>> STACKS = ItemStack.STREAM_CODEC.apply(ByteBufCodecs.list());

	// perLayer[i]: trung bình bao nhiêu khối quặng mỗi chunk ở tầng minY + i, tính trong đá đặc.
	// biomes rỗng: mọi quần xã của chiều không gian này. allExcept: mọi nơi TRỪ các quần xã trong danh sách.
	public record Ore(Identifier id, List<ItemStack> blocks, Identifier dimension, int minY, List<Float> perLayer, List<Identifier> biomes, boolean allExcept,
			List<Drop> drops, List<Component> notes) {
		static final StreamCodec<RegistryFriendlyByteBuf, Ore> STREAM_CODEC = StreamCodec.composite(
				Identifier.STREAM_CODEC, Ore::id,
				STACKS, Ore::blocks,
				Identifier.STREAM_CODEC, Ore::dimension,
				ByteBufCodecs.VAR_INT, Ore::minY,
				ByteBufCodecs.FLOAT.apply(ByteBufCodecs.list()), Ore::perLayer,
				Identifier.STREAM_CODEC.apply(ByteBufCodecs.list()), Ore::biomes,
				ByteBufCodecs.BOOL, Ore::allExcept,
				Drop.LIST, Ore::drops,
				Drop.NOTES, Ore::notes,
				Ore::new);
	}

	public record Mob(EntityType<?> type, List<Drop> drops) {
		static final StreamCodec<RegistryFriendlyByteBuf, Mob> STREAM_CODEC = StreamCodec.composite(
				ByteBufCodecs.registry(Registries.ENTITY_TYPE), Mob::type,
				Drop.LIST, Mob::drops,
				Mob::new);
	}

	public record Loot(Identifier table, List<Drop> drops) {
		static final StreamCodec<RegistryFriendlyByteBuf, Loot> STREAM_CODEC = StreamCodec.composite(
				Identifier.STREAM_CODEC, Loot::table,
				Drop.LIST, Loot::drops,
				Loot::new);
	}

	public record BlockDrops(Block block, List<Drop> drops) {
		static final StreamCodec<RegistryFriendlyByteBuf, BlockDrops> STREAM_CODEC = StreamCodec.composite(
				ByteBufCodecs.registry(Registries.BLOCK), BlockDrops::block,
				Drop.LIST, BlockDrops::drops,
				BlockDrops::new);
	}

	// level 0: không phải dân làng (người buôn lang thang). pick: mỗi lần lên cấp chọn bao nhiêu món trong danh sách.
	public record Trades(Identifier id, Component name, int level, List<ItemStack> stations, int pick, List<Trade> trades) {
		static final StreamCodec<RegistryFriendlyByteBuf, Trades> STREAM_CODEC = StreamCodec.composite(
				Identifier.STREAM_CODEC, Trades::id,
				ComponentSerialization.STREAM_CODEC, Trades::name,
				ByteBufCodecs.VAR_INT, Trades::level,
				STACKS, Trades::stations,
				ByteBufCodecs.VAR_INT, Trades::pick,
				Trade.STREAM_CODEC.apply(ByteBufCodecs.list()), Trades::trades,
				Trades::new);
	}

	// costMax: giá cao nhất (có món giá thay đổi); second rỗng nếu chỉ trả một món.
	public record Trade(ItemStack cost, int costMax, ItemStack second, ItemStack result, int maxUses, List<Component> notes) {
		static final StreamCodec<RegistryFriendlyByteBuf, Trade> STREAM_CODEC = StreamCodec.composite(
				ItemStack.STREAM_CODEC, Trade::cost,
				ByteBufCodecs.VAR_INT, Trade::costMax,
				ItemStack.OPTIONAL_STREAM_CODEC, Trade::second,
				ItemStack.STREAM_CODEC, Trade::result,
				ByteBufCodecs.VAR_INT, Trade::maxUses,
				Drop.NOTES, Trade::notes,
				Trade::new);
	}

	public static final StreamCodec<RegistryFriendlyByteBuf, GuideData> STREAM_CODEC = StreamCodec.composite(
			Ore.STREAM_CODEC.apply(ByteBufCodecs.list()), GuideData::ores,
			Mob.STREAM_CODEC.apply(ByteBufCodecs.list()), GuideData::mobs,
			Loot.STREAM_CODEC.apply(ByteBufCodecs.list()), GuideData::loot,
			BlockDrops.STREAM_CODEC.apply(ByteBufCodecs.list()), GuideData::blocks,
			Trades.STREAM_CODEC.apply(ByteBufCodecs.list()), GuideData::trades,
			GuideData::new);

	@Override
	public Type<GuideData> type() {
		return TYPE;
	}
}
