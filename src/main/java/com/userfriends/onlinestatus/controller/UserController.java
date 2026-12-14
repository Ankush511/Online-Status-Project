package com.userfriends.onlinestatus.controller;

import com.userfriends.onlinestatus.dto.CreateUserRequest;
import com.userfriends.onlinestatus.dto.FriendResponse;
import com.userfriends.onlinestatus.dto.UserResponse;
import com.userfriends.onlinestatus.dto.UserStateResponse;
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

    public UserController(UserService userService) {
        this.userService = userService;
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

}
