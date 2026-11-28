package com.example.Lost.Found.repo;

import com.example.Lost.Found.entity.StoredFile;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface StoredFileRepository extends JpaRepository<StoredFile, String> {
    Optional<StoredFile> findByNameAndPrivateFile(String name, boolean privateFile);

    @Modifying
    @Query("delete from StoredFile f where f.name = :name")
    void deleteByName(@Param("name") String name);
}