package com.example.Lost.Found.repo;

import com.example.Lost.Found.entity.Notification;
import com.example.Lost.Found.entity.User;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    Page<Notification> findByUserOrderByCreatedAtDescIdDesc(User user, Pageable pageable);
    long countByUserAndSeenFalse(User user);
    Optional<Notification> findByIdAndUser(Long id, User user);

    @Modifying
    @Query("update Notification n set n.seen = true where n.user = :user and n.seen = false")
    int markAllSeen(@Param("user") User user);
}
