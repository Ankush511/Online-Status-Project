package com.userfriends.onlinestatus.dto;

import com.userfriends.onlinestatus.enums.PresenceStatus;

import java.time.LocalDateTime;

public record FriendResponse(
        Long id,
        String name,
        PresenceStatus status,
        LocalDateTime lastSeen
) {
}
