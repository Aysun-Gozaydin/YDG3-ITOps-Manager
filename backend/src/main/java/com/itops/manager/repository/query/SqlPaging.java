package com.itops.manager.repository.query;

import com.itops.manager.dto.PageResponse;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * JDBC sorguları için sayfalama + güvenli sıralama yardımcısı.
 *
 * Sıralama: istemcinin gönderdiği alan adı (örnek "assetTag") YALNIZCA sortColumns beyaz listesinde
 * varsa SQL sütununa çevrilir; listede olmayan alan sessizce yok sayılır. Böylece ORDER BY'a
 * kullanıcı metni hiç girmez (SQL enjeksiyonu yok).
 * Sayfa boyutu 1..100 aralığına kırpılır.
 */
public final class SqlPaging {

    public static final int MAX_SIZE = 100;

    private SqlPaging() {
    }

    /**
     * @param selectSql  "SELECT ... FROM ... WHERE ..." (ORDER BY / LIMIT olmadan)
     * @param countSql   aynı FROM/WHERE ile "SELECT count(*) ..."
     * @param defaultOrder sıralama verilmezse kullanılan ORDER BY ifadesi (sabit metin)
     */
    public static <T> PageResponse<T> page(NamedParameterJdbcTemplate jdbc, String selectSql, String countSql,
                                           MapSqlParameterSource params, Pageable pageable,
                                           Map<String, String> sortColumns, String defaultOrder, RowMapper<T> mapper) {
        int size = Math.max(1, Math.min(pageable.isPaged() ? pageable.getPageSize() : 20, MAX_SIZE));
        int page = Math.max(0, pageable.isPaged() ? pageable.getPageNumber() : 0);
        long total = jdbc.queryForObject(countSql, params, Long.class);
        String order = orderBy(pageable.getSort(), sortColumns, defaultOrder);
        params.addValue("_limit", size).addValue("_offset", (long) page * size);
        List<T> rows = jdbc.query(selectSql + " ORDER BY " + order + " LIMIT :_limit OFFSET :_offset", params, mapper);
        return PageResponse.of(rows, page, size, total);
    }

    static String orderBy(Sort sort, Map<String, String> sortColumns, String defaultOrder) {
        List<String> parts = new ArrayList<>();
        for (Sort.Order o : sort) {
            String column = sortColumns.get(o.getProperty());
            if (column != null) {
                parts.add(column + (o.isAscending() ? " ASC" : " DESC") + " NULLS LAST");
            }
        }
        if (parts.isEmpty()) {
            return defaultOrder;
        }
        return String.join(", ", parts) + ", " + defaultOrder;
    }

    /** ILIKE için arama metni: boş ise null, değilse %metin% (joker karakterler kaçırılır). */
    public static String like(String q) {
        if (q == null || q.isBlank()) {
            return null;
        }
        String escaped = q.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
