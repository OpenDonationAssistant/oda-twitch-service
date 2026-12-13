package io.github.opendonationassistant.twitch.repository;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.github.opendonationassistant.integration.media.MediaRPC;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.DataWrapper;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.SendChatMessageResponse;
import io.github.opendonationassistant.integration.twitch.TwitchClient;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

public class TwitchRewardTest {

  private static final TwitchRewardData DATA = new TwitchRewardData(
    "r-1",
    "rec",
    "rt",
    "widget",
    "music"
  );
  private static final String SELECTED_REASON =
    "этот заказ доступен не всем зрителям";
  private static final RewardAccessRule.Redeemer REDEEMER =
    new RewardAccessRule.Redeemer("b-1", "u-1", "bob", "bob");

  private MediaRPC mediaRPC;
  private TwitchAccount account;
  private TwitchChat chat;
  private TwitchClient twitch;
  private RewardAccessRule accessRule;
  private TwitchReward reward;

  @BeforeEach
  public void setUp() {
    mediaRPC = mock(MediaRPC.class);
    account = mock(TwitchAccount.class);
    chat = mock(TwitchChat.class);
    twitch = mock(TwitchClient.class);
    when(account.chat()).thenReturn(chat);
    when(account.twitchId()).thenReturn("tw");
    accessRule = mock(RewardAccessRule.class);
    reward = new TwitchReward(DATA, mediaRPC, account, twitch, accessRule);
  }

  private void givenMediaAdded() {
    when(mediaRPC.add(any())).thenReturn(
      CompletableFuture.completedFuture(
        new MediaRPC.AddMediaResponse("media-1", "ok")
      )
    );
  }

  private void givenMediaFailed(String message) {
    when(mediaRPC.add(any())).thenReturn(
      CompletableFuture.failedFuture(new RuntimeException(message))
    );
  }

  private void givenMediaRejected(String message) {
    when(mediaRPC.add(any())).thenReturn(
      CompletableFuture.completedFuture(
        new MediaRPC.AddMediaResponse(null, message)
      )
    );
  }

  private void givenChatMessageSent() {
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
  }

  private void givenRedemptionReturned() {
    when(twitch.cancelRedemption(any(), any(), any(), any(), any())).thenReturn(
      CompletableFuture.<Void>completedFuture(null)
    );
  }

  private void givenAccessAllowed() {
    when(accessRule.evaluate(any())).thenReturn(
      CompletableFuture.completedFuture(
        RewardAccessDecision.allow(RewardAccessRuleData.Mode.ALL)
      )
    );
  }

  private void givenAccessDenied(String reason, String deniedBy) {
    when(accessRule.evaluate(any())).thenReturn(
      CompletableFuture.completedFuture(
        RewardAccessDecision.deny(
          RewardAccessRuleData.Mode.SELECTED,
          reason,
          deniedBy
        )
      )
    );
  }

  @Test
  public void exposesRewardAccessRule() {
    assertSame(accessRule, reward.accessRule());
  }

  @Test
  public void executesAccessRuleEvaluationForRedeemer() {
    givenAccessAllowed();
    givenMediaAdded();

    reward
      .execute(REDEEMER, "redemption-1", "media-1", "song.mp3", "bob")
      .join();

    verify(accessRule).evaluate(REDEEMER);
  }

  @Test
  public void addsMediaWhenAccessRuleAllows() {
    givenAccessAllowed();
    givenMediaAdded();

    reward
      .execute(REDEEMER, "redemption-1", "media-1", "song.mp3", "bob")
      .join();

    verify(mediaRPC).add(
      new MediaRPC.AddMediaRequest("media-1", "song.mp3", "bob", "rec", "twitch")
    );
    verifyNoInteractions(chat, twitch);
  }

  @Test
  public void deniesRedemptionWhenAccessRuleDenies() {
    givenAccessDenied(SELECTED_REASON, RewardAccessDecision.EXCLUDED);
    givenChatMessageSent();
    givenRedemptionReturned();

    reward
      .execute(REDEEMER, "redemption-1", "media-1", "song.mp3", "bob")
      .join();

    verifyNoInteractions(mediaRPC);
    verify(twitch).cancelRedemption(
      "rec",
      "rt",
      "tw",
      "r-1",
      "redemption-1"
    );
    assertEquals(
      "bob, награда недоступна: " + SELECTED_REASON + ". Баллы возвращены.",
      captureChatMessage()
    );
  }

  @Test
  public void waitsForAccessRuleDecisionBeforeAddingMedia() {
    var pending = new CompletableFuture<RewardAccessDecision>();
    when(accessRule.evaluate(any())).thenReturn(pending);
    givenMediaAdded();

    var result = reward.execute(
      REDEEMER,
      "redemption-1",
      "media-1",
      "song.mp3",
      "bob"
    );

    verifyNoInteractions(mediaRPC);
    assertFalse(result.isDone());

    pending.complete(RewardAccessDecision.allow(RewardAccessRuleData.Mode.ALL));

    result.join();
    verify(mediaRPC).add(
      new MediaRPC.AddMediaRequest("media-1", "song.mp3", "bob", "rec", "twitch")
    );
  }

  @Test
  public void sendsAddMediaRequest() {
    givenMediaAdded();

    reward.addMedia("redemption-1", "media-1", "song.mp3", "bob").join();

    verify(mediaRPC).add(
      new MediaRPC.AddMediaRequest("media-1", "song.mp3", "bob", "rec", "twitch")
    );
    verifyNoInteractions(chat, twitch);
  }

