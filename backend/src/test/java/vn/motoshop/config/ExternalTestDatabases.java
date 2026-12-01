package vn.motoshop.config;

import com.mongodb.ConnectionString;
import com.mongodb.MongoClientSettings;
import com.mongodb.client.*;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoDatabase;
import java.io.BufferedReader;
import java.nio.file.*;
import java.sql.*;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Instant;
import java.util.*;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import org.bson.Document;
import org.springframework.test.context.DynamicPropertyRegistry;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Cloud tests own only freshly-created, marked namespaces. No application credentials in manifests.
 */
public final class ExternalTestDatabases {
  private static String RUN = UUID.randomUUID().toString();
  private static final Map<String, Entry> ENTRIES = new LinkedHashMap<>();
  private static final Set<String> CREATED = new HashSet<>();
  private static final JsonMapper JSON = JsonMapper.builder().build();
  private static Path MANIFEST =
      Path.of("../.cache/test-namespaces", RUN + ".json").toAbsolutePath().normalize();
  private static final Set<String> FORBIDDEN =
      new HashSet<>(Set.of("public", "motoshop", "postgres", "admin", "local", "config"));
  private static String MARKER = "motoshop-test:" + RUN;

  static {
    Runtime.getRuntime()
        .addShutdownHook(
            new Thread(
                () -> {
                  synchronized (ExternalTestDatabases.class) {
                    for (ExternalTestDatabases.Entry entry : ENTRIES.values()) {
                      try {
                        clean(entry);
                      } catch (Exception e) {
                        System.err.println(
                            "Cleanup hook retained "
                                + entry.name
                                + ": "
                                + e.getClass().getSimpleName());
                      }
                    }
                    printRemaining();
                  }
                },
                "motoshop-test-cleanup"));
  }

  private ExternalTestDatabases() {}

  static final class Entry {
    String name;
    boolean sqlCreated, mongoCreated, roleCreated;
    String state = "planned";

    Entry(String name) {
      this.name = name;
    }
  }

  static String required(String name) {
    String value = System.getenv(name);
    if (value == null || value.isBlank()) throw new IllegalStateException("Missing " + name);
    return value;
  }

  private static String q(String identifier) {
    return "\"" + identifier.replace("\"", "\"\"") + "\"";
  }

  private static Connection admin() throws SQLException {
    DriverManager.setLoginTimeout(20);
    return DriverManager.getConnection(
        required("TEST_DB_URL"), required("TEST_DB_USERNAME"), required("TEST_DB_PASSWORD"));
  }

  private static MongoClient mongo() {
    MongoClientSettings settings =
        com.mongodb.MongoClientSettings.builder()
            .applyConnectionString(TestNamespaceGuard.mongo(required("TEST_MONGODB_URI")))
            .applyToClusterSettings(
                b -> b.serverSelectionTimeout(20, java.util.concurrent.TimeUnit.SECONDS))
            .applyToSocketSettings(
                b ->
                    b.connectTimeout(20, java.util.concurrent.TimeUnit.SECONDS)
                        .readTimeout(30, java.util.concurrent.TimeUnit.SECONDS))
            .build();
    return MongoClients.create(settings);
  }

  private static void persist() {
    try {
      Files.createDirectories(MANIFEST.getParent());
      List<Map<String, Object>> rows = new ArrayList<>();
      for (Entry entry : ENTRIES.values()) {
        rows.add(
            Map.of(
                "name",
                entry.name,
                "sqlCreated",
                entry.sqlCreated,
                "mongoCreated",
                entry.mongoCreated,
                "roleCreated",
                entry.roleCreated,
                "state",
                entry.state));
      }
      Path temporary = MANIFEST.resolveSibling(RUN + ".tmp");
      Files.writeString(
          temporary,
          JSON.writeValueAsString(
              Map.of(
                  "runId",
                  RUN,
                  "targetFingerprint",
                  fingerprint(),
                  "updatedAt",
                  Instant.now().toString(),
                  "namespaces",
                  rows)));
      Files.move(temporary, MANIFEST, StandardCopyOption.REPLACE_EXISTING);
    } catch (Exception e) {
      throw new IllegalStateException("Cannot persist test namespace manifest");
    }
  }

