package com.userfriends.onlinestatus.service;

import com.userfriends.onlinestatus.dto.*;
import com.userfriends.onlinestatus.entity.*;
import com.userfriends.onlinestatus.exception.*;
import com.userfriends.onlinestatus.repository.*;
import com.userfriends.onlinestatus.enums.PresenceStatus;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final FriendshipRepository friendshipRepository;


    public UserService(UserRepository userRepository,
                       FriendshipRepository friendshipRepository) {
        this.userRepository = userRepository;
        this.friendshipRepository = friendshipRepository;
    }

    public UserResponse createUser(CreateUserRequest request) {

        // normalize input
        String name = request.name().trim();
        String email = request.email().trim().toLowerCase();

        // check whether email already exists
        if (userRepository.existsByEmail(email)) {
            throw new IllegalArgumentException("User with this email already exists");
        }

        // convert dto into entity
        User user = new User(name, email);

        // save user in PostgreSQL
        User savedUser = userRepository.save(user);

        // convert saved entity to response into response dto
        return new UserResponse(
                savedUser.getId(),
                savedUser.getName(),
                savedUser.getEmail(),
                PresenceStatus.OFFLINE,
                savedUser.getLastSeen()
        );
    }

    @Transactional
    public void addFriend(Long userId, Long friendId) {

        // 1. User cannot add themselves
        if (userId.equals(friendId)) {
            throw new BadRequestException("A user cannot add themselves as a friend");
        }

        // 2. Check whether both user exists
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + userId));

        User friend = userRepository.findById(friendId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID:" + friendId));

        // 3. Maintain canonical ordering
        Long user1Id = Math.min(userId, friendId);
        Long user2Id = Math.max(userId, friendId);

        // 4. Prevent duplicate friendships
        if (friendshipRepository.existsByUser1_IdAndUser2_Id(user1Id, user2Id)) {
            throw new ConflictException("Friendship already exists");
        }

        // 5. Assign users according to canonical ordering
        User firstUser = userId.equals(user1Id) ? user : friend;
        User secondUser = userId.equals(user1Id) ? friend : user;

        // 6. Create and save friendship
        Friendship friendship = new Friendship(firstUser, secondUser);

        friendshipRepository.save(friendship);
    }

    @Transactional(readOnly = true)
    public List<FriendResponse> getFriends(Long userId) {
        // Check if required user exists or not
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with Id: " + userId));

        // Find all friendship involving this user
        List<Friendship> friendships = friendshipRepository.findAllByUser1_IdOrUser2_Id(userId, userId);

        // Convert each friendship into a FriendResponse
        return friendships.stream()
                .map(friendship -> {
                    User friend = friendship.getUser1().getId()
                            .equals(userId)
                            ? friendship.getUser2()
                            : friendship.getUser1();

                    return new FriendResponse(
                            friend.getId(),
                            friend.getName(),
                            PresenceStatus.OFFLINE,
                            friend.getLastSeen()
                    );
                }).toList();

    }

    @Transactional(readOnly = true)
    public UserStateResponse getUserState(Long userId) {

        // 1. Find the requested user
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with Id: " + userId));

        // 2. Fetch the user's friends
        List<FriendResponse> friends = getFriends(userId);

        // 3. Build the complete user state
        return new UserStateResponse(
                user.getId(),
                user.getName(),
                PresenceStatus.OFFLINE,
                user.getLastSeen(),
                friends
        );
    }

}
