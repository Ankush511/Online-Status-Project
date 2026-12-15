package com.userfriends.onlinestatus.dto;


import com.userfriends.onlinestatus.enums.PresenceStatus;

public record PresenceResponse(
        Long userId,
        PresenceStatus status
) {}
