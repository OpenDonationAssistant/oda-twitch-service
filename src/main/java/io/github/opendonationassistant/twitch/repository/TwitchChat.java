package io.github.opendonationassistant.twitch.repository;

import io.github.opendonationassistant.integration.twitch.TwitchApiClient.DataWrapper;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.SendChatMessageRequest;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.SendChatMessageResponse;
import io.github.opendonationassistant.integration.twitch.TwitchClient;
import java.util.List;
import java.util.concurrent.CompletableFuture;

public class TwitchChat {

  private final TwitchClient twitch;
  private final String recipientId;
  private final String refreshTokenId;
  private final String broadcasterId;

  public TwitchChat(TwitchClient twitch, TwitchAccountData account) {
    this.twitch = twitch;
    this.recipientId = account.recipientId();
    this.refreshTokenId = account.refreshTokenId();
    this.broadcasterId = account.twitchId();
  }

  public CompletableFuture<DataWrapper<List<SendChatMessageResponse>>> send(
    String content
  ) {
    return twitch.sendChatMessage(
      recipientId,
      refreshTokenId,
      new SendChatMessageRequest(broadcasterId, broadcasterId, content)
    );
  }
}
