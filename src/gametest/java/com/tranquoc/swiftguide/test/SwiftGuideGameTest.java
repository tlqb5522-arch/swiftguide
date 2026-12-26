package com.tranquoc.swiftguide.test;

import com.tranquoc.swiftguide.data.Drop;
import com.tranquoc.swiftguide.data.GuideBuilder;
import com.tranquoc.swiftguide.data.GuideData;
import io.netty.buffer.Unpooled;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;

public class SwiftGuideGameTest {
	private static GuideData data;

	private static synchronized GuideData data(GameTestHelper helper) {
		if (data == null) {
			data = GuideBuilder.build(helper.getLevel().getServer());
		}
		return data;
	}

	private static void check(GameTestHelper helper, List<Drop> drops, Item item, int min, int max, double chance) {
		Drop drop = drops.stream().filter(d -> d.item().is(item)).findFirst().orElse(null);
		helper.assertTrue(drop != null && drop.min() == min && drop.max() == max && Math.abs(drop.chance() - chance) < 0.002, item + ": " + drop);
	}

	private static List<Drop> mob(GuideData data, EntityType<?> type) {
		return data.mobs().stream().filter(m -> m.type() == type).findFirst().orElseThrow().drops();
	}

	@GameTest
	public void mobDropsFollowTheRealTables(GameTestHelper helper) {
		GuideData data = data(helper);
		check(helper, mob(data, EntityTypes.ZOMBIE), Items.ROTTEN_FLESH, 1, 2, 2.0 / 3.0);
		check(helper, mob(data, EntityTypes.ZOMBIE), Items.IRON_INGOT, 1, 1, 0.025 / 3.0);
		check(helper, mob(data, EntityTypes.WITHER_SKELETON), Items.WITHER_SKELETON_SKULL, 1, 1, 0.025);
		check(helper, mob(data, EntityTypes.WITHER_SKELETON), Items.COAL, 1, 1, 1.0 / 3.0);
		helper.succeed();
	}

	// So với quay thử bảng loot thật nhiều lần.
	@GameTest
	public void chestChancesMatchRolling(GameTestHelper helper) {
		GuideData data = data(helper);
		var level = helper.getLevel();
		var id = Identifier.withDefaultNamespace("chests/simple_dungeon");
		var table = level.getServer().reloadableRegistries()
				.getLootTable(ResourceKey.create(Registries.LOOT_TABLE, id));
		var params = new LootParams.Builder(level)
				.withParameter(LootContextParams.ORIGIN, helper.absoluteVec(Vec3.ZERO))
				.create(LootContextParamSets.CHEST);
		int rolls = 20000;
		var seen = new HashMap<Item, Integer>();
		var random = RandomSource.create(7L);
		for (int i = 0; i < rolls; i++) {
			var items = new HashSet<Item>();
			table.getRandomItems(params, random).forEach(s -> items.add(s.getItem()));
			items.forEach(item -> seen.merge(item, 1, Integer::sum));
		}
		List<Drop> drops = data.loot().stream().filter(l -> l.table().equals(id)).findFirst().orElseThrow().drops();
		helper.assertTrue(drops.size() == seen.size(), "Same items: " + drops.size() + " vs " + seen.size());
		for (Drop drop : drops) {
			double real = seen.getOrDefault(drop.item().getItem(), 0) / (double) rolls;
			helper.assertTrue(Math.abs(real - drop.chance()) < 0.015, drop.item() + " says " + drop.chance() + ", rolled " + real);
		}
		helper.succeed();
	}

	@GameTest
	public void cropsLeavesAndStone(GameTestHelper helper) {
		GuideData data = data(helper);
		List<Drop> wheat = data.blocks().stream().filter(b -> b.block() == Blocks.WHEAT).findFirst().orElseThrow().drops();
		check(helper, wheat, Items.WHEAT, 1, 1, 1.0);
		List<Drop> stone = data.blocks().stream().filter(b -> b.block() == Blocks.STONE).findFirst().orElseThrow().drops();
		check(helper, stone, Items.COBBLESTONE, 1, 1, 1.0);
		helper.assertTrue(data.blocks().stream().noneMatch(b -> b.block() == Blocks.OAK_PLANKS), "Blocks that drop themselves have no page");
		helper.succeed();
	}

	@GameTest
	public void villagersKeepTheirStations(GameTestHelper helper) {
		GuideData data = data(helper);
		var armorer = data.trades().stream().filter(t -> t.id().getPath().equals("armorer")).toList();
		helper.assertTrue(armorer.size() == 5 && armorer.getFirst().stations().getFirst().is(Items.BLAST_FURNACE), "Armorer: " + armorer.size());
		helper.assertTrue(armorer.getFirst().trades().stream().anyMatch(t -> t.cost().is(Items.COAL) && t.cost().getCount() == 15 && t.result().is(Items.EMERALD)), "Coal for an emerald");
		helper.assertTrue(data.trades().stream().anyMatch(t -> t.level() == 0), "Wandering trader");
		helper.succeed();
	}

	@GameTest
	public void survivesTheNetwork(GameTestHelper helper) {
		GuideData data = data(helper);
		var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), helper.getLevel().registryAccess());
		GuideData.STREAM_CODEC.encode(buffer, data);
		GuideData copy = GuideData.STREAM_CODEC.decode(buffer);
		helper.assertTrue(buffer.readableBytes() == 0 && copy.loot().size() == data.loot().size() && copy.blocks().size() == data.blocks().size(), "Same data on the other side");
		helper.succeed();
	}
}
