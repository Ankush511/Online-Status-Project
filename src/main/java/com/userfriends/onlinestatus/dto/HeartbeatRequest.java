package com.userfriends.onlinestatus.dto;

import jakarta.validation.constraints.NotBlank;

public record HeartbeatRequest(

        @NotBlank(message = "Session ID is required")
        String sessionId

) {}