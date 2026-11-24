package com.internhub.recommendations;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import static com.internhub.recommendations.AiScorer.*;

final class RecommendationFingerprint {
    private RecommendationFingerprint() {}
    static String of(List<InternshipInput> catalog, String provider, String model, String promptVersion) {
        try {
            MessageDigest hash = MessageDigest.getInstance("SHA-256");
            add(hash, provider); add(hash, model); add(hash, promptVersion);
            for (var item : catalog) {
                add(hash, item.id()); add(hash, item.companyName()); add(hash, item.title());
                add(hash, item.description()); add(hash, item.requirements());
                add(hash, item.startDate()); add(hash, item.endDate()); add(hash, item.status());
                add(hash, item.available()); add(hash, item.revision()); add(hash, item.technologies().size());
                for (String technology : item.technologies()) add(hash, technology);
            }
            return HexFormat.of().formatHex(hash.digest());
        } catch (NoSuchAlgorithmException exception) { throw new IllegalStateException("SHA-256 is unavailable", exception); }
    }
    private static void add(MessageDigest hash, Object value) {
        byte[] bytes = String.valueOf(value).getBytes(StandardCharsets.UTF_8);
        hash.update(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array());
        hash.update(bytes);
    }
}
