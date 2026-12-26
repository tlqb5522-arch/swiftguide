package com.tranquoc.swiftguide.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.JsonOps;
import com.tranquoc.swiftguide.SwiftGuide;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IntSummaryStatistics;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.fabricmc.fabric.api.loot.v3.FabricLootTableBuilder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntries;
import net.minecraft.world.level.storage.loot.functions.LootItemFunctions;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.providers.number.ints.ContextIntProviders;
import org.jspecify.annotations.Nullable;

// Đọc bảng loot đã nạp (của game, của mod, của gói dữ liệu, kể cả phần mod khác thêm vào) và tính xác suất đúng công thức,
// không phải quay thử. Bảng được đổi sang JSON trước nên không phụ thuộc lớp bên trong của từng phiên bản.
public final class LootReader {
	private static final int MAX_DEPTH = 8;

	private final HolderLookup.Provider registries;
	private final DynamicOps<JsonElement> ops;
	private final Map<Identifier, JsonObject> tables = new HashMap<>();

	private final ResourceManager resources;

	private final Scores scores;

	public LootReader(HolderLookup.Provider registries, ResourceManager resources, Scores scores) {
		this.registries = registries;
		this.resources = resources;
		this.scores = scores;
		this.ops = registries.createSerializationContext(JsonOps.INSTANCE);
	}

	// Một món đang tính dở.
	private static final class Raw {
		ItemStack stack;
		double chance = 1.0;
		int min = 1;
		int max = 1;
		final Set<Component> notes = new LinkedHashSet<>();

		Raw(ItemStack stack) {
			this.stack = stack;
		}

		Raw copy() {
			Raw raw = new Raw(stack.copy());
			raw.chance = chance;
			raw.min = min;
			raw.max = max;
			raw.notes.addAll(notes);
			return raw;
		}
	}

	// eligible: xác suất mục này được góp mặt khi rút thăm (điều kiện may rủi của riêng nó).
	private record Choice(double weight, double eligible, List<Raw> drops) {
		Choice(double weight, List<Raw> drops) {
			this(weight, 1.0, drops);
		}
	}

	private record Condition(double chance, List<Component> notes) {
		static final Condition NONE = new Condition(1.0, List.of());
	}

	private static final Condition NEVER = new Condition(0.0, List.of());
	private static final Set<String> COMPOUND = Set.of("all_of", "any_of", "inverted");

	public record Range(double min, double max) {}

	public <T> JsonElement encode(Codec<T> codec, T value) {
		return codec.encodeStart(ops, value).getOrThrow();
	}

	public DynamicOps<JsonElement> ops() {
		return ops;
	}

	public @Nullable JsonObject table(Identifier id) {
		return tables.computeIfAbsent(id, key -> {
			var holder = registries.lookupOrThrow(Registries.LOOT_TABLE).get(ResourceKey.create(Registries.LOOT_TABLE, key));
			try {
				return holder.isEmpty() ? new JsonObject() : encode(LootTable.DIRECT_CODEC, holder.get().value()).getAsJsonObject();
			} catch (RuntimeException e) {
				// Mod thêm mã riêng không đổi ngược ra JSON được: gỡ từng phần, phần nào không gỡ nổi thì bỏ.
				JsonObject partial = pieceByPiece(holder.get().value());
				SwiftGuide.LOGGER.info("Read {} piece by piece: {}", key, partial == null ? "failed, using its data file" : "ok");
				return partial == null ? file(key) : partial;
			}
		});
	}

	private @Nullable JsonObject pieceByPiece(LootTable table) {
		try {
			JsonArray pools = new JsonArray();
			FabricLootTableBuilder.copyOf(table).modifyPools(builder -> pool(builder.build(), pools));
			JsonObject json = new JsonObject();
			json.add("pools", pools);
			return json;
		} catch (RuntimeException e) {
			return null;
		}
	}

