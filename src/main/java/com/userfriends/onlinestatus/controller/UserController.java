package com.userfriends.onlinestatus.controller;

import com.userfriends.onlinestatus.dto.*;
import com.userfriends.onlinestatus.enums.PresenceStatus;
import com.userfriends.onlinestatus.service.PresenceService;
import com.userfriends.onlinestatus.service.UserService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping(path = "/api/users")
public class UserController {

    private final UserService userService;
    private final PresenceService presenceService;

    public UserController(UserService userService, PresenceService presenceService) {
        this.userService = userService;
        this.presenceService = presenceService;
    }

    // Create a new User
    @PostMapping
    public ResponseEntity<UserResponse> createUser(
            @Valid @RequestBody CreateUserRequest request) {
        UserResponse response = userService.createUser(request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    @PostMapping(path = "/{userId}/friends/{friendId}")
    public ResponseEntity<Void> addFriend(@PathVariable Long userId, @PathVariable Long friendId) {

        userService.addFriend(userId, friendId);

        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @GetMapping(path = "/{userId}/friends")
    public ResponseEntity<List<FriendResponse>> getFriends(@PathVariable Long userId) {

        List<FriendResponse> friends = userService.getFriends(userId);

        return ResponseEntity.ok(friends);
    }

    @GetMapping(path = "/{userId}/state")
    public ResponseEntity<UserStateResponse> getUserState(@PathVariable Long userId) {

        UserStateResponse response = userService.getUserState(userId);

        return ResponseEntity.ok(response);
    }

    @PostMapping(path = "/{userId}/presence/heartbeat")
    public ResponseEntity<Void> heartbeat(@PathVariable Long userId,
                                          @Valid @RequestBody HeartbeatRequest request) {

        presenceService.heartbeat(userId, request.sessionId());
        return ResponseEntity.noContent().build();
    }

    @GetMapping(path = "/{userId}/presence")
    public ResponseEntity<PresenceResponse> getPresence(@PathVariable Long userId) {

        boolean online = presenceService.isOnline(userId);

        PresenceResponse response = new PresenceResponse(
                userId,
                online ? PresenceStatus.ONLINE : PresenceStatus.OFFLINE
        );

        return ResponseEntity.ok(response);
    }

    @PostMapping(path = "/{userId}/presence/disconnect")
    public ResponseEntity<Void> disconnect(@PathVariable Long userId,
                                           @Valid @RequestBody HeartbeatRequest request) {

        presenceService.disconnect(userId, request.sessionId());

        return ResponseEntity.noContent().build();
    }

}
