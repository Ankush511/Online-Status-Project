package com.userfriends.onlinestatus.websocket;

import com.userfriends.onlinestatus.service.PresenceService;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

@Component
public class WebSocketEventListner {

    private final PresenceService presenceService;
    private final StringRedisTemplate redisTemplate;

    public WebSocketEventListner(PresenceService presenceService, StringRedisTemplate redisTemplate) {
        this.presenceService = presenceService;
        this.redisTemplate = redisTemplate;
    }

    @EventListener
    public void handleWebSocketDisconnect(SessionDisconnectEvent event) {

        String sessionId = event.getSessionId();

        String mappingKey = "presence:session:" + sessionId + ":user";

        // Retrieve and delete the mapping - this also helps make duplicate disconnect events harmless
        String userId = redisTemplate.opsForValue().getAndDelete(mappingKey);

        if (userId == null) {
            return;
        }

        presenceService.disconnect(
                Long.parseLong(userId),
                sessionId
        );
    }
}
