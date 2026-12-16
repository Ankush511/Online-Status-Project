package com.userfriends.onlinestatus.dto;

import jakarta.validation.constraints.NotNull;

public record WebSocketHeartbeatRequest(
        @NotNull(message = "User ID is required")
        Long userId
        ) {
}
