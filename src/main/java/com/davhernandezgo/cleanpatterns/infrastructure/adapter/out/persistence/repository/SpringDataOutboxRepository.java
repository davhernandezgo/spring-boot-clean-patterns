package com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.persistence.repository;

import com.davhernandezgo.cleanpatterns.infrastructure.adapter.out.persistence.entity.OutboxJpaEntity;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SpringDataOutboxRepository extends JpaRepository<OutboxJpaEntity, String> {
    List<OutboxJpaEntity> findByStatusOrderByCreatedAtAsc(String status, Pageable pageable);
}
