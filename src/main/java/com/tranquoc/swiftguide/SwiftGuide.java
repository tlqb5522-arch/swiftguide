package com.tranquoc.swiftguide;

import com.tranquoc.swiftguide.data.GuideBuilder;
import com.tranquoc.swiftguide.data.GuideData;
import com.tranquoc.swiftguide.data.Scores;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Util;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class SwiftGuide implements ModInitializer {
	public static final String MOD_ID = "swiftguide";
	public static final Logger LOGGER = LoggerFactory.getLogger("Swift Guide");
	private static final int MAX_BYTES = 32 * 1024 * 1024;

	// Tính ở luồng nền ngay khi thế giới mở xong, nên vào game không bị khựng.
	private static volatile @Nullable CompletableFuture<GuideData> data;

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		PayloadTypeRegistry.clientboundPlay().registerLarge(GuideData.TYPE, GuideData.STREAM_CODEC, MAX_BYTES);
		ServerLifecycleEvents.SERVER_STARTED.register(SwiftGuide::compute);
		ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> {
			if (success) {
				compute(server);
				server.getPlayerList().getPlayers().forEach(SwiftGuide::send);
			}
		});
		ServerLifecycleEvents.SERVER_STOPPED.register(server -> data = null);
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> send(handler.player));
	}

	private static void compute(MinecraftServer server) {
		Scores scores = Scores.of(server);
		data = CompletableFuture.supplyAsync(() -> GuideBuilder.build(server, scores), Util.backgroundExecutor());
	}

	private static void send(ServerPlayer player) {
		CompletableFuture<GuideData> pending = data;
		MinecraftServer server = player.level().getServer();
		if (pending == null || !ServerPlayNetworking.canSend(player, GuideData.TYPE)) {
			return;
		}
		pending.whenCompleteAsync((built, error) -> {
			if (error != null) {
				LOGGER.error("Could not read guide data", error);
			} else if (pending == data && !player.hasDisconnected()) {
				ServerPlayNetworking.send(player, built);
			}
		}, server);
	}
}
