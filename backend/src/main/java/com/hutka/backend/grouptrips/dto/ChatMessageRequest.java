package com.hutka.backend.grouptrips.dto;

import com.fasterxml.jackson.databind.JsonNode;

/** Тело STOMP SEND на /app/group-trips/{id}/chat: {"body": "..."} (проверка — GroupTripRules.normalize, до 1000 символов). */
public record ChatMessageRequest(JsonNode body) {}
