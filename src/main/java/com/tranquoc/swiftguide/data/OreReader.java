package com.tranquoc.swiftguide.data;

import com.tranquoc.swiftguide.SwiftGuide;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.tag.convention.v2.ConventionalBlockTags;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.AbstractOreFeature;
import net.minecraft.world.level.levelgen.feature.ScatteredOreFeature;
import net.minecraft.world.level.levelgen.material.rule.OreVeinRule;
import net.minecraft.world.level.levelgen.placement.HeightRangePlacement;
import net.minecraft.world.level.levelgen.placement.HeightmapPlacement;
import net.minecraft.world.level.levelgen.placement.OffsetPlacement;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.placement.RandomChancePlacement;
import net.minecraft.world.level.levelgen.placement.RarityFilter;
import net.minecraft.world.level.levelgen.placement.RepeatingPlacement;

// Phân bố quặng thật: chạy đúng các bước rải mạch mà thế giới này đang dùng (đã qua Orelode, gói dữ liệu, mod thêm quặng),
// chỉ bỏ những bước phải nhìn vào địa hình.
final class OreReader {
	private static final int CHUNKS = 3000;
	private static final int ENOUGH = 60000;

	private final MinecraftServer server;
	private final LootReader loot;
	private final Map<AbstractOreFeature, Boolean> known = new IdentityHashMap<>();
	private final Map<Block, Component> giantVeins = new HashMap<>();
	private final Map<PlacedFeature, double[]> layers = new IdentityHashMap<>();
	private int minY;
	private int depth;
	private int seaLevel;
	final Set<Block> covered = new LinkedHashSet<>();

	OreReader(MinecraftServer server, LootReader loot) {
		this.server = server;
		this.loot = loot;
	}

	static boolean isOre(Block block) {
		return block.defaultBlockState().is(ConventionalBlockTags.ORES) || block == Blocks.ANCIENT_DEBRIS
				|| BuiltInRegistries.BLOCK.getKey(block).getPath().matches("(.*_)?ores?(_.*)?");
	}

	List<GuideData.Ore> read() {
		server.registryAccess().lookupOrThrow(Registries.MATERIAL_RULE).forEach(rule -> {
			if (rule instanceof OreVeinRule vein) {
				giantVeins.put(vein.oreBlock().getBlock(), vein.fillerBlock().getBlock().getName());
			}
		});
		List<GuideData.Ore> pages = new ArrayList<>();
		for (ServerLevel level : server.getAllLevels()) {
			try {
				read(level, pages);
			} catch (RuntimeException e) {
				SwiftGuide.LOGGER.warn("Could not read ores of {}", level.dimension().identifier(), e);
			}
		}
		return pages;
	}

	private void read(ServerLevel level, List<GuideData.Ore> pages) {
		ChunkGenerator generator = level.getChunkSource().getGenerator();
		Set<Holder<Biome>> biomes = generator.getBiomeSource().possibleBiomes();
		PlacementContext context = new PlacementContext(level, generator, Optional.empty());
		minY = Math.max(level.getMinY(), generator.getMinY());
		depth = Math.min(level.getHeight(), generator.getGenDepth());
		seaLevel = generator.getSeaLevel();
		layers.clear(); // độ cao phụ thuộc chiều không gian
		// Quặng -> bộ mạch sinh ra nó -> các quần xã có đúng bộ đó.
		Map<Block, Map<Set<PlacedFeature>, List<Identifier>>> found = new LinkedHashMap<>();
		Map<Block, Set<Block>> variants = new HashMap<>();
		for (Holder<Biome> biome : biomes) {
			Map<Block, Set<PlacedFeature>> here = new LinkedHashMap<>();
			for (HolderSet<PlacedFeature> step : generator.getBiomeGenerationSettings(biome).features()) {
				for (Holder<PlacedFeature> placed : step) {
					for (AbstractOreFeature feature : oresIn(placed.value())) {
						List<Block> blocks = oreBlocks(feature);
						here.computeIfAbsent(blocks.getFirst(), b -> Collections.newSetFromMap(new IdentityHashMap<>())).add(placed.value());
						variants.computeIfAbsent(blocks.getFirst(), b -> new LinkedHashSet<>()).addAll(blocks);
					}
				}
			}
			Identifier id = biome.unwrapKey().map(k -> k.identifier()).orElse(SwiftGuide.id("unknown"));
			here.forEach((ore, set) -> found.computeIfAbsent(ore, o -> new LinkedHashMap<>()).computeIfAbsent(set, s -> new ArrayList<>()).add(id));
		}
		Identifier dimension = level.dimension().identifier();
		found.forEach((ore, groups) -> {
			List<Drop> drops = drops(variants.get(ore));
			// Quần xã khác nhau mà phân bố như nhau thì chung một trang.
			List<Group> curves = new ArrayList<>();
			groups.forEach((set, in) -> {
				double[] sum = new double[depth];
				for (PlacedFeature placed : set) {
					double[] one = layers.computeIfAbsent(placed, p -> simulate(p, context));
					for (int i = 0; i < sum.length; i++) {
						sum[i] += one[i];
					}
				}
				curves.stream().filter(c -> same(c.layers, sum)).findFirst().ifPresentOrElse(c -> c.biomes.addAll(in), () -> curves.add(new Group(sum, new ArrayList<>(in))));
			});
			curves.sort(Comparator.comparingInt(c -> -c.biomes.size()));
			int index = 0;
			for (Group group : curves) {
				double[] sum = group.layers;
				int from = 0;
				int to = sum.length - 1;
				while (from <= to && sum[from] < 1.0E-4) {
					from++;
				}
				while (to >= from && sum[to] < 1.0E-4) {
					to--;
				}
				if (from > to) {
					continue;
				}
				List<Float> visible = new ArrayList<>(to - from + 1);
				for (int i = from; i <= to; i++) {
					visible.add((float) sum[i]);
				}
				List<Identifier> in = group.biomes.stream().sorted().toList();
				boolean except = in.size() * 2 > biomes.size();
				List<Identifier> listed = !except ? in : biomes.stream().flatMap(b -> b.unwrapKey().stream()).map(k -> k.identifier())
						.filter(b -> !in.contains(b)).sorted().toList();
				List<Component> notes = new ArrayList<>();
				for (Block block : variants.get(ore)) {
					if (giantVeins.containsKey(block)) {
						notes.add(Notes.of("giant_vein", giantVeins.get(block)));
						break;
					}
				}
				Identifier oreId = BuiltInRegistries.BLOCK.getKey(ore);
				List<ItemStack> stacks = variants.get(ore).stream().map(ItemStack::new).filter(s -> !s.isEmpty()).toList();
				pages.add(new GuideData.Ore(SwiftGuide.id("ore/" + dimension.getNamespace() + "/" + dimension.getPath() + "/" + oreId.getNamespace() + "/" + oreId.getPath() + "/" + index++),
						stacks, dimension, minY + from, visible, listed, except, drops, notes));
			}
		});
		variants.values().forEach(covered::addAll);
	}

