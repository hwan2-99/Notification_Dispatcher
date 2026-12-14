package com.example.infra.kafka;

public interface KafkaConsumerLagReader {

    KafkaConsumerLagSnapshot read(String consumerGroup, String topic);
}
