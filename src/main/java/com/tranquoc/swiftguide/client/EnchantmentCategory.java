package com.tranquoc.swiftguide.client;

import com.tranquoc.swiftguide.SwiftGuide;
import java.util.ArrayList;
import java.util.List;
import mezz.jei.api.gui.builder.IRecipeLayoutBuilder;
import mezz.jei.api.gui.builder.ITooltipBuilder;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.helpers.IGuiHelper;
import mezz.jei.api.recipe.IFocusGroup;
import mezz.jei.api.recipe.category.AbstractRecipeCategory;
import mezz.jei.api.recipe.types.IRecipeType;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.EnchantmentTags;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;

// Mỗi phù phép một trang: gắn được vào đâu, lấy từ đâu, xung khắc với gì. Máy chơi tự có đủ dữ liệu này.
final class EnchantmentCategory extends AbstractRecipeCategory<EnchantmentCategory.Page> {
	static final IRecipeType<Page> TYPE = IRecipeType.create(SwiftGuide.id("enchantments"), Page.class);
	private static final int TEXT_Y = 21;
	private static final int DESCRIPTION_LINES = 2;
	private static final int SOURCE_Y = TEXT_Y + DESCRIPTION_LINES * 10 + 2;
	private static final int CONFLICT_Y = SOURCE_Y + 11;
	private static final int ITEMS_Y = CONFLICT_Y + 12;
	private static final int COLUMNS = 9;
	private static final int SLOTS = COLUMNS * 3;

	record Page(Holder<Enchantment> enchantment, Identifier id, List<Item> items, List<Component> conflicts, List<Component> sources) {
		String key() {
			return Util.makeDescriptionId("enchantment", id) + ".desc";
		}
	}

	EnchantmentCategory(IGuiHelper gui) {
		super(TYPE, Draw.tr("category.enchantments"), gui.createDrawableItemLike(Items.ENCHANTED_BOOK), Draw.WIDTH, ITEMS_Y + 3 * 18);
	}

	static List<Page> pages() {
		var level = Minecraft.getInstance().level;
		if (level == null) {
			return List.of();
		}
		List<Holder.Reference<Enchantment>> all = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).listElements().toList();
		List<Page> pages = new ArrayList<>();
		for (var enchantment : all) {
			List<Item> items = enchantment.value().getSupportedItems().stream().map(Holder::value).distinct().toList();
			if (items.isEmpty()) {
				continue;
			}
			List<Component> conflicts = new ArrayList<>();
			for (var other : all) {
				if (other != enchantment && !Enchantment.areCompatible(enchantment, other) && other.value().getSupportedItems().stream().anyMatch(i -> items.contains(i.value()))) {
					conflicts.add(other.value().description());
				}
			}
			pages.add(new Page(enchantment, enchantment.key().identifier(), items, conflicts, sources(enchantment)));
		}
		return pages;
	}

	private static List<Component> sources(Holder<Enchantment> enchantment) {
		List<Component> sources = new ArrayList<>();
		if (enchantment.is(EnchantmentTags.IN_ENCHANTING_TABLE)) {
			sources.add(Items.ENCHANTING_TABLE.getDefaultInstance().getHoverName());
		}
		if (enchantment.is(EnchantmentTags.TRADEABLE)) {
			sources.add(Component.translatable("entity.minecraft.villager.librarian"));
		}
		if (enchantment.is(EnchantmentTags.ON_RANDOM_LOOT)) {
			sources.add(Draw.tr("enchantment.loot"));
		}
		return sources;
	}

	@Override
	public void setRecipe(IRecipeLayoutBuilder builder, Page page, IFocusGroup focuses) {
		List<ItemStack> books = new ArrayList<>();
		for (int level = page.enchantment.value().getMinLevel(); level <= Math.min(10, page.enchantment.value().getMaxLevel()); level++) {
			ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
			book.enchant(page.enchantment, level);
			books.add(book);
		}
		builder.addOutputSlot(1, 1).setStandardSlotBackground().addItemStacks(books);
		// Nhiều hơn số ô thì ô cuối lần lượt hiện phần còn lại.
		for (int i = 0; i < Math.min(SLOTS, page.items.size()); i++) {
			var slot = builder.addInputSlot(i % COLUMNS * 18 + 1, ITEMS_Y + i / COLUMNS * 18 + 1).setStandardSlotBackground();
			List<Item> here = i == SLOTS - 1 ? page.items.subList(i, page.items.size()) : List.of(page.items.get(i));
			slot.addItemStacks(here.stream().map(ItemStack::new).toList());
		}
	}

	private static List<FormattedCharSequence> description(Page page) {
		return Language.getInstance().has(page.key()) ? Draw.font().split(Component.translatable(page.key()), Draw.WIDTH) : List.of();
	}

	private static Component list(String key, List<Component> names) {
		MutableComponent text = Draw.tr(key).copy().append(" ");
		for (int i = 0; i < names.size(); i++) {
			text.append(i == 0 ? "" : ", ").append(names.get(i));
		}
		return text;
	}

	private static Component sourceLine(Page page) {
		return page.sources.isEmpty() ? Draw.tr("enchantment.special") : list("enchantment.from", page.sources);
	}

	@Override
	public void draw(Page page, IRecipeSlotsView slots, GuiGraphicsExtractor graphics, double mouseX, double mouseY) {
		Enchantment enchantment = page.enchantment.value();
		boolean curse = page.enchantment.is(EnchantmentTags.CURSE);
		Draw.line(graphics, enchantment.description().plainCopy(), 22, 1, Draw.WIDTH - 22, curse ? 0xFFB02020 : Draw.TEXT);
		Draw.line(graphics, Draw.tr("enchantment.max", enchantment.getMaxLevel()), 22, 11, Draw.WIDTH - 22, Draw.FAINT);
		List<FormattedCharSequence> lines = description(page);
		for (int i = 0; i < Math.min(DESCRIPTION_LINES, lines.size()); i++) {
			graphics.text(Draw.font(), lines.get(i), 0, TEXT_Y + i * 10, Draw.TEXT, false);
		}
		Draw.line(graphics, sourceLine(page), 0, SOURCE_Y, Draw.WIDTH, Draw.FAINT);
		Draw.line(graphics, page.conflicts.isEmpty() ? Draw.tr("enchantment.no_conflict") : list("enchantment.conflicts", page.conflicts), 0, CONFLICT_Y, Draw.WIDTH, Draw.FAINT);
	}

	@Override
	public void getTooltip(ITooltipBuilder tooltip, Page page, IRecipeSlotsView slots, double mouseX, double mouseY) {
		if (Draw.over(mouseX, mouseY, 0, TEXT_Y, Draw.WIDTH, DESCRIPTION_LINES * 10) && description(page).size() > DESCRIPTION_LINES) {
			tooltip.add(Component.translatable(page.key()));
		} else if (Draw.over(mouseX, mouseY, 0, SOURCE_Y, Draw.WIDTH, 10)) {
			tooltip.add(sourceLine(page));
		} else if (Draw.over(mouseX, mouseY, 0, CONFLICT_Y, Draw.WIDTH, 10) && !page.conflicts.isEmpty()) {
			tooltip.add(Draw.tr("enchantment.conflicts"));
			page.conflicts.forEach(c -> tooltip.add(Component.literal("• ").append(c.plainCopy()).withStyle(ChatFormatting.GRAY)));
		}
	}

	@Override
	public Identifier getIdentifier(Page page) {
		return SwiftGuide.id("enchantment/" + page.id.getNamespace() + "/" + page.id.getPath());
	}
}
