package com.userfriends.onlinestatus.dto;

import com.userfriends.onlinestatus.enums.PresenceStatus;

import java.time.LocalDateTime;

public record UserResponse(
        Long id,
        String name,
        String email,
        PresenceStatus status,
        LocalDateTime lastSeen
) {
}
