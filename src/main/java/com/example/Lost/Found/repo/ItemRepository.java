
package com.example.Lost.Found.repo;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import com.example.Lost.Found.entity.Item;
import com.example.Lost.Found.entity.User;
import com.example.Lost.Found.enums.ItemStatus;
import com.example.Lost.Found.enums.ItemType;
import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ItemRepository extends JpaRepository<Item, Long>,
        JpaSpecificationExecutor<Item> {

    Page<Item> findByStatus(ItemStatus status, Pageable pageable);

    List<Item> findByPostedByOrderByCreatedAtDesc(User postedBy);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT i FROM Item i WHERE i.id = :id")
    Optional<Item> findByIdForUpdate(@Param("id") Long id);

    @Query("select i from Item i where i.type = :type and i.status = :status " +
            "and i.postedBy.id <> :ownerId and i.eventDate between :from and :to " +
            "order by i.createdAt desc")
    List<Item> findMatchCandidates(@Param("type") ItemType type, @Param("status") ItemStatus status,
                                   @Param("ownerId") Long ownerId,
                                   @Param("from") LocalDate from, @Param("to") LocalDate to,
                                   Pageable pageable);
}
