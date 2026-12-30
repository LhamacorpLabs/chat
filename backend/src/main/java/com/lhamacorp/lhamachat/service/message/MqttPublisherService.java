package com.lhamacorp.lhamachat.service.message;

import jakarta.annotation.PreDestroy;
import org.eclipse.paho.client.mqttv3.MqttAsyncClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * Tells connected clients about a change right away. This never waits for the broker, and nothing
 * depends on it: clients that hear nothing fetch the change themselves.
 */
@Service
public class MqttPublisherService {

    private static final Logger log = LoggerFactory.getLogger(MqttPublisherService.class);
    private static final Duration RETRY = Duration.ofSeconds(5);

    private final MqttAsyncClient mqttClient;
    private final MqttConnectOptions options;
    private final ObjectMapper objectMapper;
    private volatile Thread connecting;

    public MqttPublisherService(MqttAsyncClient mqttClient, MqttConnectOptions options, ObjectMapper objectMapper) {
        this.mqttClient = mqttClient;
        this.options = options;
        this.objectMapper = objectMapper;
    }

    // The client reconnects by itself, but only after it has been connected once.
    @EventListener(ApplicationReadyEvent.class)
    public void connect() {
        connecting = Thread.ofVirtual().name("mqtt-connect").start(() -> {
            while (!Thread.currentThread().isInterrupted()) {
                try {
                    mqttClient.connect(options).waitForCompletion();
                    log.info("Connected to the MQTT broker");
                    return;
                } catch (MqttException e) {
                    log.warn("Could not connect to the MQTT broker, trying again: {}", e.getMessage());
                }
                try {
                    Thread.sleep(RETRY);
                } catch (InterruptedException e) {
                    return;
                }
            }
        });
    }

    public void publish(String topic, Object payload) {
        try {
            mqttClient.publish(topic, objectMapper.writeValueAsString(payload).getBytes(StandardCharsets.UTF_8), 1, false);
        } catch (MqttException e) {
            log.warn("Could not publish to {}: {}", topic, e.getMessage());
        }
    }

    @PreDestroy
    void stop() {
        if (connecting != null) {
            connecting.interrupt();
        }
        try {
            mqttClient.disconnectForcibly(1000, 1000);
            mqttClient.close(true);
        } catch (MqttException e) {
            log.debug("Could not disconnect from the MQTT broker", e);
        }
    }
}
