package com.userfriends.onlinestatus.service;

import com.userfriends.onlinestatus.entity.User;
import com.userfriends.onlinestatus.exception.ResourceNotFoundException;
import com.userfriends.onlinestatus.repository.UserRepository;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

@Service
public class PresenceService {

    // Session expires if no heartbeat arrives within 90s
    private static final long SESSION_TTL_SECONDS = 90;

    // Keep the redis key alive slightly longer than the session window
    private static final Duration KEY_TTL = Duration.ofMinutes(3);

    // Atomically remove the expired sessions and refresh the current session and refresh the redis key expiration
    private static final RedisScript<String> HEARTBEAT_SCRIPT =
            new DefaultRedisScript<>("""
                -- Count sessions that have expired before this heartbeat.
                local expired = redis.call('ZCOUNT', KEYS[1], '-inf', ARGV[1])
    
                -- Remove all expired sessions.
                redis.call('ZREMRANGEBYSCORE', KEYS[1], '-inf', ARGV[1])
    
                -- Count sessions that are still active after cleanup.
                local activeBefore = redis.call('ZCARD', KEYS[1])
    
                -- Detect whether expired sessions caused the user to go offline.
                local expiredOffline = 0
                if activeBefore == 0 and expired > 0 then
                    expiredOffline = 1
                end
    
                -- Detect whether this heartbeat makes the user online.
                local becameOnline = 0
                if activeBefore == 0 then
                    becameOnline = 1
                end
    
                -- Register or refresh the current session.
                redis.call('ZADD', KEYS[1], ARGV[2], ARGV[3])
    
                -- Refresh the user's session-set TTL.
                redis.call('EXPIRE', KEYS[1], ARGV[4])
    
                -- Store the reverse mapping from WebSocket session to user.
                redis.call('SET', KEYS[2], ARGV[5], 'EX', ARGV[4])
    
                -- Return: active sessions, expired offline transition, online transition.
                local activeAfter = redis.call('ZCARD', KEYS[1])
                return tostring(activeAfter) .. ':' ..
                       tostring(expiredOffline) .. ':' ..
                       tostring(becameOnline)
                """, String.class);

    // Atomically remove expired sessions and count the sessions that are still active.
    private static final RedisScript<Long> PRESENCE_SCRIPT =
            RedisScript.of("""
            local expired = redis.call(
                'ZCOUNT',
                KEYS[1],
                '-inf',
                ARGV[1]
            )

            redis.call(
                'ZREMRANGEBYSCORE',
                KEYS[1],
                '-inf',
                ARGV[1]
            )

            local active = redis.call('ZCARD', KEYS[1])

            if active == 0 and expired > 0 then
                return -1
            end

            return active
            """, Long.class);

    // Atomically remove a session and check whether any active session remains
    private static final RedisScript<Long> DISCONNECT_SCRIPT =
            RedisScript.of("""
            -- Count sessions that have expired
            local expired = redis.call(
                'ZCOUNT',
                KEYS[1],
                '-inf',
                ARGV[1]
            )
    
            -- Remove expired sessions
            redis.call(
                'ZREMRANGEBYSCORE',
                KEYS[1],
                '-inf',
                ARGV[1]
            )
    
            -- Count currently active sessions
            local activeBefore = redis.call('ZCARD', KEYS[1])
    
            -- Remove the disconnecting session
            redis.call('ZREM', KEYS[1], ARGV[2])
    
            -- Count remaining active sessions
            local activeAfter = redis.call('ZCARD', KEYS[1])
    
            -- User became offline if no sessions remain
            -- and there were active or expired sessions before cleanup
            if activeAfter == 0 and (activeBefore > 0 or expired > 0) then
                return 1
            end
    
            return 0
            """, Long.class);


    private final StringRedisTemplate redisTemplate;
    private final UserRepository userRepository;

    public PresenceService(StringRedisTemplate redisTemplate, UserRepository userRepository) {
        this.redisTemplate = redisTemplate;
        this.userRepository = userRepository;
    }

    private String getSessionUserKey(String sessionId) {
        return "presence:session:" + sessionId + ":user";
    }

    private String getSessionKey(Long userId) {
        return "presence:user:" + userId + ":sessions";
    }

    public boolean heartbeat(Long userId, String sessionId) {
        long now = System.currentTimeMillis();
        long expiresAt = now + (SESSION_TTL_SECONDS * 1000L);

        String key = getSessionKey(userId);
        String sessionUserKey = getSessionUserKey(sessionId);

        String result = redisTemplate.execute(
                HEARTBEAT_SCRIPT,
                List.of(key, sessionUserKey),
                String.valueOf(now),
                String.valueOf(expiresAt),
                sessionId,
                String.valueOf(KEY_TTL.toSeconds()),
                String.valueOf(userId)
        );

        if (result == null) {
            return false;
        }

        // Lua returns: activeSessions:expiredOffline:becameOnline
        String[] parts = result.split(":");

        if (parts.length != 3) {
            throw new IllegalStateException(
                    "Unexpected heartbeat script response: " + result
            );
        }

        boolean expiredOffline = "1".equals(parts[1]);
        boolean becameOnline = "1".equals(parts[2]);

        // Record last_seen if expired sessions caused an offline transition.
        if (expiredOffline) {
            updateLastSeen(userId);
        }

        return becameOnline;
    }

    public boolean isOnline(Long userId) {

        String key = getSessionKey(userId);
        long now = Instant.now().toEpochMilli();

        // Session details
        Long result = redisTemplate.execute(
                PRESENCE_SCRIPT,
                List.of(key),
                String.valueOf(now)
        );

        if (result == null) {
            return false;
        }

        if (result == -1L) {
            updateLastSeen(userId);
            return false;
        }

        return result > 0;
    }

    @Transactional
    public boolean disconnect(Long userId, String sessionId) {

        String key = getSessionKey(userId);
        long now = Instant.now().toEpochMilli();

        Long becameOffline = redisTemplate.execute(
                DISCONNECT_SCRIPT,
                List.of(key),
                String.valueOf(now),
                sessionId
        );

        boolean isOfflineTransition = becameOffline != null && becameOffline == 1L;


        if (isOfflineTransition) {
            updateLastSeen(userId);
        }

        return isOfflineTransition;
    }

    private void updateLastSeen(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with Id: " + userId));

        user.setLastSeen(LocalDateTime.now());
        userRepository.save(user);
    }

    @Scheduled(fixedDelay = 15000)
    public void cleanupExpiredSessions() {

        Set<String> keys = redisTemplate.keys(
                "presence:user:*:sessions"
        );

        if (keys == null || keys.isEmpty()) {
            return;
        }

        for (String key : keys) {

            String[] parts = key.split(":");
            Long userId = Long.parseLong(parts[2]);
            long now = Instant.now().toEpochMilli();

            Long result = redisTemplate.execute(
                    PRESENCE_SCRIPT,
                    List.of(key),
                    String.valueOf(now)
            );

            if (result != null && result == -1L) {
                updateLastSeen(userId);
            }
        }
    }
}
