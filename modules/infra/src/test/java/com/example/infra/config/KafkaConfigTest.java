package com.example.infra.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.apache.kafka.clients.admin.NewTopic;
import org.junit.jupiter.api.Test;

class KafkaConfigTest {

    @Test
    void 설정한_파티션_수로_알림_토픽을_생성한다() {
        NewTopic topic = new KafkaConfig(15).notificationRequestedTopic();

        assertThat(topic.name()).isEqualTo(KafkaConfig.NOTIFICATION_REQUESTED_TOPIC);
        assertThat(topic.numPartitions()).isEqualTo(15);
        assertThat(topic.replicationFactor()).isEqualTo((short) 1);
    }

    @Test
    void 실패_분석_요청과_완료_토픽을_생성한다() {
        KafkaConfig kafkaConfig = new KafkaConfig(7);

        assertThat(kafkaConfig.failureAnalysisRequestedTopic().name())
                .isEqualTo(KafkaConfig.FAILURE_ANALYSIS_REQUESTED_TOPIC);
        assertThat(kafkaConfig.failureAnalysisRequestedTopic().numPartitions()).isEqualTo(7);
        assertThat(kafkaConfig.failureAnalysisCompletedTopic().name())
                .isEqualTo(KafkaConfig.FAILURE_ANALYSIS_COMPLETED_TOPIC);
        assertThat(kafkaConfig.failureAnalysisCompletedTopic().numPartitions()).isEqualTo(7);
    }

    @Test
    void 파티션_수는_1_이상이어야_한다() {
        assertThatThrownBy(() -> new KafkaConfig(0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Kafka 알림 토픽 파티션 수는 1 이상이어야 합니다.");
    }
}
