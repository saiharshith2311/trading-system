package com.trading.platform.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.*;
import org.springframework.kafka.support.serializer.JsonDeserializer;
import org.springframework.kafka.support.serializer.JsonSerializer;

import java.util.HashMap;
import java.util.Map;

/**
 * ═══════════════════════════════════════════════════════════════════════════════
 * KAFKA CONFIGURATION
 * ═══════════════════════════════════════════════════════════════════════════════
 *
 * This class configures Apache Kafka for event-driven communication.
 *
 * INTERVIEW TALKING POINTS:
 * -------------------------
 * 1. "We use Kafka for async order processing - when an order is placed,
 * we publish an event instead of blocking the HTTP request."
 *
 * 2. "Kafka decouples our services - the order service doesn't need to know
 * about analytics, notifications, or audit logging."
 *
 * 3. "We have 3 main topics: orders.placed, orders.matched, trades.executed"
 *
 * 4. "If a consumer fails, Kafka retains the message for replay - we don't
 * lose orders during outages."
 *
 * KEY CONCEPTS:
 * -------------
 * - Producer: Sends messages to Kafka topics
 * - Consumer: Reads messages from topics
 * - Topic: Named stream of messages (like a queue with multiple readers)
 * - Partition: Allows parallel processing of messages
 *
 * ═══════════════════════════════════════════════════════════════════════════════
 */
@Configuration
@Profile("!test")
public class KafkaConfig {

    @Value("${spring.kafka.bootstrap-servers:localhost:9092}")
    private String bootstrapServers;

    // ─────────────────────────────────────────────────────────────────────────────
    // TOPIC DEFINITIONS
    // Topics are like channels - producers write, consumers read
    // ─────────────────────────────────────────────────────────────────────────────

    /**
     * Topic for new order submissions.
     * When a user clicks "Buy" or "Sell", an event goes here.
     */
    @Bean
    public NewTopic ordersPlacedTopic() {
        return TopicBuilder.name("orders.placed")
                .partitions(3) // 3 partitions for parallel processing
                .replicas(1) // 1 replica (would be 3 in production)
                .build();
    }

    /**
     * Topic for matched orders.
     * When buying engine matches orders, events go here.
     */
    @Bean
    public NewTopic ordersMatchedTopic() {
        return TopicBuilder.name("orders.matched")
                .partitions(3)
                .replicas(1)
                .build();
    }

    /**
     * Topic for executed trades.
     * Final trade confirmations publish here.
     */
    @Bean
    public NewTopic tradesExecutedTopic() {
        return TopicBuilder.name("trades.executed")
                .partitions(3)
                .replicas(1)
                .build();
    }

    /**
     * Dead Letter Queue (DLQ) for failed messages.
     * If a message fails processing 3 times, it goes here for investigation.
     */
    @Bean
    public NewTopic deadLetterTopic() {
        return TopicBuilder.name("orders.dlq")
                .partitions(1)
                .replicas(1)
                .build();
    }

    // ─────────────────────────────────────────────────────────────────────────────
    // PRODUCER CONFIGURATION
    // Producers send messages to Kafka topics
    // ─────────────────────────────────────────────────────────────────────────────

    @Bean
    public ProducerFactory<String, Object> producerFactory() {
        Map<String, Object> config = new HashMap<>();

        // Kafka broker address
        config.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);

        // Serialize key as String (e.g., order ID)
        config.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);

        // Serialize value as JSON (our event objects)
        config.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, JsonSerializer.class);

        // Wait for all replicas to acknowledge (data safety)
        // ACKS_CONFIG options:
        // "0" = Fire and forget (fastest, but might lose data)
        // "1" = Leader acknowledged (balanced)
        // "all" = All replicas acknowledged (safest, slowest)
        config.put(ProducerConfig.ACKS_CONFIG, "all");

        // Retry failed sends automatically
        config.put(ProducerConfig.RETRIES_CONFIG, 3);

        return new DefaultKafkaProducerFactory<>(config);
    }

    @Bean
    public KafkaTemplate<String, Object> kafkaTemplate() {
        return new KafkaTemplate<>(producerFactory());
    }

    // ─────────────────────────────────────────────────────────────────────────────
    // CONSUMER CONFIGURATION
    // Consumers read messages from Kafka topics
    // ─────────────────────────────────────────────────────────────────────────────

    @Bean
    public ConsumerFactory<String, Object> consumerFactory() {
        Map<String, Object> config = new HashMap<>();

        config.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);

        // Consumer group - all consumers in same group share the work
        // If one consumer dies, another picks up its partitions
        config.put(ConsumerConfig.GROUP_ID_CONFIG, "trading-group");

        // Deserialize key as String
        config.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);

        // Deserialize value as JSON
        config.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, JsonDeserializer.class);

        // Trust our package for deserialization (security measure)
        config.put(JsonDeserializer.TRUSTED_PACKAGES, "com.trading.platform.event");

        // Start reading from earliest message if no offset saved
        config.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");

        return new DefaultKafkaConsumerFactory<>(config);
    }

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, Object> kafkaListenerContainerFactory() {
        ConcurrentKafkaListenerContainerFactory<String, Object> factory = new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(consumerFactory());
        // Process 3 messages concurrently
        factory.setConcurrency(3);
        return factory;
    }
}
