package io.github.opendonationassistant.twitch.webhook;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.github.opendonationassistant.integration.media.MediaRPC;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.DataWrapper;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.RoleMember;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.SendChatMessageResponse;
import io.github.opendonationassistant.integration.twitch.TwitchClient;
import io.github.opendonationassistant.twitch.repository.RewardAccessDecision;
import io.github.opendonationassistant.twitch.repository.RewardAccessRule;
import io.github.opendonationassistant.twitch.repository.RewardAccessRuleData;
import io.github.opendonationassistant.twitch.repository.TwitchAccount;
import io.github.opendonationassistant.twitch.repository.TwitchChat;
import io.github.opendonationassistant.twitch.repository.TwitchReward;
import io.github.opendonationassistant.twitch.repository.TwitchRewardData;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

public class ChannelPointsRedemptionHandlerTest {

  private static final String SELECTED_REASON =
    "этот заказ доступен не всем зрителям";

  private TwitchAccount account;
  private TwitchClient twitch;
  private MediaRPC mediaRPC;
  private TwitchChat chat;
  private ChannelPointsRedemptionHandler handler;

  @BeforeEach
  public void setUp() {
    account = mock(TwitchAccount.class);
    twitch = mock(TwitchClient.class);
    mediaRPC = mock(MediaRPC.class);
    chat = mock(TwitchChat.class);
    when(account.chat()).thenReturn(chat);
    handler = new ChannelPointsRedemptionHandler();
    when(account.recipientId()).thenReturn("rec");
    when(account.refreshTokenId()).thenReturn("rt");
    when(account.twitchId()).thenReturn("b-1");
    when(mediaRPC.add(any())).thenReturn(
      CompletableFuture.completedFuture(
        new MediaRPC.AddMediaResponse("media-1", "ok")
      )
    );
    when(chat.send(any())).thenReturn(
      CompletableFuture.completedFuture(
        new DataWrapper<List<SendChatMessageResponse>>(
          List.of(new SendChatMessageResponse("m-1", true)),
          null,
          null,
          null
        )
      )
    );
    when(twitch.cancelRedemption(any(), any(), any(), any(), any())).thenReturn(
      CompletableFuture.<Void>completedFuture(null)
    );
  }

  private static TwitchEventsWebhook.Event event(
    String rewardId,
    @Nullable String userInput,
    @Nullable String userName
  ) {
    return event("b-1", "u-1", rewardId, userInput, userName);
  }

  private static TwitchEventsWebhook.Event event(
    String broadcasterId,
    String userId,
    String rewardId,
    @Nullable String userInput,
    @Nullable String userName
  ) {
    return event(
      broadcasterId,
      userId,
      userName,
      rewardId,
      userInput,
      userName
    );
  }

  private static TwitchEventsWebhook.Event event(
    String broadcasterId,
    String userId,
    @Nullable String userLogin,
    String rewardId,
    @Nullable String userInput,
    @Nullable String userName
  ) {
    return new TwitchEventsWebhook.Event(
      "redemption-1",
      broadcasterId,
      userId,
      userLogin,
      userName,
      null,
      null,
      null,
      null,
      null,
      null,
      null,
      null,
      null,
      null,
      null,
      null,
      null,
      null,
      userInput,
      new TwitchEventsWebhook.Reward(rewardId, "Song", 100, null)
    );
  }

  private static TwitchEventsWebhook.Event eventWithoutReward(
    String userInput
  ) {
    return new TwitchEventsWebhook.Event(
      "redemption-1",
      null,
      null,
      null,
      "bob",
      null,
      null,
      null,
      null,
      null,
      null,
      null,
      null,
      null,
      null,
      null,
      null,
      null,
      null,
      userInput,
      null
    );
  }

  private EventContext context(TwitchEventsWebhook.Event event) {
    return context("message-1", event);
  }

  private EventContext context(
    @Nullable String messageId,
    TwitchEventsWebhook.Event event
  ) {
    return new EventContext(
      "id-1",
      messageId,
      account,
      "bob",
      Optional.of(event)
    );
  }

  @Test
  public void handlesPointsRedemptionEventsOnly() {
    assertTrue(
      handler.canHandle("channel.channel_points_custom_reward_redemption.add")
    );
    assertFalse(handler.canHandle("channel.follow"));
  }

  @Test
  public void addsMediaForMatchingReward() {
    var reward = matchingReward();

    handler.handle(context(event("r-1", "song.mp3", "bob"))).join();

    verify(reward).addMedia(
      "redemption-1",
      mediaIdOf("message-1"),
      "song.mp3",
      "bob"
    );
  }

