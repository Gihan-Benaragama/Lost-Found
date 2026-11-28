package com.example.Lost.Found.repo;

import com.example.Lost.Found.entity.ItemMatch;
import com.example.Lost.Found.entity.Item;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ItemMatchRepository extends JpaRepository<ItemMatch, Long> {
    @Query("select m from ItemMatch m join fetch m.lostItem join fetch m.foundItem " +
            "where m.lostItem = :item or m.foundItem = :item")
    List<ItemMatch> findAllFor(@Param("item") Item item);

    @Modifying(flushAutomatically = true)
    @Query("delete from ItemMatch m where m.lostItem.id = :id or m.foundItem.id = :id")
    void deleteAllFor(@Param("id") Long id);
}