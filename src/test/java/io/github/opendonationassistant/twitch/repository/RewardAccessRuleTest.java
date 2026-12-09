package io.github.opendonationassistant.twitch.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.github.opendonationassistant.integration.twitch.TwitchApiClient.DataWrapper;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.RoleMember;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.Subscriber;
import io.github.opendonationassistant.integration.twitch.TwitchClient;
import io.micronaut.http.HttpResponse;
import io.micronaut.http.HttpStatus;
import io.micronaut.http.client.exceptions.HttpClientResponseException;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.stream.IntStream;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class RewardAccessRuleTest {

  private static final String SELECTED_REASON =
    "этот заказ доступен не всем зрителям";
  private static final RewardAccessRule.Redeemer REDEEMER =
    new RewardAccessRule.Redeemer("b-1", "u-1", "Bob", "Bob");

  private TwitchClient twitch;
  private TwitchAccount account;

  @BeforeEach
  public void setUp() {
    twitch = mock(TwitchClient.class);
    account = mock(TwitchAccount.class);
    when(account.recipientId()).thenReturn("rec");
    when(account.refreshTokenId()).thenReturn("rt");
    when(account.twitchId()).thenReturn("b-1");
  }

  private RewardAccessRule rule(@Nullable RewardAccessRuleData data) {
    return new RewardAccessRule(data, account, twitch);
  }

  private static DataWrapper<List<RoleMember>> members(int count) {
    return new DataWrapper<>(
      IntStream.range(0, count)
        .mapToObj(index -> new RoleMember("u-" + index, "nick" + index))
        .toList(),
      null,
      null,
      null
    );
  }

  private static DataWrapper<List<Subscriber>> subscribers(int count) {
    return new DataWrapper<>(
      IntStream.range(0, count)
        .mapToObj(index -> new Subscriber("u-" + index, "nick" + index))
        .toList(),
      null,
      null,
      null
    );
  }

  private static RewardAccessRuleData selected(
    List<String> roles,
    List<String> users,
    List<String> excludedUsers
  ) {
    return new RewardAccessRuleData("selected", roles, users, excludedUsers);
  }

  private static void assertAllowed(RewardAccessDecision decision) {
    assertTrue(decision.allowed());
    assertEquals(RewardAccessRuleData.Mode.SELECTED, decision.mode());
    assertEquals("", decision.reason());
    assertEquals("", decision.deniedBy());
  }

  private static void assertDenied(
    RewardAccessDecision decision,
    String deniedBy
  ) {
    assertFalse(decision.allowed());
    assertEquals(RewardAccessRuleData.Mode.SELECTED, decision.mode());
    assertEquals(SELECTED_REASON, decision.reason());
    assertEquals(deniedBy, decision.deniedBy());
  }

  @Test
  public void allowsWhenRuleIsMissing() {
    var decision = rule(null).evaluate(REDEEMER).join();

    assertTrue(decision.allowed());
    assertEquals(RewardAccessRuleData.Mode.ALL, decision.mode());
    verifyNoInteractions(twitch);
  }

  @Test
  public void allowsInAllModeIgnoringLists() {
    var data = new RewardAccessRuleData(
      "all",
      List.of("moderator"),
      List.of("other"),
      List.of("bob")
    );

    var decision = rule(data).evaluate(REDEEMER).join();

    assertTrue(decision.allowed());
    verifyNoInteractions(twitch);
  }

  @Test
  public void allowsInLegacyMode() {
    var data = new RewardAccessRuleData(
      "users",
      List.of(),
      List.of("other"),
      List.of("bob")
    );

    var decision = rule(data).evaluate(REDEEMER).join();

    assertTrue(decision.allowed());
    verifyNoInteractions(twitch);
  }

  @Test
  public void allowsWhenListedInUsers() {
    var data = selected(List.of("moderator"), List.of("@bob"), List.of());

    var decision = rule(data).evaluate(REDEEMER).join();

    assertAllowed(decision);
    verifyNoInteractions(twitch);
  }

  @Test
  public void allowsWhenRoleIsHeld() {
    var data = selected(List.of("moderator"), List.of(), List.of());
    when(twitch.getModerator("rec", "rt", "b-1", "u-1")).thenReturn(
      CompletableFuture.completedFuture(members(1))
    );

    var decision = rule(data).evaluate(REDEEMER).join();

    assertAllowed(decision);
  }

  @Test
  public void deniesWhenNoRequestedRoleIsHeld() {
    var data = selected(List.of("moderator"), List.of(), List.of());
    when(twitch.getModerator("rec", "rt", "b-1", "u-1")).thenReturn(
      CompletableFuture.completedFuture(members(0))
    );

    var decision = rule(data).evaluate(REDEEMER).join();

    assertDenied(decision, RewardAccessDecision.ALLOW_RULE);
  }

  @Test
  public void allowsBroadcasterWithoutHelixLookup() {
    var data = selected(List.of("broadcaster"), List.of(), List.of());
    var broadcaster = new RewardAccessRule.Redeemer(
      "b-1",
      "b-1",
      "Streamer",
      "Streamer"
    );

    var decision = rule(data).evaluate(broadcaster).join();

    assertAllowed(decision);
    verifyNoInteractions(twitch);
  }

  @Test
  public void deniesBlacklistedViewerHoldingSelectedRole() {
    var data = selected(List.of("moderator"), List.of(), List.of("@Bob"));

    var decision = rule(data).evaluate(REDEEMER).join();

    assertDenied(decision, RewardAccessDecision.EXCLUDED);
    verifyNoInteractions(twitch);
  }

  @Test
  public void deniesBlacklistedViewerListedInUsers() {
    var data = selected(List.of(), List.of("bob"), List.of("BOB"));

    var decision = rule(data).evaluate(REDEEMER).join();

    assertDenied(decision, RewardAccessDecision.EXCLUDED);
    verifyNoInteractions(twitch);
  }

  @Test
  public void deniesBlacklistedViewerByLogin() {
    var data = selected(List.of(), List.of(), List.of("blocked"));
    var redeemer = new RewardAccessRule.Redeemer(
      "b-1",
      "u-1",
      "Blocked",
      "CoolViewer"
    );

    var decision = rule(data).evaluate(redeemer).join();

    assertDenied(decision, RewardAccessDecision.EXCLUDED);
    verifyNoInteractions(twitch);
  }

  @Test
  public void deniesBlacklistedViewerByDisplayName() {
    var data = selected(List.of(), List.of(), List.of("@blocked"));
    var redeemer = new RewardAccessRule.Redeemer(
      "b-1",
      "u-1",
      "somebody",
      "Blocked"
    );

    var decision = rule(data).evaluate(redeemer).join();

    assertDenied(decision, RewardAccessDecision.EXCLUDED);
    verifyNoInteractions(twitch);
  }

  @Test
  public void allowsAllowListedViewerByLogin() {
    var data = selected(List.of(), List.of("allowed"), List.of());
    var redeemer = new RewardAccessRule.Redeemer(
      "b-1",
      "u-1",
      "Allowed",
      "CoolViewer"
    );

    var decision = rule(data).evaluate(redeemer).join();

    assertAllowed(decision);
    verifyNoInteractions(twitch);
  }

  @Test
  public void allowsAllowListedViewerByDisplayName() {
    var data = selected(List.of(), List.of("@allowed"), List.of());
    var redeemer = new RewardAccessRule.Redeemer(
      "b-1",
      "u-1",
      "somebody",
      "Allowed"
    );

    var decision = rule(data).evaluate(redeemer).join();

    assertAllowed(decision);
    verifyNoInteractions(twitch);
  }

  @Test
  public void deniesEveryoneWhenRolesAndUsersAreEmpty() {
    var data = selected(List.of(), List.of(), List.of());

    var decision = rule(data).evaluate(REDEEMER).join();

    assertDenied(decision, RewardAccessDecision.ALLOW_RULE);
    verifyNoInteractions(twitch);
  }

  @Test
  public void deniesWhenOnlyUnknownRolesAreConfigured() {
    var data = selected(List.of("stars"), List.of(), List.of());

    var decision = rule(data).evaluate(REDEEMER).join();

    assertDenied(decision, RewardAccessDecision.ALLOW_RULE);
    verifyNoInteractions(twitch);
  }

  @Test
  public void allowsSubscriberWithActiveSubscription() {
    var data = selected(List.of("subscriber"), List.of(), List.of());
    when(twitch.getSubscriber("rec", "rt", "b-1", "u-1")).thenReturn(
      CompletableFuture.completedFuture(subscribers(1))
    );

    var decision = rule(data).evaluate(REDEEMER).join();

    assertAllowed(decision);
  }

  @Test
  public void deniesSubscriberWithoutSubscription() {
    var data = selected(List.of("subscriber"), List.of(), List.of());
    when(twitch.getSubscriber("rec", "rt", "b-1", "u-1")).thenReturn(
      CompletableFuture.completedFuture(subscribers(0))
    );

    var decision = rule(data).evaluate(REDEEMER).join();

    assertDenied(decision, RewardAccessDecision.ALLOW_RULE);
  }

  @Test
  public void stopsQueryingAfterFirstMatchingRole() {
    var data = selected(List.of("moderator", "vip"), List.of(), List.of());
    when(twitch.getModerator("rec", "rt", "b-1", "u-1")).thenReturn(
      CompletableFuture.completedFuture(members(1))
    );

    var decision = rule(data).evaluate(REDEEMER).join();

    assertAllowed(decision);
    verify(twitch, never()).getVip(
      anyString(),
      anyString(),
      anyString(),
      anyString()
    );
  }

  @Test
  public void deniesWhenHelixRejectsTheToken() {
    var data = selected(List.of("vip"), List.of(), List.of());
    when(twitch.getVip("rec", "rt", "b-1", "u-1")).thenReturn(
      CompletableFuture.failedFuture(
        new HttpClientResponseException(
          "Forbidden",
          HttpResponse.status(HttpStatus.FORBIDDEN)
        )
      )
    );

    var decision = rule(data).evaluate(REDEEMER).join();

    assertDenied(decision, RewardAccessDecision.ALLOW_RULE);
  }

  @Test
  public void deniesWhenHelixFailsUnexpectedly() {
    var data = selected(List.of("vip"), List.of(), List.of());
    when(twitch.getVip("rec", "rt", "b-1", "u-1")).thenReturn(
      CompletableFuture.failedFuture(new RuntimeException("twitch is down"))
    );

    var decision = rule(data).evaluate(REDEEMER).join();

    assertDenied(decision, RewardAccessDecision.ALLOW_RULE);
  }

  @Test
  public void deniesWhenRedeemerIdIsMissing() {
    var data = selected(List.of("moderator"), List.of(), List.of());
    var redeemer = new RewardAccessRule.Redeemer("b-1", null, "Bob", "Bob");

    var decision = rule(data).evaluate(redeemer).join();

    assertDenied(decision, RewardAccessDecision.ALLOW_RULE);
    verifyNoInteractions(twitch);
  }

  @Test
  public void usesAccountTwitchIdWhenBroadcasterIdIsMissing() {
    var data = selected(List.of("broadcaster"), List.of(), List.of());
    var redeemer = new RewardAccessRule.Redeemer(null, "b-1", "Bob", "Bob");

    var decision = rule(data).evaluate(redeemer).join();

    assertAllowed(decision);
    verifyNoInteractions(twitch);
  }
}
