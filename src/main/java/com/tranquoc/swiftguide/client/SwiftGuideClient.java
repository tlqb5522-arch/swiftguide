package com.tranquoc.swiftguide.client;

import com.tranquoc.swiftguide.data.GuideData;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import org.jspecify.annotations.Nullable;

public class SwiftGuideClient implements ClientModInitializer {
	private static volatile @Nullable GuideData data;
	private static volatile @Nullable Runnable listener;

	@Override
	public void onInitializeClient() {
		ClientPlayNetworking.registerGlobalReceiver(GuideData.TYPE, (payload, context) -> set(payload));
		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> set(null)));
	}

	private static void set(@Nullable GuideData fresh) {
		data = fresh;
		EntityView.clear();
		Runnable callback = listener;
		if (fresh != null && callback != null) {
			callback.run();
		}
	}

	static @Nullable GuideData data() {
		return data;
	}

	// JEI gọi vào đây; không cài JEI thì không ai nghe và mod chỉ nằm yên.
	static void onData(@Nullable Runnable callback) {
		listener = callback;
	}
}
