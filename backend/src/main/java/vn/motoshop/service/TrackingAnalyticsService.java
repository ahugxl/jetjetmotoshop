package vn.motoshop.service;

import java.time.*;
import java.util.*;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

@Service
@PreAuthorize("hasRole('ADMIN')")
public class TrackingAnalyticsService {
  private final MongoTemplate mongo;

  public TrackingAnalyticsService(MongoTemplate mongo) {
    this.mongo = mongo;
  }

  public record Count(Long productId, long views) {}

  public record Keyword(String keyword, long searches) {}

  public record Ctr(long impressions, long clicks, double ctr) {}

  public record Funnel(long view, long addToCart, long checkout, long purchase) {}

  public record Sessions(String day, long sessions) {}

  private Document window(Instant from, Instant to) {
    return new Document("ts", new Document("$gte", Date.from(from)).append("$lt", Date.from(to)));
  }

  private List<Document> aggregate(List<Document> pipeline) {
    return mongo
        .getCollection("user_events")
        .aggregate(pipeline)
        .allowDiskUse(true)
        .into(new ArrayList<>());
  }

  private long number(Document d, String key) {
    return d == null || d.get(key) == null ? 0 : ((Number) d.get(key)).longValue();
  }

  public List<Count> topProducts(Instant from, Instant to, int limit) {
    Document match =
        window(from, to)
            .append("eventType", "PRODUCT_VIEW")
            .append("productId", new Document("$ne", null));
    return aggregate(
            List.of(
                new Document("$match", match),
                new Document(
                    "$group",
                    new Document("_id", "$productId").append("count", new Document("$sum", 1))),
                new Document("$sort", new Document("count", -1).append("_id", 1)),
                new Document("$limit", limit)))
        .stream()
        .map(d -> new Count(((Number) d.get("_id")).longValue(), number(d, "count")))
        .toList();
  }

  public List<Keyword> topKeywords(Instant from, Instant to, int limit) {
    Document match =
        window(from, to)
            .append("eventType", "SEARCH")
            .append("keyword", new Document("$nin", Arrays.asList(null, "")));
    return aggregate(
            List.of(
                new Document("$match", match),
                new Document(
                    "$group",
                    new Document("_id", "$keyword").append("count", new Document("$sum", 1))),
                new Document("$sort", new Document("count", -1).append("_id", 1)),
                new Document("$limit", limit)))
        .stream()
        .map(d -> new Keyword(d.getString("_id"), number(d, "count")))
        .toList();
  }

  public Ctr ctr(Instant from, Instant to) {
    Document match =
        window(from, to)
            .append("eventType", new Document("$in", List.of("RECO_IMPRESSION", "RECO_CLICK")));
    Document group =
        new Document("_id", null)
            .append(
                "impressions",
                sumWhen(new Document("$eq", List.of("$eventType", "RECO_IMPRESSION"))))
            .append("clicks", sumWhen(new Document("$eq", List.of("$eventType", "RECO_CLICK"))));
    List<Document> rows =
        aggregate(List.of(new Document("$match", match), new Document("$group", group)));
    Document d = rows.isEmpty() ? null : rows.getFirst();
    long impressions = number(d, "impressions"), clicks = number(d, "clicks");
    return new Ctr(impressions, clicks, impressions == 0 ? 0 : (double) clicks / impressions);
  }

  private Document ownerSession() {
    return new Document("owner", new Document("$ifNull", List.of("$userId", "$anonymousId")))
        .append("session", "$sessionId");
  }

  private Document sumWhen(Document condition) {
    return new Document("$sum", new Document("$cond", List.of(condition, 1, 0)));
  }

  public Funnel funnel(Instant from, Instant to) {
    Document match =
        window(from, to)
            .append("sessionId", new Document("$ne", null))
            .append(
                "eventType",
                new Document(
                    "$in",
                    List.of(
                        "PRODUCT_VIEW",
                        "ADD_TO_CART",
                        "GUEST_ADD_TO_CART",
                        "CHECKOUT_START",
                        "PURCHASE")));
    ArrayList<Document> branches = new ArrayList<Document>();
    List<String> types = List.of("PRODUCT_VIEW", "ADD_TO_CART", "CHECKOUT_START", "PURCHASE");
    for (int step = 0; step < 4; step++)
      branches.add(
          new Document(
                  "case",
                  new Document(
                      "$and",
                      List.of(
                          new Document("$eq", List.of("$$value", step)),
                          new Document("$eq", List.of("$$this", types.get(step))))))
              .append("then", step + 1));
    Document reduce =
        new Document(
            "$reduce",
            new Document("input", "$events")
                .append("initialValue", 0)
                .append(
                    "in",
                    new Document(
                        "$switch",
                        new Document("branches", branches).append("default", "$$value"))));
    Document group = new Document("_id", null);
    for (int i = 1; i <= 4; i++)
      group.append("s" + i, sumWhen(new Document("$gte", List.of("$stage", i))));
    List<Document> rows =
        aggregate(
            List.of(
                new Document("$match", match),
                new Document(
                    "$set",
                    new Document(
                        "eventType",
                        new Document(
                            "$cond",
                            List.of(
                                new Document("$eq", List.of("$eventType", "GUEST_ADD_TO_CART")),
                                "ADD_TO_CART",
                                "$eventType")))),
                new Document("$sort", new Document("ts", 1).append("_id", 1)),
                new Document(
                    "$group",
                    new Document("_id", ownerSession())
                        .append("events", new Document("$push", "$eventType"))),
                new Document("$project", new Document("stage", reduce)),
                new Document("$group", group)));
    Document d = rows.isEmpty() ? null : rows.getFirst();
    return new Funnel(number(d, "s1"), number(d, "s2"), number(d, "s3"), number(d, "s4"));
  }

  public List<Sessions> sessions(Instant from, Instant to) {
    Document id =
        ownerSession()
            .append(
                "day",
                new Document(
                    "$dateToString",
                    new Document("format", "%Y-%m-%d")
                        .append("date", "$ts")
                        .append("timezone", "Asia/Ho_Chi_Minh")));
    return aggregate(
            List.of(
                new Document(
                    "$match", window(from, to).append("sessionId", new Document("$ne", null))),
                new Document("$group", new Document("_id", id)),
                new Document(
                    "$group",
                    new Document("_id", "$_id.day").append("count", new Document("$sum", 1))),
                new Document("$sort", new Document("_id", 1))))
        .stream()
        .map(d -> new Sessions(d.getString("_id"), number(d, "count")))
        .toList();
  }
}
