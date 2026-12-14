package com.example.infra.kafka;

import com.example.infra.config.NotificationKafkaLagProperties;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.ListOffsetsResult.ListOffsetsResultInfo;
import org.apache.kafka.clients.admin.OffsetSpec;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.common.TopicPartition;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "notification.kafka.lag", name = "enabled", havingValue = "true", matchIfMissing = true)
public class AdminKafkaConsumerLagReader implements KafkaConsumerLagReader {

    private final Admin admin;
    private final NotificationKafkaLagProperties properties;

    public AdminKafkaConsumerLagReader(Admin notificationLagAdminClient, NotificationKafkaLagProperties properties) {
        this.admin = notificationLagAdminClient;
        this.properties = properties;
    }

    @Override
    public KafkaConsumerLagSnapshot read(String consumerGroup, String topic) {
        try {
            long timeoutMillis = properties.requestTimeout().toMillis();
            List<TopicPartition> partitions = admin.describeTopics(List.of(topic))
                    .allTopicNames()
                    .get(timeoutMillis, TimeUnit.MILLISECONDS)
                    .get(topic)
                    .partitions()
                    .stream()
                    .map(partition -> new TopicPartition(topic, partition.partition()))
                    .toList();
            Map<TopicPartition, OffsetAndMetadata> committedOffsets = admin.listConsumerGroupOffsets(consumerGroup)
                    .partitionsToOffsetAndMetadata()
                    .get(timeoutMillis, TimeUnit.MILLISECONDS);
            Map<TopicPartition, OffsetSpec> latestOffsetRequest = partitions.stream()
                    .collect(Collectors.toMap(Function.identity(), ignored -> OffsetSpec.latest()));
            Map<TopicPartition, ListOffsetsResultInfo> latestOffsets = admin.listOffsets(latestOffsetRequest)
                    .all()
                    .get(timeoutMillis, TimeUnit.MILLISECONDS);
            Map<TopicPartition, OffsetSpec> earliestOffsetRequest = partitions.stream()
                    .filter(partition -> !committedOffsets.containsKey(partition))
                    .collect(Collectors.toMap(Function.identity(), ignored -> OffsetSpec.earliest()));
            Map<TopicPartition, ListOffsetsResultInfo> earliestOffsets = earliestOffsetRequest.isEmpty()
                    ? Map.of()
                    : admin.listOffsets(earliestOffsetRequest).all().get(timeoutMillis, TimeUnit.MILLISECONDS);

            long totalLag = 0;
            long maxPartitionLag = 0;
            for (TopicPartition partition : partitions) {
                long latestOffset = latestOffsets.get(partition).offset();
                OffsetAndMetadata committed = committedOffsets.get(partition);
                long committedOffset = committed == null ? earliestOffsets.get(partition).offset() : committed.offset();
                long lag = Math.max(0, latestOffset - committedOffset);
                totalLag += lag;
                maxPartitionLag = Math.max(maxPartitionLag, lag);
            }
            return new KafkaConsumerLagSnapshot(totalLag, maxPartitionLag, partitions.size());
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Kafka Consumer lag 조회가 중단되었습니다.", exception);
        } catch (Exception exception) {
            throw new IllegalStateException("Kafka Consumer lag를 조회할 수 없습니다.", exception);
        }
    }
}
