package com.trading.platform.repository;

import com.trading.platform.entity.Portfolio;
import com.trading.platform.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface PortfolioRepository extends JpaRepository<Portfolio, Long> {

  // Find portfolio by user entity
  Optional<Portfolio> findByUser(User user);

  // Find portfolio by user ID (useful when you only have the ID)
  Optional<Portfolio> findByUserId(Long userId);
}
