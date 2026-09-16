package com.lhamacorp.lhamachat.config;

import com.lhamacorp.lhamachat.client.SecretsClient;
import com.mongodb.ConnectionString;
import com.mongodb.MongoClientSettings;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.mongodb.core.MongoTemplate;

@Configuration
public class MongoConfig {

    private static final int MAX_CONNECTION_POOL_SIZE = 10;

    private record MongoSecret(String connection) {
    }

    @Value("${secrets.mongo}")
    private String mongoSecretName;

    @Bean
    public MongoClient mongoClient(SecretsClient secrets) {
        String uri = secrets.fetch(mongoSecretName, MongoSecret.class).connection();
        MongoClientSettings settings = MongoClientSettings.builder()
                .applyConnectionString(new ConnectionString(uri))
                .applyToConnectionPoolSettings(builder -> builder.maxSize(MAX_CONNECTION_POOL_SIZE))
                .build();
        return MongoClients.create(settings);
    }

    @Bean
    public MongoTemplate mongoTemplate(MongoClient mongoClient) {
        return new MongoTemplate(mongoClient, "chat-server");
    }

}
