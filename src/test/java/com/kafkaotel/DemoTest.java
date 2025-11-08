package com.kafkaotel;

import io.micronaut.configuration.kafka.annotation.KafkaClient;
import io.micronaut.configuration.kafka.annotation.KafkaListener;
import io.micronaut.configuration.kafka.annotation.OffsetReset;
import io.micronaut.configuration.kafka.annotation.Topic;
import io.micronaut.context.annotation.Property;
import io.micronaut.context.annotation.Requires;
import io.micronaut.runtime.EmbeddedApplication;
import io.micronaut.test.extensions.junit5.annotation.MicronautTest;
import io.micronaut.tracing.annotation.NewSpan;
import io.opentelemetry.api.trace.Span;
import jakarta.inject.Inject;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.CountDownLatch;

@MicronautTest
@Property(name = "kafka-otel-test.enabled", value = "true")
class DemoTest {

    @Inject
    EmbeddedApplication<?> application;
    @Inject
    KafkaOtelService kafkaOtelService;

    @Test
    void testItWorks() {
        Assertions.assertTrue(application.isRunning());
        kafkaOtelService.sendKafkaOtel();

        Assertions.assertNotNull(kafkaOtelService.senderTraceId, "Sender should have OTEL trace id");
        Assertions.assertEquals(kafkaOtelService.senderTraceId, kafkaOtelService.receiverTraceId, "Kafka message consumption should have same trace id as sender");
    }
}

@KafkaClient
@Requires(property = "kafka-otel-test.enabled", value = "true")
interface KafkaOtelSender {
    @Topic("kafka-otel")
    void sendKafkaOtel(String message);
}

@KafkaListener(offsetReset = OffsetReset.EARLIEST)
@Requires(property = "kafka-otel-test.enabled", value = "true")
class KafkaOtelService {
    @Inject
    KafkaOtelSender kafkaOtelSender;
    String expectedMessage;
    CountDownLatch latch = new CountDownLatch(1);
    String senderTraceId;
    String receiverTraceId;

    @Topic("kafka-otel")
    public void receiveKafkaOtel(String message) {
        if (message.equals(expectedMessage)) {
            receiverTraceId = Span.current().getSpanContext().getTraceId();
            latch.countDown();
        }
    }

    @NewSpan("kafka-otel-test")
    public void sendKafkaOtel() {
        senderTraceId = Span.current().getSpanContext().getTraceId();
        expectedMessage = "I want to be traced " + UUID.randomUUID();
        kafkaOtelSender.sendKafkaOtel(expectedMessage);
        try {
            latch.await();
        } catch (InterruptedException ignored) {

        }
    }
}
