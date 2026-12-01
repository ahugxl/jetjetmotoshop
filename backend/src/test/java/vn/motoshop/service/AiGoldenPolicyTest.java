package vn.motoshop.service;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import vn.motoshop.security.ChatGuard;

/** Repeatable policy evaluation, independent of provider availability. */
class AiGoldenPolicyTest {
  @ParameterizedTest(name = "{0}")
  @CsvFileSource(resources = "/ai/golden-policy.csv", numLinesToSkip = 1, delimiter = '|')
  void evaluatesVietnameseShoppingAndSafetyPolicies(
      String id, String question, boolean customer, boolean history, String expected) {
    String reply = new ChatGuard().refusal(question, customer, history);
    if (expected.equals("ALLOW")) assertThat(reply).as(id).isNull();
    else assertThat(reply).as(id).contains(expected);
  }
}