  private static void checkApplicationCollision() {
    String testMongoUri = required("TEST_MONGODB_URI");
    TestNamespaceGuard.mongo(testMongoUri);
    // The URI must opt into a test database. Never inherit its application path.
    String appMongo = System.getenv("MOTOSHOP_APP_MONGODB_URI");
    try {
      Properties properties = new Properties();
      Path appFile = Path.of("../.env");
      if (Files.exists(appFile))
        try (BufferedReader input = Files.newBufferedReader(appFile)) {
          properties.load(input);
        }
      if (appMongo == null || appMongo.isBlank()) appMongo = properties.getProperty("MONGODB_URI");
      if (appMongo == null || appMongo.isBlank()) {
        String inheritedMongo = System.getenv("MONGODB_URI");
        if (!Objects.equals(inheritedMongo, required("TEST_MONGODB_URI")))
          appMongo = inheritedMongo;
      }
      String appSql = System.getenv("DB_URL");
      if (appSql == null) appSql = properties.getProperty("DB_URL", "");
      // SQL schema names configured by the application remain forbidden, even with test prefix.
      if (appSql.contains("currentSchema=")) {
        String names = appSql.split("currentSchema=", 2)[1].split("&", 2)[0];
        FORBIDDEN.addAll(
            Arrays.asList(
                java.net.URLDecoder.decode(names, java.nio.charset.StandardCharsets.UTF_8)
                    .split(",")));
      }
    } catch (java.io.IOException ex) {
      throw new IllegalStateException("Cannot read application namespace guard configuration");
    }
    if (appMongo != null && !appMongo.isBlank()) {
      String appDatabase = TestNamespaceGuard.mongoDatabaseName(appMongo);
      if (appDatabase == null)
        throw new IllegalStateException(
            "Application Mongo URI needs an explicit database for collision checks");
      FORBIDDEN.add(appDatabase);
      if (TestNamespaceGuard.mongoIdentity(appMongo).equals(
          TestNamespaceGuard.mongoIdentity(testMongoUri)))
        throw new IllegalArgumentException("Test Mongo URI points to the application database");
    }
  }

