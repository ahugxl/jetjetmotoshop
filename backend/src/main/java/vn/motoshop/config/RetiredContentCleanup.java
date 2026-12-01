package vn.motoshop.config;

import java.util.*;

import com.mongodb.MongoNamespace;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Component;

@Component
@Order(-100)
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
    name = "app.retired.cleanup-enabled", havingValue = "true")
public class RetiredContentCleanup implements ApplicationRunner {
  private final MongoTemplate mongo;

  public RetiredContentCleanup(MongoTemplate mongo) {
    this.mongo = mongo;
  }

  @Override
  public void run(ApplicationArguments args) {
    if (mongo.collectionExists("articles")) {
      String archive = "retired_articles";
      if (mongo.collectionExists(archive)) archive += "_" + UUID.randomUUID().toString().replace("-", "");
      mongo.getCollection("articles")
          .renameCollection(new MongoNamespace(mongo.getDb().getName(), archive));
    }
    com.mongodb.client.MongoCollection<org.bson.Document> states = mongo.getCollection("setup_state");
    org.bson.Document key = new org.bson.Document("_id", "compact-domain-v18");
    if (states.find(key).first() != null) return;
    retireFields("product_details", List.of("source", "imageSource", "fitments"));
    retireFields("reviews", List.of("replyHistory"));
    states.updateOne(key, new org.bson.Document("$set", new org.bson.Document("completedAt", new java.util.Date())),
        new com.mongodb.client.model.UpdateOptions().upsert(true));
  }

  private void retireFields(String collection, List<String> fields) {
    if (!mongo.collectionExists(collection)) return;
    com.mongodb.client.MongoCollection<org.bson.Document> source = mongo.getCollection(collection);
    List<org.bson.Document> conditions = new ArrayList<>();
    for (String field : fields)
      conditions.add(new org.bson.Document(field, new org.bson.Document("$exists", true)));
    org.bson.Document filter = new org.bson.Document("$or", conditions);
    try (com.mongodb.client.MongoCursor<org.bson.Document> cursor = source.find(filter).iterator()) {
      while (cursor.hasNext()) {
        org.bson.Document old = cursor.next();
        org.bson.Document payload = new org.bson.Document();
        for (String field : fields) if (old.containsKey(field)) payload.put(field, old.get(field));
        org.bson.Document archiveKey = new org.bson.Document("_id", collection + ":" + old.get("_id"));
        mongo.getCollection("retired_feature_data").updateOne(archiveKey,
            new org.bson.Document("$setOnInsert", new org.bson.Document("source", collection)
                .append("sourceId", old.get("_id")).append("payload", payload).append("archivedAt", new java.util.Date())),
            new com.mongodb.client.model.UpdateOptions().upsert(true));
        org.bson.Document unset = new org.bson.Document();
        for (String field : fields) unset.put(field, "");
        org.bson.Document update = new org.bson.Document("$unset", unset);
        if (collection.equals("product_details")) {
          LinkedHashSet<Long> compatible = new LinkedHashSet<Long>();
          if (old.get("compatibleModels") instanceof List<?> ids)
            for (Object id : ids) if (id instanceof Number n) compatible.add(n.longValue());
          if (old.get("fitments") instanceof List<?> fitments)
            for (Object item : fitments) if (item instanceof org.bson.Document fit && fit.get("vehicleId") instanceof Number n)
              compatible.add(n.longValue());
          update.append("$set", new org.bson.Document("compatibleModels", new ArrayList<>(compatible)));
        }
        source.updateOne(new org.bson.Document("_id", old.get("_id")), update);
      }
    }
  }
}
