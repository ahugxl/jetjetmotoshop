package vn.motoshop.config;

import java.util.*;
import java.util.ArrayList;
import org.junit.jupiter.api.extension.*;

/** Missing opt-in is an explicit skip; invalid supplied configuration is an error, never a skip. */
public class CloudDatabaseExtension implements ExecutionCondition, AfterAllCallback {
  @Override
  public ConditionEvaluationResult evaluateExecutionCondition(ExtensionContext context) {
    ArrayList<String> missing = new ArrayList<String>();
    for (String key :
        List.of("TEST_DB_URL", "TEST_DB_USERNAME", "TEST_DB_PASSWORD", "TEST_MONGODB_URI"))
      if (System.getenv(key) == null || System.getenv(key).isBlank()) missing.add(key);
    if (missing.isEmpty())
      return ConditionEvaluationResult.enabled("Explicit cloud test configuration supplied");
    String reason =
        "Cloud integration skipped; missing "
            + String.join(", ", missing)
            + ". No Docker or application database fallback.";
    if (context.getTestMethod().isEmpty()) System.out.println(reason);
    return ConditionEvaluationResult.disabled(reason);
  }

  @Override
  public void afterAll(ExtensionContext context) {
    ExternalTestDatabases.cleanup(context.getRequiredTestClass());
  }
}
