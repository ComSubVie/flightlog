package com.flightlog.backend.comment;

import com.flightlog.backend.common.engagement.EntityType;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CommentRepository extends JpaRepository<Comment, Long> {
    Page<Comment> findByEntityTypeAndEntityId(EntityType entityType, Long entityId, Pageable pageable);

    @Query("""
            select comment from Comment comment
            where comment.entityType = :entityType and comment.entityId = :entityId
            and (comment.historicalTargetKey is null or comment.historicalTargetKey = :targetKey)
            """)
    Page<Comment> findForFlightTarget(@Param("entityType") EntityType entityType, @Param("entityId") Long entityId,
            @Param("targetKey") String targetKey, Pageable pageable);

    java.util.List<Comment> findAllByEntityTypeAndEntityIdAndHistoricalTargetKeyIsNull(
            EntityType entityType, Long entityId);
}