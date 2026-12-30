package com.flightlog.backend.attachment;

import com.flightlog.backend.common.engagement.EntityType;
import java.util.Collection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AttachmentRepository extends JpaRepository<Attachment, Long> {
    Page<Attachment> findByTargetTypeAndTargetIdOrderByIdAsc(EntityType targetType, Long targetId,
            Pageable pageable);

    void deleteByTargetTypeAndTargetId(EntityType targetType, Long targetId);

    void deleteByTargetTypeAndTargetIdIn(EntityType targetType, Collection<Long> targetIds);
}