  @Test
  public void doesNotBlockWhileRewardLookupIsPending() {
    var pending = new CompletableFuture<Optional<TwitchReward>>();
    when(account.reward("music")).thenReturn(pending);

    var result = handler.handle(context(event("r-1", "song.mp3", "bob")));

    assertFalse(result.isDone());

    pending.complete(Optional.empty());

    assertTrue(result.isDone());
    result.join();
  }

  @Test
  public void completesOnlyAfterMediaWorkCompletes() {
    var reward = matchingReward();
    var pending = new CompletableFuture<Void>();
    when(reward.addMedia(any(), any(), any(), any())).thenReturn(pending);

    var result = handler.handle(context(event("r-1", "song.mp3", "bob")));

    assertFalse(result.isDone());

    pending.complete(null);

    assertTrue(result.isDone());
    result.join();
  }

  @Test
  public void ignoresRedemptionForUnknownReward() {
    var reward = matchingReward();

    handler.handle(context(event("r-2", "song.mp3", "bob"))).join();

    verify(reward, never()).addMedia(any(), any(), any(), any());
    verify(reward, never()).accessRule();
  }

  @Test
  public void ignoresRedemptionWhenAccountHasNoLinkedReward() {
    when(account.reward("music")).thenReturn(
      CompletableFuture.completedFuture(Optional.empty())
    );

    handler.handle(context(event("r-1", "song.mp3", "bob"))).join();

    verify(account).reward("music");
  }

  @Test
  public void ignoresContextWithoutEvent() {
    handler
      .handle(
        new EventContext("id-1", "message-1", account, "bob", Optional.empty())
      )
      .join();

    verifyNoInteractions(account);
  }

  @Test
  public void ignoresRedemptionWithoutReward() {
    handler.handle(context(eventWithoutReward("song.mp3"))).join();

    verifyNoInteractions(account);
  }

  @Test
  public void ignoresRedemptionWithoutUserInput() {
    handler.handle(context(event("r-1", null, "bob"))).join();

    verifyNoInteractions(account);
  }

  @Test
  public void ignoresRedemptionWithoutUserName() {
    handler.handle(context(event("r-1", "song.mp3", null))).join();

    verifyNoInteractions(account);
  }

  @Test
  public void derivesSameMediaIdForRetriedDelivery() {
    var reward = matchingReward();
    var event = event("r-1", "song.mp3", "bob");

    handler.handle(context("message-1", event)).join();
    handler.handle(context("message-1", event)).join();

    var captor = ArgumentCaptor.forClass(String.class);
    verify(reward, times(2)).addMedia(
      eq("redemption-1"),
      captor.capture(),
      eq("song.mp3"),
      eq("bob")
    );
    assertEquals(mediaIdOf("message-1"), captor.getAllValues().get(0));
    assertEquals(captor.getAllValues().get(0), captor.getAllValues().get(1));
  }

  @Test
  public void derivesDifferentMediaIdsForDifferentDeliveries() {
    var reward = matchingReward();
    var event = event("r-1", "song.mp3", "bob");

    handler.handle(context("message-1", event)).join();
    handler.handle(context("message-2", event)).join();

    var captor = ArgumentCaptor.forClass(String.class);
    verify(reward, times(2)).addMedia(
      eq("redemption-1"),
      captor.capture(),
      eq("song.mp3"),
      eq("bob")
    );
    assertNotEquals(captor.getAllValues().get(0), captor.getAllValues().get(1));
  }

  @Test
  public void generatesMediaIdWhenMessageIdIsMissing() {
    var reward = matchingReward();

    handler.handle(context(null, event("r-1", "song.mp3", "bob"))).join();

    var captor = ArgumentCaptor.forClass(String.class);
    verify(reward).addMedia(
      eq("redemption-1"),
      captor.capture(),
      eq("song.mp3"),
      eq("bob")
    );
    assertEquals(
      captor.getValue(),
      UUID.fromString(captor.getValue()).toString()
    );
  }

