package com.lhamacorp.lhamachat.service.message;

import com.lhamacorp.lhamachat.config.MqttConfig;
import org.eclipse.paho.client.mqttv3.MqttAsyncClient;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

class MqttPublisherServiceTest {

    @Test
    void anUnreachableBrokerNeverHoldsAnythingUp() throws Exception {
        MqttConfig config = new MqttConfig();
        MqttAsyncClient client = config.mqttClient("tcp://localhost:1");
        MqttPublisherService publisher = new MqttPublisherService(client, config.mqttConnectOptions("", ""), JsonMapper.shared());

        assertTimeoutPreemptively(Duration.ofSeconds(3), () -> {
            publisher.connect();
            publisher.publish("chat/c1/messages", Map.of("id", "m1"));
            publisher.stop();
        });
    }
}
