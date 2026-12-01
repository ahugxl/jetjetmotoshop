package vn.motoshop.config;

import static org.assertj.core.api.Assertions.*;

import com.mongodb.ConnectionString;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class TestNamespaceGuardTest {
  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(
      strings = {
        "public",
        "motoshop",
        "postgres",
        "admin",
        "motoshop_test_",
        "motoshop_test_bad;DROP SCHEMA public",
        "motoshop_test_../public",
        "MOTOSHOP_TEST_X"
      })
  void refusesUnsafeNamespaceBeforeAnyDdl(String name) {
    assertThatThrownBy(() -> TestNamespaceGuard.namespace(name, Set.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void refusesApplicationNameEvenWhenItHasTestPrefix() {
    assertThatThrownBy(
            () -> TestNamespaceGuard.namespace("motoshop_test_app", Set.of("motoshop_test_app")))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void cleanupNeedsBothManifestMembershipAndMatchingServerMarker() {
    String name = "motoshop_test_fixture";
    assertThatCode(
            () ->
                TestNamespaceGuard.owned(
                    name, Set.of(), Set.of(name), "run1", "motoshop-test:run1"))
        .doesNotThrowAnyException();
    assertThatThrownBy(
            () -> TestNamespaceGuard.owned(name, Set.of(), Set.of(), "run1", "motoshop-test:run1"))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(
            () ->
                TestNamespaceGuard.owned(
                    name, Set.of(), Set.of(name), "run1", "motoshop-test:other-run"))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(
            () ->
                TestNamespaceGuard.owned(
                    "public", Set.of(), Set.of("public"), "run1", "motoshop-test:run1"))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "currentSchema=public",
        "%63urrentSchema=public",
        "options=-csearch_path=public",
        "user=postgres",
        "password=secret",
        "socketFactory=any.Class"
      })
  void refusesConnectionOverridesIncludingEncodedNames(String parameters) {
    assertThatThrownBy(
            () -> TestNamespaceGuard.sqlUri("jdbc:postgresql://localhost/postgres?" + parameters))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void mongoMustOptInWithAnExplicitTestDatabase() {
    for (String uri :
        new String[] {
          "mongodb://localhost/motoshop", "mongodb://localhost", "mongodb://localhost/admin"
        })
      assertThatThrownBy(() -> TestNamespaceGuard.mongo(uri))
          .isInstanceOf(IllegalArgumentException.class);
    String input = "mongodb://u:p%40ss@localhost/motoshop_test_seed?authSource=admin";
    assertThat(TestNamespaceGuard.mongoDatabaseUri(input, "motoshop_test_own"))
        .isEqualTo("mongodb://u:p%40ss@localhost/motoshop_test_own?authSource=admin");
  }

  @Test
  void refusesUriWithApplicationNameThatHappensToHaveTestPrefix() {
    ConnectionString parsed =
        TestNamespaceGuard.mongo("mongodb://localhost/motoshop_test_application");
    assertThatThrownBy(
            () ->
                TestNamespaceGuard.namespace(
                    parsed.getDatabase(), Set.of("motoshop_test_application")))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void mongoSrvCollisionCheckParsesUriWithoutDnsLookup() {
    String applicationUri =
        "mongodb+srv://reader:secret@cluster.example.invalid/motoshop?retryWrites=true";
    String testUri =
        "mongodb+srv://tester:secret@cluster.example.invalid/motoshop_test_seed?retryWrites=true";
    assertThat(TestNamespaceGuard.mongoDatabaseName(applicationUri)).isEqualTo("motoshop");
    assertThat(TestNamespaceGuard.mongoIdentity(applicationUri))
        .isEqualTo("cluster.example.invalid/motoshop");
    assertThat(TestNamespaceGuard.mongoIdentity(applicationUri))
        .isNotEqualTo(TestNamespaceGuard.mongoIdentity(testUri));
  }

  @Test
  void mongoCollisionIdentityIgnoresCredentialsAndHostOrder() {
    String first = "mongodb://first:secret@host-a:27017,host-b:27017/motoshop_test_seed";
    String second = "mongodb://other:password@host-b:27017,host-a:27017/motoshop_test_seed";
    assertThat(TestNamespaceGuard.mongoIdentity(first))
        .isEqualTo(TestNamespaceGuard.mongoIdentity(second));
  }
}
