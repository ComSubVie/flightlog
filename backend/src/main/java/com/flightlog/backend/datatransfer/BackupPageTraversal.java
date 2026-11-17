package com.flightlog.backend.datatransfer;

import com.flightlog.backend.common.persistence.BaseEntity;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;

final class BackupPageTraversal {
    private static final int PAGE_SIZE = 100;

    private BackupPageTraversal() {
    }

    static <T extends BaseEntity> List<T> readAll(JpaRepository<T, Long> repository) {
        List<T> result = new ArrayList<>();
        for (int pageNumber = 0; ; pageNumber++) {
            Page<T> page = repository.findAll(page(pageNumber));
            result.addAll(page.getContent());
            if (!page.hasNext()) {
                return List.copyOf(result);
            }
        }
    }

    static Pageable page(int number) {
        return PageRequest.of(number, PAGE_SIZE, Sort.by(Sort.Direction.ASC, "id"));
    }

    static <T extends BaseEntity> Map<Long, T> indexById(Collection<T> records) {
        Map<Long, T> result = new HashMap<>();
        records.forEach(record -> result.put(record.getId(), record));
        return result;
    }

    static <T> T requireValue(Map<Long, T> values, Long id, String relationship) {
        T value = values.get(id);
        if (value == null) {
            throw new IllegalStateException("A " + relationship + " changed during the complete backup snapshot.");
        }
        return value;
    }
}
