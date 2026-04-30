package com.algotrading.selector.repository;

import com.algotrading.selector.entity.ScoringRunEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface ScoringRunRepository extends JpaRepository<ScoringRunEntity, Long> {

    List<ScoringRunEntity> findTop10ByOrderByRunAtDesc();

    List<ScoringRunEntity> findByRunAtBetweenOrderByRunAtDesc(LocalDateTime from, LocalDateTime to);
}
