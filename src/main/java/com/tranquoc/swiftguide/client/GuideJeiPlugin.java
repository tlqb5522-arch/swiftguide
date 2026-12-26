package com.tranquoc.swiftguide.client;

import com.tranquoc.swiftguide.SwiftGuide;
import com.tranquoc.swiftguide.data.GuideData;
import java.util.List;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IRecipeManager;
import mezz.jei.api.recipe.types.IRecipeType;
import mezz.jei.api.registration.IRecipeCategoryRegistration;
import mezz.jei.api.registration.IRecipeRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.Nullable;

// Dữ liệu từ máy chủ có thể tới trước hoặc sau khi JEI dựng xong, và tới lại sau /reload: cả ba trường hợp đều xử lý.
public class GuideJeiPlugin implements IModPlugin {
	private static @Nullable IJeiRuntime runtime;
	private static @Nullable GuideData source;
	private static @Nullable Pages shown;

	@Override
	public Identifier getPluginUid() {
		return SwiftGuide.id("jei");
	}

	@Override
	public void registerCategories(IRecipeCategoryRegistration registration) {
		IGuiHelper gui = registration.getJeiHelpers().getGuiHelper();
		registration.addRecipeCategories(new OreCategory(gui), new MobCategory(gui), new LootCategory(gui), new BlockCategory(gui), new TradeCategory(gui), new EnchantmentCategory(gui));
	}

	@Override
	public void registerRecipes(IRecipeRegistration registration) {
		registration.addRecipes(EnchantmentCategory.TYPE, EnchantmentCategory.pages());
		GuideData data = SwiftGuideClient.data();
		source = data;
		shown = data == null ? null : Pages.of(data);
		if (shown != null) {
			registration.addRecipes(Pages.ORES, shown.ores());
			registration.addRecipes(Pages.MOBS, shown.mobs());
			registration.addRecipes(Pages.LOOT, shown.loot());
			registration.addRecipes(Pages.BLOCKS, shown.blocks());
			registration.addRecipes(Pages.TRADES, shown.trades());
		}
	}

	@Override
	public void onRuntimeAvailable(IJeiRuntime available) {
		runtime = available;
		SwiftGuideClient.onData(() -> Minecraft.getInstance().execute(GuideJeiPlugin::refresh));
		refresh();
	}

	@Override
	public void onRuntimeUnavailable() {
		runtime = null;
		SwiftGuideClient.onData(null);
	}

	private static void refresh() {
		GuideData data = SwiftGuideClient.data();
		if (runtime == null || data == null || data == source) {
			return;
		}
		IRecipeManager manager = runtime.getRecipeManager();
		Pages old = shown;
		Pages fresh = Pages.of(data);
		replace(manager, Pages.ORES, old == null ? List.of() : old.ores(), fresh.ores());
		replace(manager, Pages.MOBS, old == null ? List.of() : old.mobs(), fresh.mobs());
		replace(manager, Pages.LOOT, old == null ? List.of() : old.loot(), fresh.loot());
		replace(manager, Pages.BLOCKS, old == null ? List.of() : old.blocks(), fresh.blocks());
		replace(manager, Pages.TRADES, old == null ? List.of() : old.trades(), fresh.trades());
		source = data;
		shown = fresh;
	}

	private static <T> void replace(IRecipeManager manager, IRecipeType<T> type, List<T> old, List<T> fresh) {
		if (!old.isEmpty()) {
			manager.hideRecipes(type, old);
		}
		if (!fresh.isEmpty()) {
			manager.addRecipes(type, fresh);
		}
	}
}
