package com.tranquoc.swiftguide.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.tranquoc.swiftguide.SwiftGuide;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.TradeSet;
import net.minecraft.world.item.trading.VillagerTrade;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CandleCakeBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import org.jspecify.annotations.Nullable;

public final class GuideBuilder {
	// Bảng loot của khối và quái có trang riêng; trang bị quái mặc sẵn không phải đồ rơi.
	private static final Set<String> SKIPPED = Set.of("blocks", "entities", "equipment", "technical", "inject");

	private GuideBuilder() {}

	public static GuideData build(MinecraftServer server) {
		return build(server, Scores.of(server));
	}

	public static GuideData build(MinecraftServer server, Scores scores) {
		long start = System.nanoTime();
		HolderLookup.Provider registries = server.reloadableRegistries().lookup();
		LootReader loot = new LootReader(registries, server.getResourceManager(), scores);
		OreReader ores = new OreReader(server, loot);
		List<GuideData.Ore> orePages = section("ores", ores::read);
		GuideData data = new GuideData(orePages, section("mobs", () -> mobs(loot)), section("loot", () -> loot(registries, loot)),
				section("blocks", () -> blocks(loot, ores.covered)), section("trades", () -> trades(server, registries, loot)));
		SwiftGuide.LOGGER.info("Read {} ore, {} mob, {} loot, {} block and {} trade pages in {} ms", data.ores().size(), data.mobs().size(), data.loot().size(),
				data.blocks().size(), data.trades().size(), (System.nanoTime() - start) / 1_000_000);
		return data;
	}

	// Một phần hỏng (dữ liệu lạ của mod nào đó) không được kéo theo các phần khác.
	private static <T> List<T> section(String name, Supplier<List<T>> reader) {
		try {
			return reader.get();
		} catch (RuntimeException e) {
			SwiftGuide.LOGGER.error("Could not read {}", name, e);
			return List.of();
		}
	}

	private static List<Drop> safe(LootReader loot, Identifier table) {
		try {
			return loot.read(table);
		} catch (RuntimeException e) {
			SwiftGuide.LOGGER.warn("Skipping loot table {}: {}", table, e.toString());
			return List.of();
		}
	}

