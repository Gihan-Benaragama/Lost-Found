package com.example.Lost.Found.repo;

import com.example.Lost.Found.entity.Claim;
import com.example.Lost.Found.entity.Item;
import com.example.Lost.Found.entity.User;
import com.example.Lost.Found.enums.ClaimStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ClaimRepository extends JpaRepository<Claim, Long> {
    List<Claim> findByItemAndClaimerOrderByCreatedAtDesc(Item item, User claimer);
    List<Claim> findByClaimerOrderByCreatedAtDesc(User claimer);
    List<Claim> findByClaimerAndItemIdOrderByCreatedAtDesc(User claimer, Long itemId);
    List<Claim> findByItemAndStatus(Item item, ClaimStatus status);

    List<Claim> findByItem_PostedByAndStatusInOrderByCreatedAtDesc(User finder, Collection<ClaimStatus> statuses);
    List<Claim> findByStatusInOrderByCreatedAtDesc(Collection<ClaimStatus> statuses);
    long countByItem_PostedByAndStatus(User finder, ClaimStatus status);
    long countByStatus(ClaimStatus status);

    @Query("select c.item.id from Claim c where c.id = :id")
    Optional<Long> findItemIdById(@Param("id") Long id);
}
