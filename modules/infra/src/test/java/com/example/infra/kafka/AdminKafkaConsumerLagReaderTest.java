package com.example.infra.kafka;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.example.infra.config.NotificationKafkaLagProperties;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.kafka.clients.admin.Admin;
import org.apache.kafka.clients.admin.DescribeTopicsResult;
import org.apache.kafka.clients.admin.ListConsumerGroupOffsetsResult;
import org.apache.kafka.clients.admin.ListOffsetsResult;
import org.apache.kafka.clients.admin.ListOffsetsResult.ListOffsetsResultInfo;
import org.apache.kafka.clients.admin.TopicDescription;
import org.apache.kafka.clients.consumer.OffsetAndMetadata;
import org.apache.kafka.common.KafkaFuture;
import org.apache.kafka.common.Node;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.TopicPartitionInfo;
import org.junit.jupiter.api.Test;

class AdminKafkaConsumerLagReaderTest {

    @Test
    void 최신_오프셋에서_커밋_오프셋을_빼_lag를_계산한다() {
        Admin admin = mock(Admin.class);
        String topic = "notification.requested.v1";
        TopicPartition partition0 = new TopicPartition(topic, 0);
        TopicPartition partition1 = new TopicPartition(topic, 1);

        DescribeTopicsResult describeResult = mock(DescribeTopicsResult.class);
        TopicDescription description = new TopicDescription(topic, false, List.of(
                partitionInfo(0),
                partitionInfo(1)
        ));
        when(admin.describeTopics(anyCollection())).thenReturn(describeResult);
        when(describeResult.allTopicNames()).thenReturn(KafkaFuture.completedFuture(Map.of(topic, description)));

        ListConsumerGroupOffsetsResult groupOffsetsResult = mock(ListConsumerGroupOffsetsResult.class);
        when(admin.listConsumerGroupOffsets("notification-service")).thenReturn(groupOffsetsResult);
        when(groupOffsetsResult.partitionsToOffsetAndMetadata()).thenReturn(KafkaFuture.completedFuture(Map.of(
                partition0, new OffsetAndMetadata(90),
                partition1, new OffsetAndMetadata(150)
        )));

        ListOffsetsResult listOffsetsResult = new ListOffsetsResult(Map.of(
                partition0, KafkaFuture.completedFuture(offset(100)),
                partition1, KafkaFuture.completedFuture(offset(200))
        ));
        when(admin.listOffsets(anyMap())).thenReturn(listOffsetsResult);
        AdminKafkaConsumerLagReader reader = new AdminKafkaConsumerLagReader(
                admin,
                new NotificationKafkaLagProperties(100, 500, Duration.ofSeconds(1))
        );

        KafkaConsumerLagSnapshot snapshot = reader.read("notification-service", topic);

        assertThat(snapshot.totalLag()).isEqualTo(60);
        assertThat(snapshot.maxPartitionLag()).isEqualTo(50);
        assertThat(snapshot.partitionCount()).isEqualTo(2);
    }

    private TopicPartitionInfo partitionInfo(int partition) {
        Node leader = new Node(1, "localhost", 9092);
        return new TopicPartitionInfo(partition, leader, List.of(leader), List.of(leader));
    }

    private ListOffsetsResultInfo offset(long offset) {
        return new ListOffsetsResultInfo(offset, -1, Optional.empty());
    }
}
