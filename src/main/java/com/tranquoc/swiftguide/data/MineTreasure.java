package com.tranquoc.swiftguide.data;

import java.util.Map;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jspecify.annotations.Nullable;

// Mod Mine Treasure: đào khối có tỉ lệ trúng rương kho báu. Tỉ lệ nằm trong bảng điểm, đổi theo cài đặt "tần suất" của mod.
final class MineTreasure {
	// Mức "standard" của mod, dùng khi thế giới mới chưa kịp ghi điểm.
	private static final Map<String, Integer> STANDARD = Map.of("common", 10000, "rare", 2500, "epic", 320, "legendary", 160, "mythical", 40);

	private MineTreasure() {}

	// Thay cho hàng chục "đầu người chơi" vô hình (mỗi quần xã một cái): một rương ghi hạng kho báu.
	static @Nullable ItemStack label(String table) {
		String tier = table.startsWith("mt:technical/tier/") ? table.substring("mt:technical/tier/".length()) : table.equals("mt:technical/mythical/roll") ? "mythical" : null;
		if (tier == null) {
			return null;
		}
		ItemStack stack = new ItemStack(Items.CHEST);
		stack.set(DataComponents.CUSTOM_NAME, Component.translatableWithFallback("swiftguide.treasure." + tier, "Mine Treasure: " + tier).withStyle(s -> s.withItalic(false)));
		return stack;
	}

	static @Nullable Integer score(String objective, Map<String, Integer> values) {
		if (objective.equals("mt.constant")) {
			return 0; // các công tắc "#disable_..." chưa đặt nghĩa là không tắt
		}
		if (!objective.startsWith("mt.") || !objective.endsWith("_chance")) {
			return null;
		}
		String tier = objective.substring(3, objective.length() - "_chance".length());
		Integer set = values.get("#chance_" + tier + " mt.var");
		return set != null ? set : STANDARD.get(tier);
	}
}
