package com.itops.manager.dto;

import java.util.List;

/**
 * Sayfalı liste cevabı. page 0'dan başlar.
 * Örnek: GET /api/v1/assets?page=0&size=20&sort=assetTag,asc
 */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

    public static <T> PageResponse<T> of(List<T> content, int page, int size, long total) {
        int pages = size == 0 ? 0 : (int) Math.ceil((double) total / size);
        return new PageResponse<>(content, page, size, total, pages);
    }
}