	private void pool(LootPool pool, JsonArray out) {
		var whole = LootPool.CODEC.encodeStart(ops, pool).result();
		if (whole.isPresent()) {
			out.add(whole.get());
			return;
		}
		JsonObject json = new JsonObject();
		if (pool.condition.isPresent()) {
			var condition = LootItemCondition.CODEC.encodeStart(ops, pool.condition.get()).result();
			if (condition.isPresent()) {
				json.add("condition", condition.get());
			} else if (!passes(pool.condition.get().value())) {
				return; // mod tắt hẳn phần này của game (điều kiện luôn sai)
			}
		}
		pool.modifier.flatMap(m -> LootItemFunctions.CODEC.encodeStart(ops, m).result()).ifPresent(m -> json.add("modifier", m));
		json.add("rolls", ContextIntProviders.CODEC.encodeStart(ops, pool.rolls).getOrThrow());
		JsonArray entries = new JsonArray();
		pool.entries.forEach(entry -> LootPoolEntries.CODEC.encodeStart(ops, entry).ifSuccess(entries::add));
		json.add("entries", entries);
		out.add(json);
	}

	// Điều kiện lạ: thử hỏi thẳng nó mà không đưa bối cảnh. Loại luôn đúng/luôn sai trả lời được; loại khác thì coi như đúng.
	private static boolean passes(LootItemCondition condition) {
		try {
			return condition.test(null);
		} catch (RuntimeException e) {
			return true;
		}
	}

	private JsonObject file(Identifier table) {
		var resource = resources.getResource(table.withPath(path -> "loot_table/" + path + ".json"));
		if (resource.isEmpty()) {
			return new JsonObject();
		}
		try (Reader reader = resource.get().openAsReader()) {
			return JsonParser.parseReader(reader).getAsJsonObject();
		} catch (IOException | RuntimeException e) {
			SwiftGuide.LOGGER.warn("Skipping loot table {}: {}", table, e.getMessage());
			return new JsonObject();
		}
	}

	public List<Drop> read(Identifier table) {
		return finish(readTable(table(table), 0));
	}

	// Gộp món trùng (cùng vật phẩm, cùng ghi chú), sắp từ dễ tới hiếm.
	private static List<Drop> finish(List<Raw> raws) {
		Map<Object, Raw> merged = new LinkedHashMap<>();
		for (Raw raw : raws) {
			if (raw.stack.isEmpty() || raw.chance <= 0.0 || raw.max < 1) {
				continue;
			}
			merged.merge(List.of(ItemStack.hashItemAndComponents(raw.stack), raw.stack.getItem(), List.copyOf(raw.notes)), raw, (a, b) -> {
				Raw sum = a.copy();
				sum.chance = 1.0 - (1.0 - a.chance) * (1.0 - b.chance);
				sum.min = Math.min(a.min, b.min);
				sum.max = Math.max(a.max, b.max);
				return sum;
			});
		}
		return mergeAges(merged.values()).stream()
				.sorted(Comparator.comparingDouble((Raw r) -> -r.chance))
				.map(r -> new Drop(r.stack.copyWithCount(1), Math.max(1, r.min), r.max, (float) Math.min(1.0, r.chance), List.copyOf(r.notes)))
				.toList();
	}

	// Cây trồng hay khai riêng từng mức lớn (0, 1, 2... mỗi mức một hạt): gộp thành "mức 0–6".
	private static List<Raw> mergeAges(Collection<Raw> raws) {
		Map<Object, List<Raw>> groups = new LinkedHashMap<>();
		List<Raw> result = new ArrayList<>();
		for (Raw raw : raws) {
			List<Component> others = raw.notes.stream().filter(n -> age(n) < 0).toList();
			if (others.size() + 1 == raw.notes.size()) {
				groups.computeIfAbsent(List.of(raw.stack.getItem(), raw.min, raw.max, Math.round(raw.chance * 1.0E5), others), k -> new ArrayList<>()).add(raw);
			} else {
				result.add(raw);
			}
		}
		for (List<Raw> group : groups.values()) {
			Raw first = group.getFirst();
			if (group.size() > 1) {
				IntSummaryStatistics ages = group.stream().flatMap(r -> r.notes.stream()).mapToInt(LootReader::age).filter(a -> a >= 0).summaryStatistics();
				first.notes.removeIf(n -> age(n) >= 0);
				first.notes.add(Notes.of("grown", ages.getMin() + "–" + ages.getMax()));
			}
			result.add(first);
		}
		return result;
	}

