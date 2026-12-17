package com.marun.hotel.web;

import java.util.List;
import java.util.function.Function;
import org.springframework.data.domain.Page;

/** Sayfalı liste. {@code page} 0'dan başlar; {@code size} en fazla 100. */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

    public static <T> PageResponse<T> of(Page<T> page) {
        boolean paged = page.getPageable().isPaged();
        return new PageResponse<>(page.getContent(), paged ? page.getNumber() : 0,
                paged ? page.getSize() : page.getNumberOfElements(), page.getTotalElements(), page.getTotalPages());
    }

    public static <S, T> PageResponse<T> of(Page<S> page, Function<S, T> mapper) {
        return of(page.map(mapper::apply));
    }
}