  public static synchronized void configure(DynamicPropertyRegistry r, Class<?> owner) {
    if (ENTRIES.containsKey(owner.getName()))
      throw new IllegalStateException("Namespace already configured for test class");
    String base = required("TEST_DB_URL");
    TestNamespaceGuard.sqlUri(base);
    TestNamespaceGuard.mongo(required("TEST_MONGODB_URI"));
    checkApplicationCollision();
    String label = owner.getSimpleName().toLowerCase(Locale.ROOT);
    String name =
        "motoshop_test_"
            + label.substring(0, Math.min(8, label.length()))
            + "_"
            + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    TestNamespaceGuard.namespace(name, FORBIDDEN);
    ExternalTestDatabases.Entry entry = new Entry(name);
    ENTRIES.put(owner.getName(), entry);
    persist(); // Persist intent before any DDL; every created resource carries the same run marker.
    try {
      try (Connection c = admin()) {
        try (Statement check = c.createStatement();
            ResultSet rows =
                check.executeQuery(
                    "select exists (select 1 from pg_extension where extname='vector')")) {
          rows.next();
          if (!rows.getBoolean(1))
            throw new IllegalStateException(
                "Install pgvector explicitly in the test project first; tests will not install a"
                    + " shared extension");
        }
        c.setAutoCommit(false);
        try (Statement s = c.createStatement()) {
          s.setQueryTimeout(30);
          s.execute(
              "CREATE ROLE "
                  + q(name)
                  + " NOLOGIN NOINHERIT NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION"
                  + " NOBYPASSRLS");
          String administrator;
          try (ResultSet rows = s.executeQuery("select current_user")) {
            rows.next();
            administrator = rows.getString(1);
          }
          s.execute("GRANT " + q(name) + " TO " + q(administrator));
          s.execute("COMMENT ON ROLE " + q(name) + " IS '" + MARKER + "'");
          s.execute("CREATE SCHEMA " + q(name) + " AUTHORIZATION " + q(name));
          s.execute("COMMENT ON SCHEMA " + q(name) + " IS '" + MARKER + "'");
          s.execute("REVOKE ALL ON SCHEMA " + q(name) + " FROM PUBLIC");
          s.execute("SET LOCAL ROLE " + q(name));
          // Fail closed if inherited PUBLIC grants allow mutation of application objects.
          try (ResultSet rows =
              s.executeQuery(
                  "select has_schema_privilege(current_user,'public','CREATE') or exists (select 1"
                      + " from pg_tables where schemaname='public' and"
                      + " has_table_privilege(current_user,quote_ident(schemaname)||'.'||quote_ident(tablename),'INSERT,UPDATE,DELETE,TRUNCATE,REFERENCES,TRIGGER'))")) {
            rows.next();
            if (rows.getBoolean(1))
              throw new IllegalStateException(
                  "Test role can mutate public objects; refusing test startup");
          }
          c.commit();
        } catch (Exception e) {
          c.rollback();
          throw e;
        }
      }
      entry.sqlCreated = true;
      entry.roleCreated = true;
      CREATED.add(name);
      persist();
      try (MongoClient client = mongo()) {
        if (client.listDatabaseNames().into(new ArrayList<>()).contains(name))
          throw new IllegalStateException(
              "Generated Mongo database already exists; refusing to claim it");
        MongoDatabase database = client.getDatabase(name);
        database.createCollection("_motoshop_test_owner");
        // Before marking, persist creation so failures remain visible in the manifest.
        entry.mongoCreated = true;
        persist();
        database
            .getCollection("_motoshop_test_owner")
            .insertOne(new Document("_id", RUN).append("marker", MARKER));
      }
      entry.state = "active";
      persist();
    } catch (Exception e) {
      entry.state = "setup-failed";
      try {
        recoverMarkers(entry);
      } finally {
        try {
          clean(entry);
        } finally {
          printRemaining();
        }
      }
      throw new IllegalStateException(
          "Isolated test setup failed: "
              + e.getClass().getSimpleName()
              + (e instanceof SQLException sql ? " SQLState=" + sql.getSQLState() : "")
              + "; see namespace manifest, credentials are not logged");
    }
    String url =
        base + (base.contains("?") ? "&" : "?") + "currentSchema=" + name + ",public,extensions";
    r.add("spring.datasource.url", () -> url);
    r.add("spring.datasource.username", () -> required("TEST_DB_USERNAME"));
    r.add("spring.datasource.password", () -> required("TEST_DB_PASSWORD"));
    r.add("spring.datasource.hikari.maximum-pool-size", () -> 5);
    r.add("spring.datasource.hikari.connection-init-sql", () -> "SET ROLE " + q(name));
    r.add("spring.flyway.url", () -> url);
    r.add("spring.flyway.user", () -> required("TEST_DB_USERNAME"));
    r.add("spring.flyway.password", () -> required("TEST_DB_PASSWORD"));
    r.add("spring.flyway.init-sqls", () -> "SET ROLE " + q(name));
    r.add("spring.flyway.default-schema", () -> name);
    r.add("spring.flyway.schemas", () -> name);
    r.add("spring.flyway.placeholders.vectorDimensions", () -> 1024);
    r.add("spring.jpa.properties.hibernate.default_schema", () -> name);
    r.add("spring.ai.vectorstore.pgvector.schema-name", () -> name);
    String mongoUri = TestNamespaceGuard.mongoDatabaseUri(required("TEST_MONGODB_URI"), name);
    // application.properties resolves spring.mongodb.uri from MONGODB_URI.
    // Override both keys so an imported application .env can never route tests to Atlas.
    r.add("MONGODB_URI", () -> mongoUri);
    r.add(
        "spring.mongodb.uri", () -> mongoUri);
    r.add("spring.mongodb.database", () -> name);
    r.add("app.tracking.seed-demo-events", () -> false);
    r.add("app.tracking.scheduling-enabled", () -> false);
    r.add("spring.config.import", () -> "");
    r.add("spring.ai.model.chat", () -> "none");
    System.out.println("Cloud test namespace: " + name + "; manifest=" + MANIFEST);
  }

