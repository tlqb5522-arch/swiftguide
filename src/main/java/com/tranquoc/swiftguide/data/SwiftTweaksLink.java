package com.tranquoc.swiftguide.data;

import com.tranquoc.swiftguide.SwiftGuide;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

// Swift Tweaks (không bắt buộc) đổi đồ rơi ngay lúc rơi chứ không sửa bảng loot: quái rơi đủ mọi món, Quặng vàng Nether rơi Vàng thô.
// Hỏi thẳng mod đó để sổ ghi đúng thứ sẽ rơi, theo mục đang bật hay tắt.
final class SwiftTweaksLink {
	private static final @Nullable MethodHandle MOB_CHANCE = find("mobDropChance", MethodType.methodType(float.class, EntityType.class, float.class));
	private static final @Nullable MethodHandle RAW_GOLD = find("rawNetherGold", MethodType.methodType(int.class, int.class));

	private SwiftTweaksLink() {}

	private static @Nullable MethodHandle find(String name, MethodType type) {
		if (!FabricLoader.getInstance().isModLoaded("swifttweaks")) {
			return null;
		}
		try {
			return MethodHandles.publicLookup().findStatic(Class.forName("com.tranquoc.swifttweaks.Drops"), name, type);
		} catch (ReflectiveOperationException e) {
			SwiftGuide.LOGGER.info("This Swift Tweaks is too old to tell its drops ({})", name);
			return null;
		}
	}

	static List<Drop> mob(EntityType<?> type, List<Drop> drops) {
		if (MOB_CHANCE == null) {
			return drops;
		}
		List<Drop> real = new ArrayList<>();
		for (Drop drop : drops) {
			real.add(new Drop(drop.item(), drop.min(), drop.max(), ask(type, drop.chance()), drop.notes()));
		}
		return real;
	}

	static Drop netherGold(Drop drop) {
		if (!drop.item().is(Items.GOLD_NUGGET)) {
			return drop;
		}
		int min = raw(drop.min());
		return min == 0 ? drop : new Drop(new ItemStack(Items.RAW_GOLD), min, raw(drop.max()), drop.chance(), drop.notes());
	}

	private static float ask(EntityType<?> type, float chance) {
		try {
			return (float) MOB_CHANCE.invoke(type, chance);
		} catch (Throwable e) {
			return chance;
		}
	}

	private static int raw(int nuggets) {
		try {
			return RAW_GOLD == null ? 0 : (int) RAW_GOLD.invoke(nuggets);
		} catch (Throwable e) {
			return 0;
		}
	}
}
