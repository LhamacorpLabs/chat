package com.lhamacorp.lhamachat.support;

import com.mongodb.client.MongoClients;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.testcontainers.mongodb.MongoDBContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * A MongoDB container shared by the repository tests, started on first use. Set
 * MONGO_TEST_IMAGE to pull the image from another registry.
 */
public final class MongoTestDatabase {

    private static MongoDBContainer container;

    private MongoTestDatabase() {
    }

    public static synchronized MongoTemplate newTemplate(String database) {
        if (container == null) {
            String image = System.getenv().getOrDefault("MONGO_TEST_IMAGE", "mongo:7");
            container = new MongoDBContainer(DockerImageName.parse(image).asCompatibleSubstituteFor("mongo"));
            container.start();
        }
        // Same construction as MongoConfig, so documents are mapped the way the app maps them.
        return new MongoTemplate(MongoClients.create(container.getConnectionString()), database);
    }
}