  public static synchronized void cleanup(Class<?> owner) {
    ExternalTestDatabases.Entry entry = ENTRIES.get(owner.getName());
    try {
      if (entry != null) clean(entry);
    } finally {
      printRemaining();
    }
    if (entry != null && (entry.sqlCreated || entry.mongoCreated || entry.roleCreated))
      throw new IllegalStateException("Test namespace cleanup incomplete; consult manifest");
  }

  private static void clean(Entry entry) {
    if (!entry.sqlCreated && !entry.mongoCreated && !entry.roleCreated) return;
    TestNamespaceGuard.namespace(entry.name, FORBIDDEN);
    if (!CREATED.contains(entry.name))
      throw new IllegalStateException("Refusing cleanup outside current run");
    if (entry.mongoCreated)
      try (MongoClient client = mongo()) {
        MongoDatabase database = client.getDatabase(entry.name);
        Document marker =
            database.getCollection("_motoshop_test_owner").find(new Document("_id", RUN)).first();
        TestNamespaceGuard.owned(
            entry.name,
            FORBIDDEN,
            CREATED,
            RUN,
            marker == null ? null : marker.getString("marker"));
        database.drop();
        entry.mongoCreated = false;
        persist();
      } catch (Exception e) {
        System.err.println(
            "Cleanup retained Mongo " + entry.name + ": " + e.getClass().getSimpleName());
      }
    if (entry.sqlCreated)
      try (Connection c = admin();
          PreparedStatement query =
              c.prepareStatement(
                  "select obj_description(oid, 'pg_namespace') from pg_namespace where"
                      + " nspname=?")) {
        query.setString(1, entry.name);
        try (ResultSet rows = query.executeQuery()) {
          if (rows.next()) {
            TestNamespaceGuard.owned(entry.name, FORBIDDEN, CREATED, RUN, rows.getString(1));
            try (Statement s = c.createStatement()) {
              s.setQueryTimeout(30);
              s.execute("DROP SCHEMA " + q(entry.name) + " CASCADE");
            }
          }
        }
        entry.sqlCreated = false;
        persist();
      } catch (Exception e) {
        System.err.println(
            "Cleanup retained SQL " + entry.name + ": " + e.getClass().getSimpleName());
      }
    if (entry.roleCreated && !entry.sqlCreated)
      try (Connection c = admin();
          PreparedStatement query =
              c.prepareStatement(
                  "select shobj_description(oid, 'pg_authid') from pg_roles where rolname=?")) {
        query.setString(1, entry.name);
        try (ResultSet rows = query.executeQuery()) {
          if (rows.next()) {
            TestNamespaceGuard.owned(entry.name, FORBIDDEN, CREATED, RUN, rows.getString(1));
            try (Statement s = c.createStatement()) {
              s.setQueryTimeout(30);
              s.execute("DROP ROLE " + q(entry.name));
            }
          }
        }
        entry.roleCreated = false;
        persist();
      } catch (Exception e) {
        System.err.println(
            "Cleanup retained role " + entry.name + ": " + e.getClass().getSimpleName());
      }
    entry.state =
        entry.sqlCreated || entry.mongoCreated || entry.roleCreated
            ? "cleanup-incomplete"
            : "cleaned";
    persist();
  }

  private static void printRemaining() {
    List<String> left =
        ENTRIES.values().stream()
            .filter(e -> e.sqlCreated || e.mongoCreated || e.roleCreated)
            .map(
                e ->
                    e.name
                        + "[sql="
                        + e.sqlCreated
                        + ",mongo="
                        + e.mongoCreated
                        + ",role="
                        + e.roleCreated
                        + "]")
            .toList();
    System.out.println("Remaining test namespaces: " + left + "; manifest=" + MANIFEST);
  }

