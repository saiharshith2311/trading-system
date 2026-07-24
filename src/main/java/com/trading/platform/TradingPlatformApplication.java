package com.trading.platform;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Main entry point for the Real-Time Trading Platform application.
 * 
 * @SpringBootApplication combines three annotations:
 *                        1. @Configuration - Allows defining @Bean methods
 *                        2. @EnableAutoConfiguration - Auto-configures based on
 *                        classpath dependencies
 *                        3. @ComponentScan - Scans this package and
 *                        sub-packages for Spring components
 * 
 *                        When this application starts, Spring Boot will:
 *                        1. Start the embedded Tomcat server
 *                        2. Scan for
 *                        all @Component, @Service, @Repository, @Controller
 *                        classes
 *                        3. Create beans and wire dependencies automatically
 *                        4. Start the application context
 */
@SpringBootApplication

public class TradingPlatformApplication {

    public static void main(String[] args) {
        // SpringApplication.run() boots up the entire Spring context
        // It returns the ApplicationContext which contains all beans
        SpringApplication.run(TradingPlatformApplication.class, args);

        System.out.println("""

                ╔══════════════════════════════════════════════════════════════╗
                ║     🚀 REAL-TIME TRADING PLATFORM STARTED SUCCESSFULLY! 🚀   ║
                ╠══════════════════════════════════════════════════════════════╣
                ║  API Documentation: http://localhost:8081/api/swagger-ui.html║
                ║  Health Check:      http://localhost:8081/api/actuator/health║
                ╚══════════════════════════════════════════════════════════════╝
                """);
    }
}
