package com.trading.platform.repository;

import com.trading.platform.entity.Portfolio;
import com.trading.platform.entity.Position;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PositionRepository extends JpaRepository<Position, Long> {

    // Find all positions in a portfolio (user's holdings)
    List<Position> findByPortfolio(Portfolio portfolio);

    // Find all positions for a symbol across all users
    List<Position> findBySymbol(String symbol);

    // Find specific position (one user's holding of one stock) - this returns
    // single result
    Optional<Position> findByPortfolioAndSymbol(Portfolio portfolio, String symbol);
}
