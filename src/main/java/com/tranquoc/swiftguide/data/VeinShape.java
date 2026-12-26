package com.tranquoc.swiftguide.data;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Random;
import java.util.Set;

// Một mạch cỡ `size` ra trung bình bao nhiêu khối, và số khối đó nằm lệch bao nhiêu tầng so với tâm mạch.
// Dựng thử theo đúng công thức của game (OreFeature, ScatteredOreFeature).
final class VeinShape {
	static final int SPREAD = 16; // mạch lớn nhất (cỡ 64) cao chưa tới ngần này
	private static final int SAMPLES = 300;
	private static final Map<Integer, double[]> CACHE = new HashMap<>();

	private VeinShape() {}

	// [dy + SPREAD] = số khối trung bình ở tầng lệch dy.
	static synchronized double[] of(int size, boolean scattered) {
		return CACHE.computeIfAbsent(scattered ? -size - 1 : size, key -> {
			double[] layers = new double[2 * SPREAD + 1];
			Random random = new Random(size * 31L);
			for (int i = 0; i < SAMPLES; i++) {
				if (scattered) {
					scattered(size, random, layers);
				} else {
					blob(Math.min(size, 64), random, layers);
				}
			}
			for (int i = 0; i < layers.length; i++) {
				layers[i] /= SAMPLES;
			}
			return layers;
		});
	}

	private static void add(double[] layers, int dy) {
		layers[Math.clamp(dy + SPREAD, 0, 2 * SPREAD)]++;
	}

	private static void scattered(int size, Random random, double[] layers) {
		int tries = random.nextInt(size + 1);
		Set<Long> seen = new HashSet<>();
		for (int i = 0; i < tries; i++) {
			int far = Math.min(i, 7);
			int x = Math.round((random.nextFloat() - random.nextFloat()) * far);
			int y = Math.round((random.nextFloat() - random.nextFloat()) * far);
			int z = Math.round((random.nextFloat() - random.nextFloat()) * far);
			if (seen.add(((long) (x + 32) << 16) | ((y + 32) << 8) | (z + 32))) {
				add(layers, y);
			}
		}
	}

	private static void blob(int size, Random random, double[] layers) {
		if (size <= 0) {
			return;
		}
		double dir = random.nextFloat() * Math.PI;
		double spread = size / 8.0;
		double x0 = Math.sin(dir) * spread;
		double z0 = Math.cos(dir) * spread;
		double y0 = random.nextInt(3) - 2;
		double y1 = random.nextInt(3) - 2;
		double[][] balls = new double[size][];
		for (int i = 0; i < size; i++) {
			double step = (double) i / size;
			double r = ((Math.sin(Math.PI * step) + 1.0) * random.nextDouble() * size / 16.0 + 1.0) / 2.0;
			balls[i] = new double[] {x0 - 2.0 * x0 * step, y0 + (y1 - y0) * step, z0 - 2.0 * z0 * step, r};
		}
		int half = (int) Math.ceil(spread) + (int) Math.ceil((size / 8.0 + 1.0) / 2.0) + 1;
		for (int y = -SPREAD; y <= SPREAD; y++) {
			for (int x = -half; x <= half; x++) {
				for (int z = -half; z <= half; z++) {
					for (double[] b : balls) {
						double dx = (x + 0.5 - b[0]) / b[3];
						double dy = (y + 0.5 - b[1]) / b[3];
						double dz = (z + 0.5 - b[2]) / b[3];
						if (dx * dx + dy * dy + dz * dz < 1.0) {
							add(layers, y);
							break;
						}
					}
				}
			}
		}
	}
}
