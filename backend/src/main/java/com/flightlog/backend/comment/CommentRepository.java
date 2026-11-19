package com.flightlog.backend.comment;

import com.flightlog.backend.common.engagement.EntityType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CommentRepository extends JpaRepository<Comment, Long> {
    Page<Comment> findByEntityTypeAndEntityId(EntityType entityType, Long entityId, Pageable pageable);

    java.util.List<Comment> findAllByEntityTypeAndEntityId(EntityType entityType, Long entityId);
}