	private static int age(Component note) {
		return note.getContents() instanceof TranslatableContents t && t.getKey().equals("swiftguide.note.grown") && t.getArgs()[0] instanceof String s && s.matches("\\d+")
				? Integer.parseInt(s) : -1;
	}

	private List<Raw> readTable(@Nullable JsonObject table, int depth) {
		List<Raw> all = new ArrayList<>();
		if (table == null || depth > MAX_DEPTH) {
			return all;
		}
		for (JsonElement element : array(table.get("pools"))) {
			JsonObject pool = element.getAsJsonObject();
			Condition condition = condition(first(pool, "condition", "conditions"));
			List<Choice> choices = new ArrayList<>();
			for (JsonElement entry : array(pool.get("entries"))) {
				choices.addAll(expand(entry.getAsJsonObject(), depth));
			}
			// Mục chỉ có khi đủ điều kiện (theo loại quái, quần xã...) thì không chiếm phần của các mục khác.
			double always = choices.stream().filter(c -> !conditional(c)).mapToDouble(c -> c.weight * c.eligible).sum();
			Range rolls = pool.has("rolls") ? range(pool.get("rolls")) : new Range(1, 1);
			for (Choice choice : choices) {
				double others = conditional(choice) ? always : always - choice.weight * choice.eligible;
				double pick = choice.weight <= 0.0 ? 0.0 : choice.eligible * choice.weight / (choice.weight + others);
				for (Raw raw : choice.drops) {
					raw.chance = condition.chance * atLeastOnce(pick * raw.chance, rolls);
					raw.notes.addAll(condition.notes);
					modify(raw, first(pool, "modifier", "functions"));
					modify(raw, first(table, "modifier", "functions"));
					all.add(raw);
				}
			}
		}
		return all;
	}

	private static boolean conditional(Choice choice) {
		return !choice.drops.isEmpty() && choice.drops.stream().allMatch(r -> r.notes.stream().anyMatch(n -> !isHint(n)));
	}

	// Ghi chú chỉ nói thêm (Looting, phù phép...), không phải điều kiện.
	private static boolean isHint(Component note) {
		return note.getContents() instanceof TranslatableContents t && t.getKey().startsWith("swiftguide.note.hint.");
	}

	private static double atLeastOnce(double each, Range rolls) {
		int lo = Math.max(0, (int) Math.round(rolls.min));
		int hi = Math.max(lo, (int) Math.round(rolls.max));
		if (lo == 1 && hi == 1) {
			return each;
		}
		double sum = 0.0;
		for (int n = lo; n <= hi; n++) {
			sum += 1.0 - Math.pow(1.0 - each, n);
		}
		return sum / (hi - lo + 1);
	}

