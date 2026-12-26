package com.tranquoc.swiftguide.data;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.server.MinecraftServer;
import org.jspecify.annotations.Nullable;

// Chụp lại bảng điểm ở luồng chính để luồng nền đọc an toàn.
public final class Scores {
	private final Map<String, Integer> values = new HashMap<>();

	public static Scores of(MinecraftServer server) {
		Scores scores = new Scores();
		var board = server.getScoreboard();
		for (var objective : board.getObjectives()) {
			board.listPlayerScores(objective).forEach(entry -> scores.values.put(entry.owner() + " " + objective.getName(), entry.value()));
		}
		return scores;
	}

	@Nullable Integer get(String holder, String objective) {
		Integer value = values.get(holder + " " + objective);
		return value != null ? value : MineTreasure.score(objective, values);
	}
}
