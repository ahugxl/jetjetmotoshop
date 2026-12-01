package vn.motoshop.config;

import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

/** Manual recovery only: a full normal test run never selects an old manifest. */
@CloudDatabaseTest
@EnabledIfSystemProperty(named = "test.cleanup.manifest", matches = ".+")
class ManifestCleanupTest {
  @Test
  void cleanOnlyTheExplicitlySelectedRun() throws Exception {
    ExternalTestDatabases.cleanupRecordedManifest(
        Path.of(System.getProperty("test.cleanup.manifest")));
  }
}
