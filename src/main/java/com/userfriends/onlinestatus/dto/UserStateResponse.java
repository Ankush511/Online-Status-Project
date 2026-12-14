package com.userfriends.onlinestatus.dto;

import com.userfriends.onlinestatus.enums.PresenceStatus;
import java.time.LocalDateTime;
import java.util.List;

public record UserStateResponse(
        Long id,
        String name,
        PresenceStatus status,
        LocalDateTime lastSeen,
        List<FriendResponse> friends
) {
}
