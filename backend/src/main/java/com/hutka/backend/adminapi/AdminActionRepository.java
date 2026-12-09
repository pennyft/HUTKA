package com.hutka.backend.adminapi;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AdminActionRepository extends JpaRepository<AdminAction, UUID> {

    /** Журнал спора: новые действия первыми. */
    List<AdminAction> findByDisputeIdOrderByCreatedAtDesc(UUID disputeId);
}