	private record Group(double[] layers, List<Identifier> biomes) {}

	private static boolean same(double[] a, double[] b) {
		double difference = 0.0;
		double total = 0.0;
		for (int i = 0; i < a.length; i++) {
			difference += Math.abs(a[i] - b[i]);
			total += Math.max(a[i], b[i]);
		}
		return difference <= total * 0.04;
	}

	private List<Drop> drops(Set<Block> blocks) {
		Map<Object, Drop> all = new LinkedHashMap<>();
		for (Block block : blocks) {
			block.getLootTable().ifPresent(table -> {
				for (Drop listed : loot.read(table.identifier())) {
					Drop drop = block == Blocks.NETHER_GOLD_ORE ? SwiftTweaksLink.netherGold(listed) : listed;
					all.putIfAbsent(List.of(ItemStack.hashItemAndComponents(drop.item()), drop.min(), drop.max(), drop.notes()), drop);
				}
			});
		}
		// Quặng thô, đá quý trước; khối quặng nguyên (Silk Touch) sau.
		return all.values().stream().sorted(Comparator.comparing(d -> blocks.contains(Block.byItem(d.item().getItem())))).toList();
	}

	private List<AbstractOreFeature> oresIn(PlacedFeature placed) {
		List<AbstractOreFeature> ores = new ArrayList<>();
		placed.getFeatures().map(Holder::value).forEach(f -> {
			if (f instanceof AbstractOreFeature ore && known.computeIfAbsent(ore, o -> !oreBlocks(o).isEmpty())) {
				ores.add(ore);
			}
		});
		return ores;
	}

	private static List<Block> oreBlocks(AbstractOreFeature feature) {
		return feature.targetStates().stream().map(t -> t.state().getBlock()).distinct().filter(OreReader::isOre).toList();
	}

	private double[] simulate(PlacedFeature placed, PlacementContext context) {
		double[] centers = new double[depth];
		RandomSource random = RandomSource.create(42L);
		int chunks = 0;
		int[] total = {0};
		while (chunks < CHUNKS && total[0] < ENOUGH) {
			chunks++;
			walk(placed.placement(), 0, context, random, new BlockPos(0, minY, 0), pos -> {
				total[0]++;
				int at = pos.getY() - minY;
				if (at >= 0 && at < depth) {
					centers[at]++;
				}
			});
		}
		double[] result = new double[depth];
		for (AbstractOreFeature feature : oresIn(placed)) {
			double[] shape = VeinShape.of(feature.size(), feature instanceof ScatteredOreFeature);
			for (int y = 0; y < depth; y++) {
				if (centers[y] > 0) {
					for (int d = 0; d < shape.length; d++) {
						int at = y + d - VeinShape.SPREAD;
						if (at >= 0 && at < depth) {
							result[at] += centers[y] / chunks * shape[d];
						}
					}
				}
			}
		}
		return result;
	}

	private void walk(List<PlacementModifier> modifiers, int index, PlacementContext context, RandomSource random, BlockPos pos, Consumer<BlockPos> output) {
		if (index == modifiers.size()) {
			output.accept(pos);
			return;
		}
		PlacementModifier modifier = modifiers.get(index);
		if (modifier instanceof RepeatingPlacement || modifier instanceof RarityFilter || modifier instanceof RandomChancePlacement
				|| modifier instanceof HeightRangePlacement || modifier instanceof OffsetPlacement) {
			modifier.modify(context, random, pos, next -> walk(modifiers, index + 1, context, random, next, output));
		} else if (modifier instanceof HeightmapPlacement) {
			walk(modifiers, index + 1, context, random, pos.atY(seaLevel + 1), output); // theo mặt đất: lấy ngang mực nước biển
		} else {
			walk(modifiers, index + 1, context, random, pos, output); // bước lọc theo quần xã, địa hình: coi như qua
		}
	}
}
