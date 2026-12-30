package com.lhamacorp.lhamachat.config;

import org.eclipse.paho.client.mqttv3.MqttAsyncClient;
import org.eclipse.paho.client.mqttv3.MqttConnectOptions;
import org.eclipse.paho.client.mqttv3.MqttException;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.UUID;

@Configuration
public class MqttConfig {

    // Messages the broker hasn't confirmed yet; the default of 10 is a burst in one busy chat.
    private static final int MAX_IN_FLIGHT = 1000;

    /** Not connected yet: MqttPublisherService does that, so the app also starts without a broker. */
    @Bean
    public MqttAsyncClient mqttClient(@Value("${mqtt.broker}") String broker) throws MqttException {
        String uniqueClientId = "chat-server-" + UUID.randomUUID().toString().substring(0, 8);
        return new MqttAsyncClient(broker, uniqueClientId, new MemoryPersistence());
    }

    @Bean
    public MqttConnectOptions mqttConnectOptions(@Value("${mqtt.username:}") String username,
                                                 @Value("${mqtt.password:}") String password) {
        MqttConnectOptions options = new MqttConnectOptions();
        options.setAutomaticReconnect(true);
        options.setCleanSession(true);
        options.setConnectionTimeout(10);
        options.setMaxInflight(MAX_IN_FLIGHT);

        if (!username.isBlank()) {
            options.setUserName(username);
            options.setPassword(password.toCharArray());
        }
        return options;
    }
}
