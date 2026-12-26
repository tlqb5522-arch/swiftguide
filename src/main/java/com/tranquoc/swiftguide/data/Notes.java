package com.tranquoc.swiftguide.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

// Diễn giải điều kiện trong bảng loot thành câu ngắn. Gửi dưới dạng khóa dịch nên máy chơi hiện đúng ngôn ngữ của mình.
final class Notes {
	private Notes() {}

	static MutableComponent of(String key, Object... args) {
		return Component.translatableWithFallback("swiftguide.note." + key, key.replace('_', ' '), args);
	}

	static Component join(String key, List<Component> parts) {
		MutableComponent all = Component.empty();
		for (int i = 0; i < parts.size(); i++) {
			if (i > 0) {
				all.append(of(key));
			}
			all.append(parts.get(i));
		}
		return all;
	}

	static String path(String id) {
		int colon = id.indexOf(':');
		return colon < 0 ? id : id.substring(colon + 1);
	}

	// Tên nhóm (tag): dùng bản dịch nếu có, không thì lấy phần cuối của tên nhóm.
	private static Component tag(String registry, String id) {
		String name = path(id);
		return Component.translatableWithFallback("tag." + registry + "." + id.substring(1).replace(':', '.').replace('/', '.'), name.substring(name.lastIndexOf('/') + 1).replace('_', ' '));
	}

	static Component entity(JsonElement value) {
		if (value.isJsonArray()) {
			return join("comma", value.getAsJsonArray().asList().stream().map(Notes::entity).toList());
		}
		String id = value.getAsString();
		if (id.startsWith("#")) {
			return tag("entity_type", id);
		}
		return Component.translatable(Util.makeDescriptionId("entity", Identifier.parse(id)));
	}

	static Component biomes(JsonElement value) {
		if (value.isJsonArray()) {
			List<Component> names = new ArrayList<>();
			JsonArray list = value.getAsJsonArray();
			for (int i = 0; i < Math.min(4, list.size()); i++) {
				names.add(biomes(list.get(i)));
			}
			if (list.size() > 4) {
				names.add(Component.literal("…"));
			}
			return join("comma", names);
		}
		String id = value.getAsString();
		return id.startsWith("#") ? tag("worldgen.biome", id) : Component.translatable(Util.makeDescriptionId("biome", Identifier.parse(id)));
	}

	static Component items(JsonElement value) {
		if (value.isJsonArray()) {
			return join("comma", value.getAsJsonArray().asList().stream().limit(4).map(Notes::items).toList());
		}
		String id = value.getAsString();
		return id.startsWith("#") ? tag("item", id) : BuiltInRegistries.ITEM.getValue(Identifier.parse(id)).getDefaultInstance().getHoverName();
	}

	// Điều kiện về một sinh vật: con quái ("this"), kẻ hạ nó ("attacker"), hay thứ trực tiếp gây sát thương.
	static List<Component> entityPredicate(String who, JsonObject predicate) {
		List<Component> notes = new ArrayList<>();
		String prefix = who.equals("this") ? "" : "killer.";
		for (var entry : predicate.entrySet()) {
			String key = path(entry.getKey());
			JsonElement value = entry.getValue();
			switch (key) {
				case "entity_type", "type" -> {
					if (!who.equals("this")) {
						notes.add(of("killer.type", entity(value)));
					} else {
						notes.add(of("is_type", entity(value)));
					}
				}
				case "flags" -> value.getAsJsonObject().entrySet().forEach(f -> notes.add(
						of((f.getValue().getAsBoolean() ? "" : "not_") + f.getKey())));
				case "vehicle" -> {
					JsonElement type = value.getAsJsonObject().has("minecraft:entity_type") ? value.getAsJsonObject().get("minecraft:entity_type") : value.getAsJsonObject().get("type");
					notes.add(type == null ? of("riding_any") : of("riding", entity(type)));
				}
				case "components" -> value.getAsJsonObject().entrySet().forEach(c -> {
					if (c.getValue().isJsonPrimitive()) {
						notes.add(of("variant", Component.literal(path(c.getValue().getAsString()).replace('_', ' '))));
					}
				});
				case "predicates" -> value.getAsJsonObject().entrySet().forEach(c -> notes.add(path(c.getKey()).equals("villager/variant")
						? of("villager_from", biomes(c.getValue())) : of("special", Component.literal(path(c.getKey()).replace('_', ' ')))));
				case "equipment" -> {
					JsonElement hand = value.getAsJsonObject().get("mainhand");
					if (value.toString().contains("smelts_loot")) {
						notes.add(of("fire_weapon"));
					} else if (hand != null && hand.isJsonObject() && hand.getAsJsonObject().has("items")) {
						notes.add(of(prefix + "holding", items(hand.getAsJsonObject().get("items"))));
					} else {
						notes.add(of(prefix + "equipment"));
					}
				}
				default -> {
					if (key.startsWith("type_specific/") && value.isJsonObject()) {
						value.getAsJsonObject().entrySet().forEach(f -> notes.add(specific(f.getKey(), f.getValue())));
					} else {
						notes.add(of("special", Component.literal(key)));
					}
				}
			}
		}
		return notes;
	}

	private static Component specific(String key, JsonElement value) {
		return switch (key) {
			case "sheared" -> of(value.getAsBoolean() ? "sheared" : "not_sheared");
			case "is_captain" -> of("captain");
			case "in_open_water" -> of("open_water");
			case "size" -> value.isJsonPrimitive() ? of("size", value.getAsString()) : of("size_big");
			default -> of("special", Component.literal(key + ": " + value));
		};
	}
}
