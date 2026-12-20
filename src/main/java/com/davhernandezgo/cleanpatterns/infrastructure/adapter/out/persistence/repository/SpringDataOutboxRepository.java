package com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.persistence.repository;

import com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.persistence.entity.OutboxJpaEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface SpringDataOutboxRepository extends JpaRepository<OutboxJpaEntity, String> {

    List<OutboxJpaEntity> findByStatusOrderByCreatedAtAsc(String status, Pageable pageable);

    long countByStatus(String status);

    @Query("""
        SELECT e FROM OutboxJpaEntity e
        WHERE e.status = 'PENDING'
          AND (e.nextAttemptAt IS NULL OR e.nextAttemptAt <= :now)
        ORDER BY e.createdAt ASC
        """)
    List<OutboxJpaEntity> findReadyToPublish(@Param("now") Instant now, Pageable pageable);
}
