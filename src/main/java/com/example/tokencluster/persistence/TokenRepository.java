package com.example.tokencluster.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TokenRepository extends JpaRepository<TokenEntity, String> {

    List<TokenEntity> findByTokenDate(String tokenDate);

    List<TokenEntity> findAllByOrderByTokenKeyDesc();
}
