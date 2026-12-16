package com.userfriends.onlinestatus.websocket;

import com.userfriends.onlinestatus.dto.WebSocketHeartbeatRequest;
import com.userfriends.onlinestatus.service.PresenceService;
import jakarta.validation.Valid;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.stereotype.Controller;

@Controller
public class PresenceMessageController {

    private final PresenceService presenceService;

    public PresenceMessageController(PresenceService presenceService) {
        this.presenceService = presenceService;
    }

    @MessageMapping("/presence/heartbeat")
    public void heartbeat(
            @Valid @Payload WebSocketHeartbeatRequest request,
            SimpMessageHeaderAccessor headerAccessor
            ) {

        String sessionId = headerAccessor.getSessionId();

        if (sessionId == null) {
            throw new IllegalStateException("WebSocket session ID is missing");
        }

        presenceService.heartbeat(
                request.userId(),
                sessionId
        );
    }

}
