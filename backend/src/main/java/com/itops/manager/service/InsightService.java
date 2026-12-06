package com.itops.manager.service;

import com.itops.manager.exception.ApiException;
import com.itops.manager.repository.AssetRepository;
import com.itops.manager.repository.query.InsightQueryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Analiz özellikleri (salt okunur): cihaz risk skoru, departman maliyet analizi, cihaz yaşam döngüsü.
 * Rol yetkisi SecurityConfig'te: risk ve yaşam döngüsü ADMIN + IT_STAFF; departman maliyeti yalnızca ADMIN
 * (kurumsal maliyet raporu). SQL'in tamamı InsightQueryRepository'dedir.
 */
@Service
@Transactional(readOnly = true)
public class InsightService {

    private static final Set<String> LEVELS = Set.of("HIGH", "MEDIUM", "LOW");

    private final InsightQueryRepository queries;
    private final AssetRepository assetRepository;

    public InsightService(InsightQueryRepository queries, AssetRepository assetRepository) {
        this.queries = queries;
        this.assetRepository = assetRepository;
    }

    /**
     * Risk listesi + seviye özeti. level: HIGH / MEDIUM / LOW (boş = hepsi); assetId verilirse tek cihaz.
     * thresholds: arayüzün "neden bu seviye" açıklaması için eşik değerleri.
     */
    public Map<String, Object> assetRisk(Integer assetId, String level, int limit) {
        if (level != null && !LEVELS.contains(level)) {
            throw ApiException.badRequest("Risk seviyesi HIGH, MEDIUM veya LOW olmalıdır");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("thresholds", Map.of("high", InsightQueryRepository.HIGH_RISK, "medium", InsightQueryRepository.MEDIUM_RISK));
        result.put("summary", queries.riskLevelCounts());
        result.put("items", queries.riskScores(assetId, level, Math.min(Math.max(limit, 1), 500)));
        return result;
    }

    public List<Map<String, Object>> departmentCosts() {
        return queries.departmentCosts();
    }

    /** Cihazın yaşam döngüsü; cihaz yoksa 404. */
    public List<Map<String, Object>> timeline(Integer assetId) {
        if (!assetRepository.existsById(assetId)) {
            throw ApiException.notFound("Cihaz bulunamadı: " + assetId);
        }
        return queries.timeline(assetId);
    }
}
