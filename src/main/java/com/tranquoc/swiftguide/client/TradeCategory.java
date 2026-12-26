package com.tranquoc.swiftguide.client;

import com.tranquoc.swiftguide.client.Pages.Trades;
import com.tranquoc.swiftguide.data.GuideData;
import com.tranquoc.swiftguide.data.GuideData.Trade;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.drawable.IDrawable;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.recipe.category.AbstractRecipeCategory;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Items;

final class TradeCategory extends AbstractRecipeCategory<Trades> {
	static final int PER_PAGE = 5;
	private static final int ROWS_X = 60;
	private static final int ROWS_Y = 22;

	private final IDrawable arrow;

	TradeCategory(IGuiHelper gui) {
		super(Pages.TRADES, Draw.tr("category.trades"), gui.createDrawableItemLike(Items.EMERALD), Draw.WIDTH, ROWS_Y + PER_PAGE * Draw.CELL_HEIGHT);
		this.arrow = gui.getRecipeArrow();
	}

	@Override
	public void setRecipe(IRecipeLayoutBuilder builder, Trades page, IFocusGroup focuses) {
		GuideData.Trades set = page.set();
		if (!set.stations().isEmpty()) {
			// Khối làm việc: tra khối này là ra nghề.
			builder.addSlot(RecipeIngredientRole.CRAFTING_STATION, 18, 103).setStandardSlotBackground().addItemStacks(set.stations())
					.addRichTooltipCallback((view, tooltip) -> tooltip.add(Draw.tr("trade.station").copy().withStyle(ChatFormatting.GRAY)));
		}
		for (int i = 0; i < page.trades().size(); i++) {
			Trade trade = page.trades().get(i);
			int y = ROWS_Y + i * Draw.CELL_HEIGHT + 1;
			builder.addInputSlot(ROWS_X + 1, y).setStandardSlotBackground().add(trade.cost()).addRichTooltipCallback((view, tooltip) -> {
				if (trade.costMax() > trade.cost().getCount()) {
					tooltip.add(Draw.tr("trade.price", Draw.range(trade.cost().getCount(), trade.costMax())).copy().withStyle(ChatFormatting.GRAY));
				}
			});
			if (!trade.second().isEmpty()) {
				builder.addInputSlot(ROWS_X + 21, y).setStandardSlotBackground().add(trade.second());
			}
			builder.addOutputSlot(ROWS_X + 73, y).setStandardSlotBackground().add(trade.result()).addRichTooltipCallback((view, tooltip) -> tooltip(tooltip, trade));
		}
	}

	private static void tooltip(ITooltipBuilder tooltip, Trade trade) {
		tooltip.add(Draw.tr("trade.uses", trade.maxUses()).copy().withStyle(ChatFormatting.GRAY));
		Draw.notes(tooltip, trade.notes());
	}

	@Override
	public void draw(Trades page, IRecipeSlotsView slots, GuiGraphicsExtractor graphics, double mouseX, double mouseY) {
		GuideData.Trades set = page.set();
		Component title = set.level() == 0 ? set.name() : set.name().copy().append(" · ").append(Component.translatable("merchant.level." + set.level()));
		Draw.line(graphics, title, 0, 0, Draw.WIDTH - 22, Draw.TEXT);
		Draw.right(graphics, page.part().suffix(), 0);
		Draw.line(graphics, Draw.tr("trade.pick", set.pick(), set.trades().size()), 0, 10, Draw.WIDTH, Draw.FAINT);
		if (set.level() == 0) {
			EntityView.draw(graphics, "wandering_trader", EntityTypes.WANDERING_TRADER, e -> {}, 0, 24, 52, 76, mouseX, mouseY);
		} else {
			EntityView.draw(graphics, set.id() + "/" + set.level(), EntityTypes.VILLAGER, e -> dress(e, set), 0, 24, 52, 76, mouseX, mouseY);
		}
		for (int i = 0; i < page.trades().size(); i++) {
			int y = ROWS_Y + i * Draw.CELL_HEIGHT;
			arrow.draw(graphics, ROWS_X + 44, y + 1);
			if (Draw.hasCondition(page.trades().get(i).notes())) {
				graphics.text(Draw.font(), "*", ROWS_X + 94, y + 5, Draw.TEXT, false);
			}
		}
	}

	private static void dress(LivingEntity entity, GuideData.Trades set) {
		if (entity instanceof Villager villager) {
			BuiltInRegistries.VILLAGER_PROFESSION.get(set.id()).ifPresent(p -> villager.setVillagerData(villager.getVillagerData().withProfession(p).withLevel(set.level())));
		}
	}

	@Override
	public Identifier getIdentifier(Trades page) {
		return Pages.id(page);
	}
}