	private List<Choice> expand(JsonObject entry, int depth) {
		String type = Notes.path(string(entry, "type", ""));
		double weight = entry.has("weight") ? entry.get("weight").getAsDouble() : 1.0;
		Condition condition = condition(first(entry, "condition", "conditions"));
		List<Choice> choices = new ArrayList<>();
		switch (type) {
			case "item" -> choices.add(new Choice(weight, List.of(new Raw(new ItemStack(item(string(entry, "name", "minecraft:air")))))));
			case "tag" -> {
				JsonElement items = first(entry, "items", "name");
				List<Raw> all = itemsOf(items).stream().map(i -> new Raw(new ItemStack(i))).toList();
				if (entry.has("expand") && entry.get("expand").getAsBoolean()) {
					all.forEach(raw -> choices.add(new Choice(weight, List.of(raw))));
				} else {
					choices.add(new Choice(weight, all));
				}
			}
			case "loot_table" -> {
				JsonElement value = entry.get("value");
				ItemStack treasure = value.isJsonPrimitive() ? MineTreasure.label(value.getAsString()) : null;
				if (treasure != null) {
					choices.add(new Choice(weight, List.of(new Raw(treasure))));
					break;
				}
				JsonObject nested = value.isJsonObject() ? value.getAsJsonObject() : table(Identifier.parse(value.getAsString()));
				choices.add(new Choice(weight, readTable(nested, depth + 1)));
			}
			case "alternatives" -> {
				List<Raw> all = new ArrayList<>();
				double left = 1.0; // phần còn lại cho các nhánh sau
				double max = 1.0;
				for (JsonElement child : array(entry.get("children"))) {
					Condition own = condition(first(child.getAsJsonObject(), "condition", "conditions"));
					for (Choice choice : expand(child.getAsJsonObject(), depth)) {
						max = Math.max(max, choice.weight);
						for (Raw raw : choice.drops) {
							raw.chance *= left * choice.eligible;
							all.add(raw);
						}
					}
					if (own.notes.isEmpty()) {
						left *= 1.0 - own.chance;
					}
				}
				choices.add(new Choice(max, all));
			}
			case "group", "sequence" -> {
				List<Raw> all = new ArrayList<>();
				double max = 1.0;
				for (JsonElement child : array(entry.get("children"))) {
					for (Choice choice : expand(child.getAsJsonObject(), depth)) {
						max = Math.max(max, choice.weight);
						choice.drops.forEach(raw -> raw.chance *= choice.eligible);
						all.addAll(choice.drops);
					}
				}
				choices.add(new Choice(max, all));
			}
			default -> choices.add(new Choice(weight, List.of())); // empty, dynamic, slots
		}
		for (Choice choice : choices) {
			for (Raw raw : choice.drops) {
				raw.notes.addAll(condition.notes);
				modify(raw, first(entry, "modifier", "functions"));
			}
		}
		return choices.stream().map(c -> new Choice(c.weight, condition.chance, c.drops)).toList();
	}

	// ---- Hàm chỉnh vật phẩm ----

