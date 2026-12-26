package com.tranquoc.swiftguide.client;

import com.tranquoc.swiftguide.SwiftGuide;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;
import org.joml.Vector3f;

// Vẽ sinh vật vừa khung, quay mặt theo chuột như trong túi đồ.
final class EntityView {
	private static final Map<Object, Optional<LivingEntity>> CACHE = new HashMap<>();

	private EntityView() {}

	static void clear() {
		CACHE.clear();
	}

	static <T extends Entity> void draw(GuiGraphicsExtractor graphics, Object key, EntityType<T> type, Consumer<LivingEntity> setup,
			int x, int y, int width, int height, double mouseX, double mouseY) {
		CACHE.computeIfAbsent(key, k -> create(type, setup)).ifPresent(entity -> {
			try {
				draw(graphics, entity, x, y, width, height, (float) mouseX, (float) mouseY);
			} catch (RuntimeException e) {
				SwiftGuide.LOGGER.warn("Cannot draw {}: {}", key, e.toString());
				CACHE.put(key, Optional.empty());
			}
		});
	}

	private static Optional<LivingEntity> create(EntityType<?> type, Consumer<LivingEntity> setup) {
		var level = Minecraft.getInstance().level;
		if (level == null) {
			return Optional.empty();
		}
		try {
			if (type.create(level, EntitySpawnReason.LOAD) instanceof LivingEntity living) {
				setup.accept(living);
				return Optional.of(living);
			}
		} catch (RuntimeException e) {
			SwiftGuide.LOGGER.warn("Cannot create {}: {}", type, e.toString());
		}
		return Optional.empty();
	}

	private static void draw(GuiGraphicsExtractor graphics, LivingEntity entity, int x, int y, int width, int height, float mouseX, float mouseY) {
		EntityRenderState state = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(entity).createRenderState(entity, 1.0F);
		state.shadowPieces.clear();
		state.outlineColor = 0;
		float yaw = (float) Math.atan((x + width / 2.0F - mouseX) / 40.0F);
		float pitch = (float) Math.atan((y + height / 2.0F - mouseY) / 40.0F);
		if (state instanceof LivingEntityRenderState living) {
			living.bodyRot = 180.0F + yaw * 20.0F;
			living.yRot = yaw * 20.0F;
			living.xRot = -pitch * 20.0F;
		}
		float boxWidth = Math.max(0.3F, entity.getBbWidth());
		float boxHeight = Math.max(0.3F, entity.getBbHeight());
		float size = Math.min(40.0F, Math.min(width / (boxWidth * 1.5F), height / (boxHeight * 1.2F)));
		Quaternionf tilt = new Quaternionf().rotateX((float) Math.toRadians(pitch * 20.0F));
		Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI).mul(tilt);
		// Khung vẽ sinh vật dùng tọa độ màn hình, còn JEI đã dời gốc tọa độ về góc trang.
		ScreenRectangle area = new ScreenRectangle(x, y, width, height).transformAxisAligned(graphics.pose());
		graphics.entity(state, size, new Vector3f(0.0F, boxHeight / 2.0F + 0.05F, 0.0F), rotation, tilt, area.left(), area.top(), area.right(), area.bottom());
	}
}
