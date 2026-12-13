package io.github.opendonationassistant.twitch.repository;

import io.github.opendonationassistant.integration.media.MediaRPC;
import io.github.opendonationassistant.integration.twitch.TwitchClient;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

public class TwitchAccount {

  private final TwitchAccountData data;
  private final TwitchRewardDataRepository rewards;
  private final MediaRPC mediaRPC;
  private final TwitchClient twitch;
  private final TwitchChat chat;

  public TwitchAccount(
    TwitchAccountData data,
    TwitchRewardDataRepository rewards,
    MediaRPC mediaRPC,
    TwitchClient twitch
  ) {
    this.data = data;
    this.rewards = rewards;
    this.mediaRPC = mediaRPC;
    this.twitch = twitch;
    this.chat = new TwitchChat(twitch, data);
  }

  public TwitchAccountData data() {
    return data;
  }

  public String recipientId() {
    return data.recipientId();
  }

  public String twitchId() {
    return data.twitchId();
  }

  public String refreshTokenId() {
    return data.refreshTokenId();
  }

  public TwitchChat chat() {
    return chat;
  }

  public CompletableFuture<Optional<TwitchReward>> reward(String type) {
    return rewards
      .findByRecipientIdAndType(data.recipientId(), type)
      .thenApply(found ->
        found.map(it ->
          new TwitchReward(
            it,
            mediaRPC,
            this,
            twitch,
            new RewardAccessRule(it.allowRule(), this, twitch)
          )
        )
      );
  }
}
