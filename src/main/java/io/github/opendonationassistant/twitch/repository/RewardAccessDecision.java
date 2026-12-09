package io.github.opendonationassistant.twitch.repository;

public record RewardAccessDecision(
  boolean allowed,
  RewardAccessRuleData.Mode mode,
  String reason,
  String deniedBy
) {
  public static final String EXCLUDED = "excluded";
  public static final String ALLOW_RULE = "allow-rule";

  public static RewardAccessDecision allow(RewardAccessRuleData.Mode mode) {
    return new RewardAccessDecision(true, mode, "", "");
  }

  public static RewardAccessDecision deny(
    RewardAccessRuleData.Mode mode,
    String reason,
    String deniedBy
  ) {
    return new RewardAccessDecision(false, mode, reason, deniedBy);
  }
}
