package vn.motoshop.config;

import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import vn.motoshop.document.AiAuditLog;
import vn.motoshop.document.Cart;
import vn.motoshop.document.ChatConversation;
import vn.motoshop.document.ChatGuest;
import vn.motoshop.document.ProductDetails;
import vn.motoshop.document.Review;
import vn.motoshop.document.TrackingIdentity;
import vn.motoshop.document.TrackingState;
import vn.motoshop.document.UserEvent;
import vn.motoshop.document.UserProfile;

@Configuration
public class MongoIndexes implements SmartInitializingSingleton {
  private final MongoTemplate mongo;

  public MongoIndexes(MongoTemplate mongo) {
    this.mongo = mongo;
  }

  public void afterSingletonsInstantiated() {
    mongo
        .indexOps(UserEvent.class)
        .createIndex(new Index().on("userId", Sort.Direction.ASC).on("ts", Sort.Direction.ASC));
    mongo
        .indexOps(UserEvent.class)
        .createIndex(
            new Index().on("anonymousId", Sort.Direction.ASC).on("ts", Sort.Direction.ASC));
    mongo
        .indexOps(UserEvent.class)
        .createIndex(new Index().on("eventType", Sort.Direction.ASC).on("ts", Sort.Direction.ASC));
    mongo
        .indexOps(UserEvent.class)
        .createIndex(
            new Index().on("ts", Sort.Direction.ASC).expire(java.time.Duration.ofDays(180)));
    mongo
        .indexOps(UserProfile.class)
        .createIndex(new Index().on("userId", Sort.Direction.ASC).unique().sparse());
    mongo
        .indexOps(TrackingIdentity.class)
        .createIndex(new Index().on("userId", Sort.Direction.ASC));
    mongo
        .indexOps(TrackingIdentity.class)
        .createIndex(
            new Index().on("updatedAt", Sort.Direction.ASC).expire(java.time.Duration.ofDays(180)));
    mongo
        .indexOps(TrackingState.class)
        .createIndex(new Index().on("dirty", Sort.Direction.ASC).on("consent", Sort.Direction.ASC));
    mongo.indexOps(Cart.class).createIndex(new Index().on("userId", Sort.Direction.ASC).unique());
    mongo
        .indexOps(Cart.class)
        .createIndex(
            new Index().on("updatedAt", Sort.Direction.ASC).expire(java.time.Duration.ofDays(30)));
    mongo
        .indexOps(Review.class)
        .createIndex(
            new Index().on("productId", Sort.Direction.ASC).on("createdAt", Sort.Direction.DESC));
    mongo
        .indexOps(Review.class)
        .createIndex(
            new Index()
                .on("userId", Sort.Direction.ASC)
                .on("productId", Sort.Direction.ASC)
                .unique());
    mongo
        .indexOps(ChatConversation.class)
        .createIndex(
            new Index().on("owner", Sort.Direction.ASC).on("updatedAt", Sort.Direction.DESC));
    mongo
        .indexOps(ChatConversation.class)
        .createIndex(
            new Index().on("expiresAt", Sort.Direction.ASC).expire(java.time.Duration.ZERO));
    mongo
        .indexOps(ChatGuest.class)
        .createIndex(
            new Index().on("expiresAt", Sort.Direction.ASC).expire(java.time.Duration.ZERO));
    mongo
        .indexOps(AiAuditLog.class)
        .createIndex(
            new Index().on("conversationId", Sort.Direction.ASC).on("ts", Sort.Direction.DESC));
    mongo
        .indexOps(AiAuditLog.class)
        .createIndex(
            new Index().on("expiresAt", Sort.Direction.ASC).expire(java.time.Duration.ZERO));
    // Tạo tường minh vì tự tạo index mặc định có thể bị tắt.
    mongo
        .indexOps(ProductDetails.class)
        .createIndex(new Index().on("productId", Sort.Direction.ASC).unique());
    mongo
        .indexOps(ProductDetails.class)
        .createIndex(new Index().on("compatibleModels", Sort.Direction.ASC));
  }
}