  @Test
  public void cancelsRedemptionBeforeNotifyingChat() {
    givenMediaFailed("boom");
    givenChatMessageSent();
    var pendingCancellation = new CompletableFuture<Void>();
    when(
      twitch.cancelRedemption(any(), any(), any(), any(), any())
    ).thenReturn(pendingCancellation);

    var result = reward.addMedia(
      "redemption-1",
      "media-1",
      "song.mp3",
      "bob"
    );

    verify(twitch).cancelRedemption(
      "rec",
      "rt",
      "tw",
      "r-1",
      "redemption-1"
    );
    verify(chat, never()).send(any());
    assertFalse(result.isDone());

    pendingCancellation.complete(null);

    assertEquals("Не удалось добавить медиа: boom", captureChatMessage());
    assertTrue(result.isDone());
  }

  @Test
  public void notifiesChatAndReturnsRedemptionWhenRpcThrows() {
    givenMediaFailed("boom");
    givenChatMessageSent();
    givenRedemptionReturned();

    assertDoesNotThrow(() ->
      reward
        .addMedia("redemption-1", "media-1", "song.mp3", "bob")
        .join()
    );

    assertEquals("Не удалось добавить медиа: boom", captureChatMessage());
    verify(twitch).cancelRedemption(
      "rec",
      "rt",
      "tw",
      "r-1",
      "redemption-1"
    );
  }

  @Test
  public void notifiesChatAndReturnsRedemptionWhenRpcInvocationThrows() {
    when(mediaRPC.add(any())).thenThrow(new RuntimeException("boom"));
    givenChatMessageSent();
    givenRedemptionReturned();

    assertDoesNotThrow(() ->
      reward
        .addMedia("redemption-1", "media-1", "song.mp3", "bob")
        .join()
    );

    assertEquals("Не удалось добавить медиа: boom", captureChatMessage());
    verify(twitch).cancelRedemption(
      "rec",
      "rt",
      "tw",
      "r-1",
      "redemption-1"
    );
  }

  @Test
  public void notifiesChatAndReturnsRedemptionWhenMediaRejected() {
    givenMediaRejected("Слишком длинное видео");
    givenChatMessageSent();
    givenRedemptionReturned();

    reward.addMedia("redemption-1", "media-1", "song.mp3", "bob").join();

    assertEquals(
      "Не удалось добавить медиа: Слишком длинное видео",
      captureChatMessage()
    );
    verify(twitch).cancelRedemption(
      "rec",
      "rt",
      "tw",
      "r-1",
      "redemption-1"
    );
  }

  @Test
  public void doesNotNotifyWhenMediaWasAdded() {
    givenMediaAdded();

    reward.addMedia("redemption-1", "media-1", "song.mp3", "bob").join();

    verifyNoInteractions(chat, twitch);
  }

  @Test
  public void returnsRedemptionEvenWhenChatMessageFails() {
    givenMediaFailed("boom");
    when(chat.send(any())).thenReturn(
      CompletableFuture.failedFuture(new RuntimeException("chat is down"))
    );
    givenRedemptionReturned();

    assertDoesNotThrow(() ->
      reward
        .addMedia("redemption-1", "media-1", "song.mp3", "bob")
        .join()
    );

    verify(twitch).cancelRedemption(
      "rec",
      "rt",
      "tw",
      "r-1",
      "redemption-1"
    );
  }

  @Test
  public void completesWithoutWaitingForChatMessage() {
    givenMediaFailed("boom");
    when(chat.send(any())).thenReturn(new CompletableFuture<>());
    givenRedemptionReturned();

    assertTimeoutPreemptively(Duration.ofSeconds(1), () ->
      reward.addMedia("redemption-1", "media-1", "song.mp3", "bob").join()
    );

    verify(chat).send(any());
  }

  @Test
  public void skipsReturnWhenRedemptionIdIsMissing() {
    givenMediaFailed("boom");
    givenChatMessageSent();

    reward.addMedia(null, "media-1", "song.mp3", "bob").join();

    verify(chat).send(any());
    verifyNoInteractions(twitch);
  }

  @Test
  public void doesNotFailWhenCancellationThrows() {
    givenMediaFailed("boom");
    givenChatMessageSent();
    when(twitch.cancelRedemption(any(), any(), any(), any(), any())).thenReturn(
      CompletableFuture.failedFuture(new RuntimeException("twitch is down"))
    );

    assertDoesNotThrow(() ->
      reward
        .addMedia("redemption-1", "media-1", "song.mp3", "bob")
        .join()
    );

    verify(chat).send(any());
  }

  @Test
  public void truncatesChatMessageToTwitchLimit() {
    givenMediaRejected("ошибка ".repeat(100));
    givenChatMessageSent();
    givenRedemptionReturned();

    reward.addMedia("redemption-1", "media-1", "song.mp3", "bob").join();

    assertTrue(captureChatMessage().length() <= 500);
  }

  @Test
  public void usesUnknownFailureWhenReasonIsMissing() {
    givenChatMessageSent();
    givenRedemptionReturned();

    when(mediaRPC.add(any())).thenReturn(
      CompletableFuture.failedFuture(new RuntimeException())
    );

    reward.addMedia("redemption-1", "media-1", "song.mp3", "bob").join();

    assertEquals(
      "Не удалось добавить медиа: неизвестная ошибка",
      captureChatMessage()
    );
  }

  private String captureChatMessage() {
    var captor = ArgumentCaptor.forClass(String.class);
    verify(chat).send(captor.capture());
    return captor.getValue();
  }
}
