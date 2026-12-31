package com.flightlog.backend.savedview;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SavedViewRepository extends JpaRepository<SavedView, Long> {
    @Query(value = """
            select view from SavedView view
            where view.userId = :userId
              and (:kind is null or view.kind = :kind)
            order by case view.kind
                when com.flightlog.backend.savedview.SavedViewKind.PILOTS then 0
                when com.flightlog.backend.savedview.SavedViewKind.MODELS then 1
                when com.flightlog.backend.savedview.SavedViewKind.AIRFIELDS then 2
                when com.flightlog.backend.savedview.SavedViewKind.FLIGHTS then 3
                when com.flightlog.backend.savedview.SavedViewKind.BATTERIES then 4
                else 5 end, lower(view.name), view.id
            """, countQuery = """
            select count(view) from SavedView view
            where view.userId = :userId
              and (:kind is null or view.kind = :kind)
            """)
    Page<SavedView> searchForUser(@Param("userId") Long userId, @Param("kind") SavedViewKind kind,
            Pageable pageable);

    @Query("""
            select count(view) from SavedView view
            where view.userId = :userId
              and view.kind = :kind
              and lower(view.name) = lower(:name)
            """)
    long countDuplicateName(@Param("userId") Long userId, @Param("kind") SavedViewKind kind,
            @Param("name") String name);
}
