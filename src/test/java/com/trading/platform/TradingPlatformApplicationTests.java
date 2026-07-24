package com.trading.platform;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

/**
 * ═══════════════════════════════════════════════════════════════════════════════
 * APPLICATION CONTEXT LOAD TEST
 * ═══════════════════════════════════════════════════════════════════════════════
 * 
 * This is the most basic test - it verifies that:
 * 1. Spring Boot application can start
 * 2. All beans can be created and wired correctly
 * 3. There are no configuration errors
 * 
 * ANNOTATIONS EXPLAINED:
 * 
 * @SpringBootTest
 *                 - Tells JUnit this is a Spring Boot test
 *                 - Starts the full application context
 *                 - Loads all beans, configurations, etc.
 * 
 *                 @ActiveProfiles("test")
 *                 - Uses application-test.yml configuration
 *                 - This gives us H2 in-memory database instead of PostgreSQL
 * 
 * @DisplayName
 *              - Human-readable test name (shown in test reports)
 * 
 *              ═══════════════════════════════════════════════════════════════════════════════
 */
@SpringBootTest
@ActiveProfiles("test")
@DisplayName("Trading Platform - Application Context Tests")
class TradingPlatformApplicationTests {

    /**
     * Test that the Spring application context loads successfully.
     * 
     * This test will FAIL if:
     * - Any bean cannot be created
     * - Any required dependency is missing
     * - Any configuration is invalid
     * - Any database connection fails
     * 
     * This is often called a "smoke test" - a quick check that
     * nothing is fundamentally broken.
     */
    @Test
    @DisplayName("Application context should load successfully")
    void contextLoads() {
        // If we reach here without exceptions, the context loaded successfully!
        // This empty test body is intentional - the test passes if no exception is
        // thrown
        System.out.println("✅ Application context loaded successfully!");
    }
}
