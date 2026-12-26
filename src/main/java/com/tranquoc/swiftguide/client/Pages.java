package com.tranquoc.swiftguide.client;

import com.tranquoc.swiftguide.SwiftGuide;
import com.tranquoc.swiftguide.data.Drop;
import com.tranquoc.swiftguide.data.GuideData;
import java.util.ArrayList;
import java.util.List;
import mezz.jei.api.recipe.types.IRecipeType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;

// Chia dữ liệu thành trang vừa khung JEI.
record Pages(List<GuideData.Ore> ores, List<Mob> mobs, List<Loot> loot, List<Block> blocks, List<Trades> trades) {
	static final IRecipeType<GuideData.Ore> ORES = IRecipeType.create(SwiftGuide.id("ores"), GuideData.Ore.class);
	static final IRecipeType<Mob> MOBS = IRecipeType.create(SwiftGuide.id("mobs"), Mob.class);
	static final IRecipeType<Loot> LOOT = IRecipeType.create(SwiftGuide.id("loot"), Loot.class);
	static final IRecipeType<Block> BLOCKS = IRecipeType.create(SwiftGuide.id("blocks"), Block.class);
	static final IRecipeType<Trades> TRADES = IRecipeType.create(SwiftGuide.id("trades"), Trades.class);

	record Part(int index, int count) {
		String suffix() {
			return count > 1 ? (index + 1) + "/" + count : "";
		}
	}

	record Mob(GuideData.Mob mob, List<Drop> drops, Part part) {}

	record Loot(GuideData.Loot loot, List<Drop> drops, Part part) {}

	record Block(GuideData.BlockDrops block, List<Drop> drops, Part part) {}

	record Trades(GuideData.Trades set, List<GuideData.Trade> trades, Part part) {}

	private interface Factory<R, D> {
		R create(List<D> slice, Part part);
	}

	static Pages of(GuideData data) {
		List<Mob> mobs = new ArrayList<>();
		data.mobs().forEach(m -> split(m.drops(), MobCategory.PER_PAGE, mobs, (slice, part) -> new Mob(m, slice, part)));
		List<Loot> loot = new ArrayList<>();
		data.loot().forEach(l -> split(l.drops(), LootCategory.PER_PAGE, loot, (slice, part) -> new Loot(l, slice, part)));
		List<Block> blocks = new ArrayList<>();
		data.blocks().forEach(b -> split(b.drops(), BlockCategory.PER_PAGE, blocks, (slice, part) -> new Block(b, slice, part)));
		List<Trades> trades = new ArrayList<>();
		data.trades().forEach(t -> split(t.trades(), TradeCategory.PER_PAGE, trades, (slice, part) -> new Trades(t, slice, part)));
		return new Pages(data.ores(), mobs, loot, blocks, trades);
	}

	private static <R, D> void split(List<D> all, int perPage, List<R> out, Factory<R, D> factory) {
		int count = (all.size() + perPage - 1) / perPage;
		for (int i = 0; i < count; i++) {
			out.add(factory.create(all.subList(i * perPage, Math.min(all.size(), (i + 1) * perPage)), new Part(i, count)));
		}
	}

	private static Identifier id(String kind, Identifier of, Part part) {
		return SwiftGuide.id(kind + "/" + of.getNamespace() + "/" + of.getPath() + "/" + part.index);
	}

	static Identifier id(Mob page) {
		return id("mob", BuiltInRegistries.ENTITY_TYPE.getKey(page.mob.type()), page.part);
	}

	static Identifier id(Loot page) {
		return id("loot", page.loot.table(), page.part);
	}

	static Identifier id(Block page) {
		return id("block", BuiltInRegistries.BLOCK.getKey(page.block.block()), page.part);
	}

	static Identifier id(Trades page) {
		return id("trades/" + page.set.level(), page.set.id(), page.part);
	}
}
