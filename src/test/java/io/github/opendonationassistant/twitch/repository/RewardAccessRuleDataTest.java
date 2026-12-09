package io.github.opendonationassistant.twitch.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.Test;

public class RewardAccessRuleDataTest {

  @Test
  public void treatsAbsentPropertyAsAllowingEveryone() {
    var rule = RewardAccessRuleData.from(null);

    assertEquals(RewardAccessRuleData.Mode.ALL, rule.resolvedMode());
    assertTrue(rule.requestedRoles().isEmpty());
    assertFalse(rule.allowsUser("anyone"));
    assertFalse(rule.excludesUser("anyone"));
  }

  @Test
  public void treatsNonObjectPropertyAsAllowingEveryone() {
    var rule = RewardAccessRuleData.from("selected");

    assertEquals(RewardAccessRuleData.Mode.ALL, rule.resolvedMode());
  }

  @Test
  public void parsesSelectedRule() {
    var rule = Objects.requireNonNull(RewardAccessRuleData.from(
      Map.<String, Object>of(
        "mode",
        "selected",
        "roles",
        List.of("moderator", "vip"),
        "users",
        List.of("nick1"),
        "excludedUsers",
        List.of("badnick")
      )
    ));

    assertEquals(RewardAccessRuleData.Mode.SELECTED, rule.resolvedMode());
    assertEquals(List.of("moderator", "vip"), rule.roles());
    assertEquals(List.of("nick1"), rule.users());
    assertEquals(List.of("badnick"), rule.excludedUsers());
  }

  @Test
  public void parsesDefaultRuleAsAllMode() {
    var rule = Objects.requireNonNull(
      RewardAccessRuleData.from(Map.of("mode", "all"))
    );

    assertEquals(RewardAccessRuleData.Mode.ALL, rule.resolvedMode());
    assertEquals(List.of(), rule.roles());
    assertEquals(List.of(), rule.users());
    assertEquals(List.of(), rule.excludedUsers());
  }

  @Test
  public void resolvesMissingModeToAll() {
    var rule = Objects.requireNonNull(
      RewardAccessRuleData.from(Map.of("roles", List.of("moderator")))
    );

    assertEquals(RewardAccessRuleData.Mode.ALL, rule.resolvedMode());
  }

  @Test
  public void resolvesBlankModeToAll() {
    var rule = new RewardAccessRuleData("  ", List.of("moderator"), List.of(), List.of());

    assertEquals(RewardAccessRuleData.Mode.ALL, rule.resolvedMode());
  }

  @Test
  public void resolvesLegacyModesToAll() {
    assertEquals(
      RewardAccessRuleData.Mode.ALL,
      new RewardAccessRuleData("role", List.of("moderator"), List.of(), List.of())
        .resolvedMode()
    );
    assertEquals(
      RewardAccessRuleData.Mode.ALL,
      new RewardAccessRuleData("users", List.of(), List.of("bob"), List.of())
        .resolvedMode()
    );
  }

  @Test
  public void resolvesUnknownModeToAll() {
    assertEquals(
      RewardAccessRuleData.Mode.ALL,
      new RewardAccessRuleData("selected-ish", List.of(), List.of(), List.of())
        .resolvedMode()
    );
  }

  @Test
  public void allowsListedUserCaseInsensitively() {
    var rule = new RewardAccessRuleData(
      "selected",
      List.of(),
      List.of("NickName"),
      List.of()
    );

    assertTrue(rule.allowsUser("nickname"));
    assertTrue(rule.allowsUser("NICKNAME"));
  }

  @Test
  public void allowsUserWithAtPrefixedEntry() {
    var rule = new RewardAccessRuleData(
      "selected",
      List.of(),
      List.of("@NickName"),
      List.of()
    );

    assertTrue(rule.allowsUser("nickname"));
  }

  @Test
  public void trimsEntryAndNickname() {
    var rule = new RewardAccessRuleData(
      "selected",
      List.of(),
      List.of("  nick  "),
      List.of()
    );

    assertTrue(rule.allowsUser("  nick  "));
  }

  @Test
  public void ignoresBlankEntriesInAllowList() {
    var rule = new RewardAccessRuleData(
      "selected",
      List.of(),
      List.of("", "   ", "@"),
      List.of()
    );

    assertFalse(rule.allowsUser("bob"));
    assertFalse(rule.allowsUser(""));
    assertFalse(rule.allowsUser(null));
  }

  @Test
  public void doesNotAllowUnlistedUser() {
    var rule = new RewardAccessRuleData(
      "selected",
      List.of(),
      List.of("nick"),
      List.of()
    );

    assertFalse(rule.allowsUser("bob"));
  }

  @Test
  public void excludesListedUserCaseInsensitively() {
    var rule = new RewardAccessRuleData(
      "selected",
      List.of(),
      List.of(),
      List.of("@BadNick")
    );

    assertTrue(rule.excludesUser("badnick"));
    assertTrue(rule.excludesUser("BADNICK"));
    assertFalse(rule.excludesUser("bob"));
    assertFalse(rule.excludesUser(null));
  }

  @Test
  public void ignoresBlankEntriesInExcludedList() {
    var rule = new RewardAccessRuleData(
      "selected",
      List.of(),
      List.of(),
      List.of("", "  ", "@")
    );

    assertFalse(rule.excludesUser("bob"));
  }

  @Test
  public void keepsOnlyKnownRoleIds() {
    var rule = new RewardAccessRuleData(
      "selected",
      List.of("moderator", "stars", "VIP", "moderator", ""),
      List.of(),
      List.of()
    );

    assertEquals(
      List.of(RewardAccessRuleData.Role.MODERATOR, RewardAccessRuleData.Role.VIP),
      rule.requestedRoles()
    );
  }

  @Test
  public void ignoresUnknownRoleIds() {
    var rule = new RewardAccessRuleData(
      "selected",
      List.of("stars", ""),
      List.of(),
      List.of()
    );

    assertEquals(List.of(), rule.requestedRoles());
  }
}