  @Test
  public void evaluatesRewardAccessRuleForRedeemer() {
    var accessRule = mock(RewardAccessRule.class);
    when(accessRule.evaluate(any())).thenReturn(
      CompletableFuture.completedFuture(
        RewardAccessDecision.allow(RewardAccessRuleData.Mode.ALL)
      )
    );
    var reward = mock(TwitchReward.class);
    when(reward.data()).thenReturn(
      new TwitchRewardData(
        "r-1",
        "rec",
        "rt",
        "widget",
        "music",
        RewardAccessRuleData.allowingAll()
      )
    );
    when(reward.accessRule()).thenReturn(accessRule);
    when(reward.addMedia(any(), any(), any(), any())).thenReturn(
      CompletableFuture.completedFuture(null)
    );
    when(account.reward("music")).thenReturn(
      CompletableFuture.completedFuture(Optional.of(reward))
    );

    handler
      .handle(
        context(
          event("b-1", "u-1", "bob_login", "r-1", "song.mp3", "Bob Display")
        )
      )
      .join();

    verify(accessRule).evaluate(
      new RewardAccessRule.Redeemer(
        "b-1",
        "u-1",
        "bob_login",
        "Bob Display"
      )
    );
  }

  @Test
  public void addsMediaWhenAccessRuleAllows() {
    var reward = realReward(RewardAccessRuleData.allowingAll());
    when(account.reward("music")).thenReturn(
      CompletableFuture.completedFuture(Optional.of(reward))
    );

    handler.handle(context(event("r-1", "song.mp3", "bob"))).join();

    verify(mediaRPC).add(
      new MediaRPC.AddMediaRequest(
        mediaIdOf("message-1"),
        "song.mp3",
        "bob",
        "rec",
        "twitch"
      )
    );
    verifyNoInteractions(chat, twitch);
  }

  @Test
  public void deniesRedemptionWithoutCallingMediaService() {
    var reward = realReward(
      new RewardAccessRuleData(
        "selected",
        List.of(),
        List.of(),
        List.of("bob")
      )
    );
    when(account.reward("music")).thenReturn(
      CompletableFuture.completedFuture(Optional.of(reward))
    );

    handler.handle(context(event("r-1", "song.mp3", "bob"))).join();

    verifyNoInteractions(mediaRPC);
    verify(twitch).cancelRedemption(
      "rec",
      "rt",
      "b-1",
      "r-1",
      "redemption-1"
    );
    assertEquals(
      "bob, награда недоступна: этот заказ доступен не всем зрителям. Баллы возвращены.",
      captureChatMessage()
    );
  }

  @Test
  public void deniesRedemptionWhenNoRoleIsHeld() {
    var reward = realReward(
      new RewardAccessRuleData(
        "selected",
        List.of("moderator"),
        List.of(),
        List.of()
      )
    );
    when(account.reward("music")).thenReturn(
      CompletableFuture.completedFuture(Optional.of(reward))
    );
    when(twitch.getModerator("rec", "rt", "b-1", "u-1")).thenReturn(
      CompletableFuture.completedFuture(
        new DataWrapper<List<RoleMember>>(
          List.of(),
          null,
          null,
          null
        )
      )
    );

    handler.handle(context(event("r-1", "song.mp3", "bob"))).join();

    verifyNoInteractions(mediaRPC);
    verify(twitch).cancelRedemption(
      "rec",
      "rt",
      "b-1",
      "r-1",
      "redemption-1"
    );
    assertTrue(captureChatMessage().contains(SELECTED_REASON));
  }

  private TwitchReward matchingReward() {
    var reward = mock(TwitchReward.class);
    when(reward.data()).thenReturn(
      new TwitchRewardData("r-1", "rec", "rt", "widget", "music")
    );
    var accessRule = allowingAccessRule();
    when(reward.accessRule()).thenReturn(accessRule);
    when(reward.addMedia(any(), any(), any(), any())).thenReturn(
      CompletableFuture.completedFuture(null)
    );
    when(account.reward("music")).thenReturn(
      CompletableFuture.completedFuture(Optional.of(reward))
    );
    return reward;
  }

  private static RewardAccessRule allowingAccessRule() {
    var rule = mock(RewardAccessRule.class);
    when(rule.evaluate(any())).thenReturn(
      CompletableFuture.completedFuture(
        RewardAccessDecision.allow(RewardAccessRuleData.Mode.ALL)
      )
    );
    return rule;
  }

  private TwitchReward realReward(RewardAccessRuleData data) {
    return new TwitchReward(
      new TwitchRewardData("r-1", "rec", "rt", "widget", "music", data),
      mediaRPC,
      account,
      twitch,
      new RewardAccessRule(data, account, twitch)
    );
  }

  private String captureChatMessage() {
    var captor = ArgumentCaptor.forClass(String.class);
    verify(chat).send(captor.capture());
    return captor.getValue();
  }

  private static String mediaIdOf(String messageId) {
    return UUID.nameUUIDFromBytes(
      messageId.getBytes(StandardCharsets.UTF_8)
    ).toString();
  }
}
