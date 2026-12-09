package com.hutka.backend.adminapi.service;

import com.hutka.backend.adminapi.Admin;
import com.hutka.backend.adminapi.AdminAction;
import com.hutka.backend.adminapi.AdminActionRepository;
import com.hutka.backend.adminapi.AdminActionType;
import com.hutka.backend.adminapi.AdminRepository;
import com.hutka.backend.adminapi.dto.AdminDisputeDetailResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Журнал действий администратора. record вызывается из транзакции самого действия (REQUIRED): действие и запись о нём
 * фиксируются вместе. Если вызвать вне транзакции (повтор платежей), запись получает собственную короткую транзакцию.
 */
@Service
@RequiredArgsConstructor
public class AdminActionService {

    private final AdminActionRepository actions;
    private final AdminRepository admins;

    @Transactional
    public void record(UUID adminId, AdminActionType type, UUID disputeId, UUID bookingId, UUID targetUserId,
                       BigDecimal amount, String details) {
        actions.save(AdminAction.builder()
                .adminId(adminId).action(type).disputeId(disputeId).bookingId(bookingId)
                .targetUserId(targetUserId).amount(amount).details(details)
                .build());
    }

    @Transactional(readOnly = true)
    public List<AdminDisputeDetailResponse.ActionItem> forDispute(UUID disputeId) {
        List<AdminAction> items = actions.findByDisputeIdOrderByCreatedAtDesc(disputeId);
        Map<UUID, String> names = admins.findAllById(items.stream().map(AdminAction::getAdminId).distinct().toList())
                .stream().collect(Collectors.toMap(Admin::getId, Admin::getDisplayName, (a, b) -> a));
        return items.stream()
                .map(a -> new AdminDisputeDetailResponse.ActionItem(a.getId(), a.getAction(), a.getAdminId(),
                        names.get(a.getAdminId()), a.getTargetUserId(), a.getAmount(), a.getDetails(), a.getCreatedAt()))
                .toList();
    }
}