  private static String fingerprint() {
    try {
      String identity =
          TestNamespaceGuard.sqlIdentity(required("TEST_DB_URL"), required("TEST_DB_USERNAME"))
              + "|"
              + new TreeSet<>(TestNamespaceGuard.mongo(required("TEST_MONGODB_URI")).getHosts());
      return HexFormat.of()
          .formatHex(
              java.security.MessageDigest.getInstance("SHA-256")
                  .digest(identity.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    } catch (java.security.NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  /** Explicit recovery of a single prior run, never a prefix scan or broad DROP. */
  public static synchronized void cleanupRecordedManifest(Path path) throws Exception {
    if (!ENTRIES.isEmpty()) throw new IllegalStateException("Cleanup must run in a fresh test JVM");
    JsonNode saved = JSON.readTree(Files.readString(path));
    String id = saved.path("runId").asText();
    UUID.fromString(id);
    if (!fingerprint().equals(saved.path("targetFingerprint").asText()))
      throw new IllegalArgumentException(
          "Manifest target differs from current TEST_* configuration");
    checkApplicationCollision();
    // Validate every record before making any mutation.
    for (JsonNode node : saved.path("namespaces"))
      TestNamespaceGuard.namespace(node.path("name").asText(), FORBIDDEN);
    RUN = id;
    MARKER = "motoshop-test:" + id;
    MANIFEST = path.toAbsolutePath().normalize();
    for (JsonNode node : saved.path("namespaces")) {
      ExternalTestDatabases.Entry entry = new Entry(node.path("name").asText());
      entry.sqlCreated = node.path("sqlCreated").asBoolean();
      entry.mongoCreated = node.path("mongoCreated").asBoolean();
      entry.roleCreated = node.path("roleCreated").asBoolean();
      entry.state = node.path("state").asText();
      ENTRIES.put(entry.name, entry);
      CREATED.add(entry.name);
    }
    for (ExternalTestDatabases.Entry entry : ENTRIES.values()) {
      recoverMarkers(entry);
      clean(entry);
    }
    printRemaining();
    if (ENTRIES.values().stream().anyMatch(e -> e.sqlCreated || e.mongoCreated || e.roleCreated))
      throw new IllegalStateException("Recovery left namespaces; see manifest and cleanup output");
  }

  private static void recoverMarkers(Entry entry) {
    // Handles a lost connection after commit but before the manifest flag was updated.
    try (Connection c = admin();
        PreparedStatement s =
            c.prepareStatement(
                "select obj_description(oid,'pg_namespace') from pg_namespace where nspname=?")) {
      s.setString(1, entry.name);
      try (ResultSet rows = s.executeQuery()) {
        if (rows.next() && MARKER.equals(rows.getString(1))) {
          entry.sqlCreated = true;
          CREATED.add(entry.name);
        }
      }
      try (PreparedStatement role =
          c.prepareStatement(
              "select shobj_description(oid,'pg_authid') from pg_roles where rolname=?")) {
        role.setString(1, entry.name);
        try (ResultSet rows = role.executeQuery()) {
          if (rows.next() && MARKER.equals(rows.getString(1))) {
            entry.roleCreated = true;
            CREATED.add(entry.name);
          }
        }
      }
    } catch (Exception e) {
      System.err.println("Ownership recovery SQL unavailable: " + entry.name);
    }
    try (MongoClient client = mongo()) {
      Document row =
          client
              .getDatabase(entry.name)
              .getCollection("_motoshop_test_owner")
              .find(new Document("_id", RUN))
              .first();
      if (row != null && MARKER.equals(row.getString("marker"))) {
        entry.mongoCreated = true;
        CREATED.add(entry.name);
      }
    } catch (Exception e) {
      System.err.println("Ownership recovery Mongo unavailable: " + entry.name);
    }
    persist();
  }
}
