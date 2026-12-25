package com.plataformadecisao.core.analytics;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Teto de cardinalidade para evitar explosão de chaves em rollups analíticos (US-026).
 */
public final class CardinalityCap {

    public static final int MAX_DISTINCT_VALUES = 50;
    public static final String OTHER_BUCKET = "__OTHER__";

    private CardinalityCap() {}

    public static String resolveBucket(Map<String, Long> existingBuckets, String rawValue) {
        String normalized = (rawValue == null || rawValue.isBlank()) ? "null" : rawValue.trim();
        if (existingBuckets == null || existingBuckets.containsKey(normalized)) {
            return normalized;
        }
        int nonOtherKeys = existingBuckets.containsKey(OTHER_BUCKET)
                ? existingBuckets.size() - 1
                : existingBuckets.size();
        return nonOtherKeys < MAX_DISTINCT_VALUES ? normalized : OTHER_BUCKET;
    }

    public static Map<String, Long> consolidate(Map<String, Long> rawCounts) {
        if (rawCounts == null || rawCounts.isEmpty()) {
            return Map.of();
        }
        List<Map.Entry<String, Long>> sorted = rawCounts.entrySet().stream()
                .filter(e -> e.getKey() != null && e.getValue() != null && e.getValue() > 0L)
                .filter(e -> !OTHER_BUCKET.equals(e.getKey()))
                .sorted(Comparator.<Map.Entry<String, Long>>comparingLong(Map.Entry::getValue).reversed()
                        .thenComparing(Map.Entry::getKey))
                .toList();

        long otherTotal = rawCounts.getOrDefault(OTHER_BUCKET, 0L);
        Map<String, Long> result = new LinkedHashMap<>();
        for (int i = 0; i < sorted.size(); i++) {
            Map.Entry<String, Long> entry = sorted.get(i);
            if (i < MAX_DISTINCT_VALUES) {
                result.put(entry.getKey(), entry.getValue());
            } else {
                otherTotal += entry.getValue();
            }
        }
        if (otherTotal > 0L) {
            result.put(OTHER_BUCKET, otherTotal);
        }
        return Map.copyOf(result);
    }
}
