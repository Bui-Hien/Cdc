package com.hienbx.cdc.repository;

import com.hienbx.cdc.entity.CustomerDirectory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface CustomerDirectoryRepository extends JpaRepository<CustomerDirectory, Long> {
    Optional<CustomerDirectory> findByEmail(String email);
}
