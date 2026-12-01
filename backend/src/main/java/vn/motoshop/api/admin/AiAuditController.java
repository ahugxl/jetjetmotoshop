package vn.motoshop.api.admin;

import java.util.*;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import vn.motoshop.document.AiAuditLog;

@RestController
@RequestMapping("/api/admin/ai/audit")
@PreAuthorize("hasRole('ADMIN')")
public class AiAuditController {
  private final MongoTemplate mongo;
  private final JdbcTemplate db;

  public AiAuditController(MongoTemplate mongo, JdbcTemplate db) {
    this.mongo = mongo;
    this.db = db;
  }

  @GetMapping
  public Object list(@RequestParam(defaultValue = "0") int page) {
    if (page < 0 || page > 10000) throw new IllegalArgumentException("Trang không hợp lệ");
    return mongo
        .find(
            new Query().with(Sort.by("ts").descending()).skip((long) page * 30).limit(30),
            AiAuditLog.class)
        .stream()
        .map(
            log -> {
              LinkedHashMap<String, Object> row = new LinkedHashMap<String, Object>();
              row.put("id", log.getId());
              row.put("conversationId", log.getConversationId());
              row.put("outcome", log.getOutcome());
              row.put("tools", log.getTools());
              row.put("sources", log.getSources());
              row.put("latencyMs", log.getLatencyMs());
              row.put("ts", log.getTs());
              row.put(
                  "drafts",
                  db.queryForList(
                      "select id,created_at,expires_at,cancelled_at,confirmed_order_id from"
                          + " chat_order_draft where conversation_id=? order by created_at desc",
                      log.getConversationId()));
              return row;
            })
        .toList();
  }
}