	private static List<GuideData.Mob> mobs(LootReader loot) {
		List<GuideData.Mob> pages = new ArrayList<>();
		for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
			type.getDefaultLootTable().ifPresent(table -> {
				List<Drop> drops = SwiftTweaksLink.mob(type, safe(loot, table.identifier()));
				if (!drops.isEmpty()) {
					pages.add(new GuideData.Mob(type, drops.stream().map(GuideBuilder::withoutType).toList()));
				}
			});
		}
		return pages;
	}

	// Trang của con nào thì khỏi ghi "Là: con đó".
	private static Drop withoutType(Drop drop) {
		return new Drop(drop.item(), drop.min(), drop.max(), drop.chance(),
				drop.notes().stream().filter(n -> !(n.getContents() instanceof TranslatableContents t && t.getKey().equals("swiftguide.note.is_type"))).toList());
	}

	private static List<GuideData.Loot> loot(HolderLookup.Provider registries, LootReader loot) {
		List<Identifier> tables = registries.lookupOrThrow(Registries.LOOT_TABLE).listElementIds().map(ResourceKey::identifier)
				.filter(id -> !SKIPPED.contains(id.getPath().split("/")[0])).sorted().toList();
		// Bảng con đã nằm trong bảng khác thì không cần trang riêng.
		Set<String> nested = new HashSet<>();
		for (Identifier id : tables) {
			references(loot.table(id), nested);
		}
		Set<Identifier> used = new HashSet<>();
		for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
			type.getDefaultLootTable().ifPresent(t -> used.add(t.identifier()));
		}
		for (Block block : BuiltInRegistries.BLOCK) {
			block.getLootTable().ifPresent(t -> used.add(t.identifier()));
		}
		List<GuideData.Loot> pages = new ArrayList<>();
		for (Identifier id : tables) {
			if (nested.contains(id.toString()) || used.contains(id)) {
				continue;
			}
			List<Drop> drops = safe(loot, id);
			if (!drops.isEmpty()) {
				pages.add(new GuideData.Loot(id, drops));
			}
		}
		return pages;
	}

	private static void references(@Nullable JsonElement json, Set<String> out) {
		if (json == null) {
			return;
		}
		if (json.isJsonArray()) {
			json.getAsJsonArray().forEach(e -> references(e, out));
		} else if (json.isJsonObject()) {
			JsonObject o = json.getAsJsonObject();
			if (LootReader.string(o, "type", "").equals("minecraft:loot_table")) {
				out.add(LootReader.string(o, "value", ""));
			}
			o.entrySet().forEach(e -> references(e.getValue(), out));
		}
	}

	// Khối đập ra thứ khác với chính nó: cây trồng, lá, cỏ, sỏi, đá...
	private static List<GuideData.BlockDrops> blocks(LootReader loot, Set<Block> ores) {
		List<GuideData.BlockDrops> pages = new ArrayList<>();
		for (Block block : BuiltInRegistries.BLOCK) {
			if (ores.contains(block) || block instanceof FlowerPotBlock || block instanceof CandleCakeBlock) {
				continue;
			}
			block.getLootTable().ifPresent(table -> {
				List<Drop> drops = safe(loot, table.identifier());
				if (block.asItem() == Items.AIR && drops.size() == 1 && drops.getFirst().notes().isEmpty()) {
					return; // vạc đang nấu, thân cây ghép...: chỉ trả lại đúng một thứ
				}
				if (drops.stream().anyMatch(d -> !d.item().is(block.asItem()))) {
					pages.add(new GuideData.BlockDrops(block, drops));
				}
			});
		}
		return pages;
	}

	private static List<GuideData.Trades> trades(MinecraftServer server, HolderLookup.Provider registries, LootReader loot) {
		List<GuideData.Trades> pages = new ArrayList<>();
		Set<ResourceKey<TradeSet>> used = new HashSet<>();
		var sets = server.registryAccess().lookupOrThrow(Registries.TRADE_SET);
		for (var profession : BuiltInRegistries.VILLAGER_PROFESSION.listElements().toList()) {
			Set<Item> stations = new LinkedHashSet<>();
			if (!profession.value().tradeSetsByLevel().isEmpty()) {
				BuiltInRegistries.POINT_OF_INTEREST_TYPE.listElements().filter(poi -> profession.value().acquirableJobSite().test(poi))
						.forEach(poi -> poi.value().matchingStates().stream().map(s -> s.getBlock().asItem()).filter(i -> i != Items.AIR)
								.sorted(Comparator.comparing(i -> BuiltInRegistries.ITEM.getKey(i).toString())).forEach(stations::add));
			}
			profession.value().tradeSetsByLevel().int2ObjectEntrySet().stream().sorted(Comparator.comparingInt(e -> e.getIntKey())).forEach(e -> {
				used.add(e.getValue());
				sets.get(e.getValue()).ifPresent(set -> add(pages, profession.key().identifier(), profession.value().name(), e.getIntKey(), stations, set.value(), loot));
			});
		}
		sets.listElements().filter(set -> !used.contains(set.key())).sorted(Comparator.comparing(s -> s.key().identifier())).forEach(set -> {
			Identifier id = set.key().identifier();
			String key = "swiftguide.trades." + id.getNamespace() + "." + id.getPath().replace('/', '.');
			add(pages, id, Component.translatableWithFallback(key, id.getPath().replace('/', ' ').replace('_', ' ')), 0, Set.of(), set.value(), loot);
		});
		return pages;
	}

	private static void add(List<GuideData.Trades> pages, Identifier id, Component name, int level, Set<Item> stations, TradeSet set, LootReader loot) {
		List<GuideData.Trade> trades = new ArrayList<>();
		set.trades().forEach(trade -> {
			try {
				trades.add(trade(trade.value(), loot));
			} catch (RuntimeException e) {
				SwiftGuide.LOGGER.warn("Skipping a trade of {}: {}", id, e.toString());
			}
		});
		if (!trades.isEmpty()) {
			int pick = (int) Math.round(LootReader.range(loot.encode(TradeSet.CODEC, set).getAsJsonObject().get("amount")).max());
			pages.add(new GuideData.Trades(id, name, level, stations.stream().map(ItemStack::new).toList(), Math.min(pick, trades.size()), trades));
		}
	}

	private static GuideData.Trade trade(VillagerTrade trade, LootReader loot) {
		JsonObject json = loot.encode(VillagerTrade.CODEC, trade).getAsJsonObject();
		List<Component> notes = new ArrayList<>(loot.conditionNotes(json.get("merchant_predicate")));
		ItemStack gives = ItemStackTemplate.CODEC.parse(loot.ops(), json.get("gives")).getOrThrow().create();
		JsonElement modifier = json.get("given_item_modifier");
		ItemStack result = loot.modified(gives, modifier, notes);
		if (modifier != null && modifier.toString().contains("\"include_additional_cost_component\":true")) {
			notes.add(Notes.of("extra_cost"));
		}
		LootReader.Range price = LootReader.range(json.getAsJsonObject("wants").get("count"));
		ItemStack cost = cost(json.getAsJsonObject("wants"), loot);
		ItemStack second = json.has("additional_wants") ? cost(json.getAsJsonObject("additional_wants"), loot) : ItemStack.EMPTY;
		int uses = json.has("max_uses") ? (int) Math.round(LootReader.range(json.get("max_uses")).max()) : 4;
		return new GuideData.Trade(cost, Math.max(cost.getCount(), (int) Math.round(price.max())), second, result, uses, notes);
	}

	private static ItemStack cost(JsonObject json, LootReader loot) {
		int count = (int) Math.max(1, Math.round(LootReader.range(json.get("count")).min()));
		ItemStack stack = new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(json.get("id").getAsString())), count);
		if (json.has("components")) {
			DataComponentPatch.CODEC.parse(loot.ops(), json.get("components")).ifSuccess(stack::applyComponents);
		}
		return stack;
	}
}