	private void modify(Raw raw, @Nullable JsonElement modifier) {
		if (modifier == null) {
			return;
		}
		if (modifier.isJsonArray()) {
			modifier.getAsJsonArray().forEach(m -> modify(raw, m));
			return;
		}
		if (modifier.isJsonPrimitive()) {
			modify(raw, reference(Registries.ITEM_MODIFIER, LootItemFunctions.DIRECT_CODEC, modifier.getAsString()));
			return;
		}
		JsonObject json = modifier.getAsJsonObject();
		Condition condition = condition(first(json, "condition", "conditions"));
		boolean sometimes = !condition.notes.isEmpty() || condition.chance < 1.0;
		switch (Notes.path(string(json, "type", string(json, "function", "")))) {
			case "set_count" -> {
				Range count = range(json.get("count"));
				boolean add = json.has("add") && json.get("add").getAsBoolean();
				int lo = (int) Math.round(count.min) + (add ? raw.min : 0);
				int hi = (int) Math.round(count.max) + (add ? raw.max : 0);
				if (sometimes) {
					raw.min = Math.max(1, Math.min(raw.min, lo));
					raw.max = Math.max(raw.max, hi);
				} else {
					// Khoảng 0–2 nghĩa là một phần ba số lần không có gì: tính vào xác suất, còn lại là 1–2.
					raw.chance *= zeroFree(json.get("count"), lo, hi);
					raw.min = Math.max(1, lo);
					raw.max = hi;
				}
			}
			case "limit_count" -> {
				Range limit = limit(json.get("limit"));
				raw.min = (int) Math.clamp(raw.min, Math.min(limit.min, limit.max), limit.max);
				raw.max = (int) Math.clamp(raw.max, Math.min(limit.min, limit.max), limit.max);
			}
			case "apply_bonus" -> {
				if (Notes.path(string(json, "formula", "")).equals("binomial_with_bonus_count") && json.has("parameters")) {
					raw.max += json.getAsJsonObject("parameters").get("extra").getAsInt();
				}
				raw.notes.add(Notes.of("hint.fortune"));
			}
			case "enchanted_count_increase" -> raw.notes.add(Notes.of("hint.looting_count"));
			case "furnace_smelt" -> raw.notes.add(Notes.of("hint.cooked"));
			case "set_item" -> raw.stack = raw.stack.transmuteCopy(item(string(json, "item", "minecraft:air")));
			case "set_components" -> DataComponentPatch.CODEC.parse(ops, json.get("components")).ifSuccess(raw.stack::applyComponents);
			case "set_potion" -> Potion.CODEC.parse(ops, json.get("id")).ifSuccess(p -> raw.stack.set(DataComponents.POTION_CONTENTS, new PotionContents(p)));
			case "set_name" -> {
				if (json.has("name")) {
					boolean itemName = string(json, "target", "custom_name").equals("item_name");
					ComponentSerialization.CODEC.parse(ops, json.get("name")).ifSuccess(n -> raw.stack.set(itemName ? DataComponents.ITEM_NAME : DataComponents.CUSTOM_NAME, n));
				}
			}
			case "exploration_map" -> raw.stack = raw.stack.transmuteCopy(Items.FILLED_MAP);
			case "enchant_randomly", "enchant_with_levels", "set_enchantments" -> {
				if (raw.stack.is(Items.BOOK)) {
					raw.stack = raw.stack.transmuteCopy(Items.ENCHANTED_BOOK);
				}
				raw.stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true);
				raw.notes.add(Notes.of("hint.enchanted"));
			}
			case "set_damage" -> raw.notes.add(Notes.of("hint.worn"));
			case "sequence" -> modify(raw, first(json, "functions", "modifiers"));
			default -> {}
		}
	}

	// Dùng cho món dân làng bán ra.
	public ItemStack modified(ItemStack stack, @Nullable JsonElement modifier, List<Component> notes) {
		Raw raw = new Raw(stack);
		modify(raw, modifier);
		notes.addAll(raw.notes);
		return raw.stack;
	}

	public List<Component> conditionNotes(@Nullable JsonElement json) {
		return condition(json).notes;
	}

	private double zeroFree(JsonElement count, int lo, int hi) {
		if (hi < 1) {
			return 0.0;
		}
		if (count.isJsonObject() && Notes.path(string(count.getAsJsonObject(), "type", "")).equals("binomial")) {
			return 1.0 - Math.pow(1.0 - range(count.getAsJsonObject().get("p")).max, range(count.getAsJsonObject().get("n")).max);
		}
		return lo >= 1 ? 1.0 : (double) hi / (hi - lo + 1);
	}

	// ---- Điều kiện ----

	private Condition condition(@Nullable JsonElement json) {
		if (json == null) {
			return Condition.NONE;
		}
		if (json.isJsonArray()) {
			return allOf(json.getAsJsonArray());
		}
		if (json.isJsonPrimitive()) {
			String id = json.getAsString();
			if (id.contains("silk_touch")) {
				return new Condition(1.0, List.of(Notes.of(id.contains("shears") ? "silk_or_shears" : "silk_touch")));
			}
			return condition(reference(Registries.PREDICATE, LootItemCondition.DIRECT_CODEC, id));
		}
		JsonObject o = json.getAsJsonObject();
		String type = Notes.path(string(o, "type", string(o, "condition", "")));
		Condition scored = scored(o, type);
		if (scored != null) {
			return scored;
		}
		if (type.equals("entity_scores") || !COMPOUND.contains(type) && o.toString().contains("\"score\"")) {
			return NEVER; // phụ thuộc bảng điểm riêng của gói dữ liệu: không biết được tỉ lệ
		}
		return switch (type) {
			case "", "survives_explosion" -> Condition.NONE;
			case "random_chance" -> new Condition(clamp(middle(o.get("chance"))), List.of());
			case "random_chance_with_enchanted_bonus" -> new Condition(clamp(o.get("unenchanted_chance").getAsDouble()), List.of(Notes.of("hint.looting_chance")));
			case "table_bonus" -> new Condition(clamp(array(o.get("chances")).get(0).getAsDouble()), List.of(Notes.of("hint.fortune_chance")));
			case "killed_by_player" -> note("by_player");
			case "all_of" -> allOf(array(o.get("terms")));
			case "any_of" -> {
				List<Component> options = new ArrayList<>();
				for (JsonElement term : array(o.get("terms"))) {
					Condition c = condition(term);
					if (c.notes.isEmpty() && c.chance >= 1.0) {
						yield Condition.NONE;
					}
					if (!c.notes.isEmpty() && c.chance > 0.0) {
						options.add(Notes.join("and", c.notes));
					}
				}
				if (options.stream().anyMatch(a -> options.contains(Notes.join("and", List.of(Notes.of("not", a)))))) {
					yield Condition.NONE; // "có Silk Touch hoặc không có Silk Touch"
				}
				yield new Condition(1.0, options.isEmpty() ? List.<Component>of() : List.of(Notes.join("or", options)));
			}
			case "inverted" -> {
				Condition c = condition(o.get("term"));
				yield c.notes.isEmpty() ? new Condition(1.0 - c.chance, List.of()) : new Condition(1.0, List.of(Notes.of("not", Notes.join("and", c.notes))));
			}
			case "entity_properties" -> new Condition(1.0, o.has("predicate") ? Notes.entityPredicate(string(o, "entity", "this"), o.getAsJsonObject("predicate")) : List.of());
			case "damage_source_properties" -> damage(o.getAsJsonObject("predicate"));
			case "can_item_perform_ability" -> tool(o);
			case "match_tool" -> tool(o.has("predicate") ? o.getAsJsonObject("predicate") : new JsonObject());
			case "match_block", "block_state_property" -> {
				JsonObject state = o.has("state") ? o.getAsJsonObject("state").deepCopy() : o.has("properties") ? o.getAsJsonObject("properties").deepCopy() : new JsonObject();
				if (text(state.has("half") ? state.get("half") : new JsonPrimitive("")).equals("upper")) {
					yield new Condition(0.0, List.of()); // cây hai khối: nửa trên là bản lặp của nửa dưới
				}
				state.remove("half");
				List<Component> notes = new ArrayList<>();
				state.entrySet().forEach(e -> notes.add(e.getKey().equals("age") ? Notes.of("grown", text(e.getValue())) : Notes.of("state", e.getKey(), text(e.getValue()))));
				yield new Condition(1.0, notes);
			}
			case "location_check" -> {
				JsonObject predicate = o.has("predicate") ? o.getAsJsonObject("predicate") : new JsonObject();
				yield predicate.has("biomes") ? new Condition(1.0, List.of(Notes.of("in_biome", Notes.biomes(predicate.get("biomes"))))) : Condition.NONE;
			}
			case "time_check" -> note("time");
			case "weather_check" -> note("weather");
			default -> new Condition(1.0, List.of(Notes.of("special", Component.literal(type.replace('_', ' ')))));
		};
	}

	// Điều kiện dựa trên bảng điểm: tính được nếu biết điểm.
	private @Nullable Condition scored(JsonObject o, String type) {
		if (!o.toString().contains("\"score\"")) {
			return null;
		}
		if (type.equals("random_chance")) {
			Double chance = number(o.get("chance"));
			return chance == null ? null : new Condition(clamp(chance), List.of());
		}
		if (type.equals("int_value_check")) {
			Double value = number(o.get("value"));
			if (value != null) {
				Range test = limit(o.get("test"));
				return value >= test.min && value <= test.max ? Condition.NONE : NEVER;
			}
		}
		return null;
	}

	private @Nullable Double number(@Nullable JsonElement json) {
		if (json == null) {
			return null;
		}
		if (json.isJsonPrimitive()) {
			return json.getAsJsonPrimitive().isNumber() ? json.getAsDouble() : null;
		}
		if (!json.isJsonObject()) {
			return null;
		}
		JsonObject o = json.getAsJsonObject();
		return switch (Notes.path(string(o, "type", ""))) {
			case "constant" -> number(o.get("value"));
			case "from_int", "from_float" -> number(o.get("input"));
			case "mul", "product" -> {
				double product = 1.0;
				for (JsonElement input : array(o.get("inputs"))) {
					Double value = number(input);
					if (value == null) {
						yield null;
					}
					product *= value;
				}
				yield product;
			}
			case "score" -> {
				JsonElement target = o.get("target");
				String holder = target.isJsonObject() ? string(target.getAsJsonObject(), "name", "") : target.getAsString();
				Integer score = scores.get(holder, string(o, "score", ""));
				yield score == null ? null : (double) score;
			}
			default -> null;
		};
	}

	private Condition allOf(List<JsonElement> terms) {
		double chance = 1.0;
		List<Component> notes = new ArrayList<>();
		for (JsonElement term : terms) {
			Condition c = condition(term);
			chance *= c.chance;
			notes.addAll(c.notes);
		}
		return new Condition(chance, notes);
	}

	private Condition allOf(JsonArray terms) {
		return allOf(terms.asList());
	}

	private static Condition note(String key) {
		return new Condition(1.0, List.of(Notes.of(key)));
	}

	private static Condition damage(@Nullable JsonObject predicate) {
		List<Component> notes = new ArrayList<>();
		if (predicate != null) {
			for (JsonElement tag : array(predicate.get("tags"))) {
				notes.add(Notes.of("damage", Component.literal(Notes.path(string(tag.getAsJsonObject(), "id", "")).replaceFirst("^is_", "").replace('_', ' '))));
			}
			for (String who : List.of("source_entity", "direct_entity")) {
				if (predicate.has(who)) {
					notes.addAll(Notes.entityPredicate(who, predicate.getAsJsonObject(who)));
				}
			}
		}
		return new Condition(1.0, notes);
	}

	private static Condition tool(JsonObject predicate) {
		if (predicate.toString().contains("silk_touch")) {
			return note("silk_touch");
		}
		if (predicate.toString().contains("shear")) {
			return new Condition(1.0, List.of(Notes.of("tool", Items.SHEARS.getDefaultInstance().getHoverName())));
		}
		return predicate.has("items") ? new Condition(1.0, List.of(Notes.of("tool", Notes.items(predicate.get("items"))))) : note("tool_special");
	}

	private <T> @Nullable JsonElement reference(ResourceKey<Registry<T>> registry, Codec<T> codec, String id) {
		return registries.lookup(registry).flatMap(r -> r.get(ResourceKey.create(registry, Identifier.parse(id)))).map(h -> encode(codec, h.value())).orElse(null);
	}

	// ---- Số ----

	// Nhỏ nhất và lớn nhất của một "nguồn số" (số cố định, khoảng, nhị thức, phép tính).
	public static Range range(@Nullable JsonElement json) {
		if (json == null) {
			return new Range(1, 1);
		}
		if (json.isJsonPrimitive()) {
			JsonPrimitive p = json.getAsJsonPrimitive();
			return p.isNumber() ? new Range(p.getAsDouble(), p.getAsDouble()) : new Range(1, 1);
		}
		if (json.isJsonArray()) {
			double min = Double.MAX_VALUE;
			double max = -Double.MAX_VALUE;
			for (JsonElement e : json.getAsJsonArray()) {
				Range r = range(e);
				min = Math.min(min, r.min);
				max = Math.max(max, r.max);
			}
			return max < min ? new Range(1, 1) : new Range(min, max);
		}
		JsonObject o = json.getAsJsonObject();
		return switch (Notes.path(string(o, "type", "constant"))) {
			case "binomial" -> new Range(0, range(o.get("n")).max);
			case "sum" -> {
				double min = 0;
				double max = 0;
				for (JsonElement e : array(o.get("inputs"))) {
					min += range(e).min;
					max += range(e).max;
				}
				yield new Range(min, max);
			}
			case "weighted_list" -> {
				JsonArray values = new JsonArray();
				array(o.get("distribution")).forEach(e -> values.add(e.isJsonObject() && e.getAsJsonObject().has("data") ? e.getAsJsonObject().get("data")
						: e.isJsonObject() && e.getAsJsonObject().has("value") ? e.getAsJsonObject().get("value") : e));
				yield range(values);
			}
			default -> {
				if (o.has("min") && o.has("max")) {
					yield new Range(range(o.get("min")).min, range(o.get("max")).max);
				}
				yield o.has("value") ? range(o.get("value")) : o.has("input") ? range(o.get("input")) : new Range(1, 1);
			}
		};
	}

	private static Range limit(@Nullable JsonElement json) {
		if (json != null && json.isJsonObject()) {
			JsonObject o = json.getAsJsonObject();
			return new Range(o.has("min") ? range(o.get("min")).min : 0, o.has("max") ? range(o.get("max")).max : 9999);
		}
		return range(json);
	}

	private static double middle(@Nullable JsonElement json) {
		Range r = range(json);
		return (r.min + r.max) / 2.0;
	}

	private static double clamp(double chance) {
		return Math.clamp(chance, 0.0, 1.0);
	}

	// ---- Tiện ích JSON ----

	static List<JsonElement> array(@Nullable JsonElement json) {
		return json == null ? List.of() : json.isJsonArray() ? json.getAsJsonArray().asList() : List.of(json);
	}

	static @Nullable JsonElement first(JsonObject json, String... keys) {
		for (String key : keys) {
			if (json.has(key)) {
				return json.get(key);
			}
		}
		return null;
	}

	static String string(JsonObject json, String key, String fallback) {
		return json.has(key) && json.get(key).isJsonPrimitive() ? json.get(key).getAsString() : fallback;
	}

	private static String text(JsonElement json) {
		return json.isJsonPrimitive() ? json.getAsString() : json.toString().replaceAll("[{}\"]", "");
	}

	private static Item item(String id) {
		return BuiltInRegistries.ITEM.getValue(Identifier.parse(id));
	}

	private List<Item> itemsOf(@Nullable JsonElement json) {
		Set<Item> items = new HashSet<>();
		for (JsonElement e : array(json)) {
			String id = e.getAsString();
			Identifier key = Identifier.parse(id.startsWith("#") ? id.substring(1) : id);
			var tag = BuiltInRegistries.ITEM.get(TagKey.create(Registries.ITEM, key));
			if (!id.startsWith("#") && BuiltInRegistries.ITEM.containsKey(key)) {
				items.add(BuiltInRegistries.ITEM.getValue(key));
			} else {
				tag.ifPresent(set -> set.forEach(h -> items.add(h.value())));
			}
		}
		return items.stream().sorted(Comparator.comparing(i -> BuiltInRegistries.ITEM.getKey(i).toString())).toList();
	}
}
