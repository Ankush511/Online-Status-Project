package com.userfriends.onlinestatus.repository;

import com.userfriends.onlinestatus.entity.Friendship;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FriendshipRepository
        extends JpaRepository<Friendship, Long> {

    boolean existsByUser1_IdAndUser2_Id(
            Long user1Id,
            Long user2Id
    );

    @EntityGraph(attributePaths = {"user1", "user2"})
    List<Friendship> findAllByUser1_IdOrUser2_Id(
            Long user1Id,
            Long user2Id
    );
}