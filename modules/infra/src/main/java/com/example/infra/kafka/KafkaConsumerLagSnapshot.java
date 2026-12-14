package com.example.infra.kafka;

public record KafkaConsumerLagSnapshot(
        long totalLag,
        long maxPartitionLag,
        int partitionCount
) {
}
