package io.github.opendonationassistant.integration.twitch;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.micronaut.http.annotation.Body;
import io.micronaut.http.annotation.Delete;
import io.micronaut.http.annotation.Get;
import io.micronaut.http.annotation.Header;
import io.micronaut.http.annotation.Patch;
import io.micronaut.http.annotation.Post;
import io.micronaut.http.annotation.Put;
import io.micronaut.http.annotation.QueryValue;
import io.micronaut.http.client.annotation.Client;
import io.micronaut.retry.annotation.Retryable;
import io.micronaut.serde.annotation.Serdeable;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.jspecify.annotations.Nullable;

@Client("twitch-api")
public interface TwitchApiClient {
  @Retryable
  @Post("/helix/eventsub/subscriptions")
  public CompletableFuture<DataWrapper<Subscription[]>> subscribe(
    @Header("Client-Id") String clientId,
    @Header("Authorization") String auth,
    @Body SubscribeRequest request
  );

  @Retryable
  @Get("/helix/eventsub/subscriptions")
  public CompletableFuture<DataWrapper<Subscription[]>> getSubscriptions(
    @Header("Client-Id") String clientId,
    @Header("Authorization") String auth
  );

  @Retryable
  @Delete("/helix/eventsub/subscriptions")
  public CompletableFuture<Void> deleteSubscription(
    @Header("Client-Id") String clientId,
    @Header("Authorization") String auth,
    @Nullable @QueryValue("status") String status,
    @Nullable @QueryValue("id") String id
  );

  @Retryable
  @Get("/helix/streams")
  public CompletableFuture<DataWrapper<List<Stream>>> getStreams(
    @Header("Client-Id") String clientId,
    @Header("Authorization") String auth,
    @QueryValue("user_id") String userId,
    @QueryValue("type") String type
  );

  @Retryable
  @Get("/helix/users")
  public CompletableFuture<DataWrapper<GetUserResponse>> getUser(
    @Header("Client-Id") String clientId,
    @Header("Authorization") String auth,
    @QueryValue("login") String login
  );

  @Retryable(attempts = "1")
  @Get("/helix/subscriptions")
  public CompletableFuture<DataWrapper<List<Subscriber>>> getSubscriber(
    @Header("Client-Id") String clientId,
    @Header("Authorization") String auth,
    @QueryValue("broadcaster_id") String broadcasterId,
    @QueryValue("user_id") String userId
  );

  @Retryable(attempts = "1")
  @Get("/helix/moderation/moderators")
  public CompletableFuture<DataWrapper<List<RoleMember>>> getModerator(
    @Header("Client-Id") String clientId,
    @Header("Authorization") String auth,
    @QueryValue("broadcaster_id") String broadcasterId,
    @QueryValue("user_id") String userId
  );

  @Retryable(attempts = "1")
  @Get("/helix/channels/vips")
  public CompletableFuture<DataWrapper<List<RoleMember>>> getVip(
    @Header("Client-Id") String clientId,
    @Header("Authorization") String auth,
    @QueryValue("broadcaster_id") String broadcasterId,
    @QueryValue("user_id") String userId
  );

  @Retryable(attempts = "1")
  @Get("/helix/channels/followers")
  public CompletableFuture<FollowersResponse> getFollowers(
    @Header("Client-Id") String clientId,
    @Header("Authorization") String auth,
    @QueryValue("broadcaster_id") String broadcasterId,
    @QueryValue("first") Integer first
  );

  @Retryable
  @Post("/helix/chat/messages")
  CompletableFuture<DataWrapper<List<SendChatMessageResponse>>> sendChatMessage(
    @Header("Client-Id") String clientId,
    @Header("Authorization") String auth,
    @Body SendChatMessageRequest request
  );

  @Retryable
  @Post("/helix/chat/shoutouts")
  CompletableFuture<Void> sendShoutout(
    @Header("Client-Id") String clientId,
    @Header("Authorization") String auth,
    @QueryValue("from_broadcaster_id") String fromBroadcasterId,
    @QueryValue("to_broadcaster_id") String toBroadcasterId,
    @QueryValue("moderator_id") String moderatorId
  );

  @Retryable
  @Post("/helix/chat/announcements")
  CompletableFuture<Void> sendAnnouncement(
    @Header("Client-Id") String clientId,
    @Header("Authorization") String auth,
    @QueryValue("broadcaster_id") String broadcasterId,
    @QueryValue("moderator_id") String moderatorId,
    @Body SendAnnouncementRequest request
  );

  @Retryable
  @Put("/helix/chat/pins")
  CompletableFuture<DataWrapper<Void>> pinChatMessage(
    @Header("Client-Id") String clientId,
    @Header("Authorization") String auth,
    @QueryValue("broadcaster_id") String broadcasterId,
    @QueryValue("moderator_id") String moderatorId,
    @QueryValue("message_id") String messageId,
    @Nullable @QueryValue("duration_seconds") Integer durationSeconds
  );

  @Retryable
  @Post("/helix/channel_points/custom_rewards")
  CompletableFuture<DataWrapper<List<CustomReward>>> createCustomReward(
    @Header("Client-Id") String clientId,
    @Header("Authorization") String auth,
    @QueryValue("broadcaster_id") String broadcasterId,
    @Body CreateCustomRewardRequest request
  );

  @Retryable
  @Patch("/helix/channel_points/custom_rewards")
  CompletableFuture<DataWrapper<List<CustomReward>>> updateCustomReward(
    @Header("Client-Id") String clientId,
    @Header("Authorization") String auth,
    @QueryValue("broadcaster_id") String broadcasterId,
    @QueryValue("id") String id,
    @Body UpdateCustomRewardRequest request
  );

  @Retryable
  @Delete("/helix/channel_points/custom_rewards")
  CompletableFuture<Void> deleteCustomReward(
    @Header("Client-Id") String clientId,
    @Header("Authorization") String auth,
    @QueryValue("broadcaster_id") String broadcasterId,
    @QueryValue("id") String id
  );

  @Retryable
  @Patch("/helix/channel_points/custom_rewards/redemptions")
  CompletableFuture<Void> updateRedemptionStatus(
    @Header("Client-Id") String clientId,
    @Header("Authorization") String auth,
    @QueryValue("broadcaster_id") String broadcasterId,
    @QueryValue("reward_id") String rewardId,
    @QueryValue("id") String redemptionId,
    @Body UpdateRedemptionStatusRequest request
  );

  @Serdeable
  public static record UpdateRedemptionStatusRequest(String status) {}

  @Serdeable
  public static record SubscribeRequest(
    String type,
    String version,
    Map<String, String> condition,
    Transport transport
  ) {}

  @Serdeable
  public static record Subscription(
    String id,
    String type,
    String version,
    Map<String, String> condition,
    Transport transport
  ) {}

  @Serdeable
  public static record Transport(
    String method,
    String callback,
    String secret
  ) {}

  @Serdeable
  public static record SubscribeResponse(Integer total) {}

  @Serdeable
  public static record DataWrapper<T>(
    @Nullable T data,
    @Nullable String error,
    @Nullable String message,
    @Nullable Integer status
  ) {}

  @Serdeable
  public static record GetUserResponse(
    String id,
    String login,
    String display_name
  ) {}

  @Serdeable
  public static record Stream(
    @JsonProperty("thumbnail_url") String thumbnailUrl
  ) {}

  @Serdeable
  public static record Subscriber(
    @JsonProperty("user_id") String userId,
    @JsonProperty("user_login") String userLogin
  ) {}

  @Serdeable
  public static record RoleMember(
    @JsonProperty("user_id") String userId,
    @JsonProperty("user_login") String userLogin
  ) {}

  @Serdeable
  public static record FollowersResponse(
    @Nullable Integer total,
    @Nullable List<Follower> data
  ) {}

  @Serdeable
  public static record Follower(
    @JsonProperty("user_id") String userId,
    @JsonProperty("user_login") String userLogin,
    @JsonProperty("user_name") String userName,
    @JsonProperty("followed_at") String followedAt
  ) {}

  @Serdeable
  public static record SendChatMessageRequest(
    @JsonProperty("broadcaster_id") String broadcasterId,
    @JsonProperty("sender_id") String senderId,
    String message
  ) {}

  @Serdeable
  public static record SendChatMessageResponse(
    @JsonProperty("message_id") String messageId,
    @JsonProperty("is_sent") boolean isSent
  ) {}

  @Serdeable
  public static record SendAnnouncementRequest(
    String message,
    @Nullable String color
  ) {}

  @Serdeable
  public static record CustomReward(
    String id,
    @JsonProperty("broadcaster_id") String broadcasterId,
    @JsonProperty("broadcaster_login") String broadcasterLogin,
    @JsonProperty("broadcaster_name") String broadcasterName,
    String title,
    Integer cost,
    @JsonProperty("is_enabled") Boolean isEnabled,
    @JsonProperty("is_paused") Boolean isPaused,
    @JsonProperty("is_in_stock") Boolean isInStock,
    @JsonProperty(
      "should_redemptions_skip_request_queue"
    ) Boolean shouldRedemptionsSkipRequestQueue,
    @Nullable String prompt,
    @JsonProperty("is_user_input_required") Boolean isUserInputRequired,
    @JsonProperty("background_color") String backgroundColor
  ) {}

  @Serdeable
  public static record CreateCustomRewardRequest(
    String title,
    Integer cost,
    @Nullable String prompt,
    @Nullable @JsonProperty("is_enabled") Boolean isEnabled,
    @Nullable @JsonProperty("background_color") String backgroundColor,
    @Nullable @JsonProperty(
      "is_user_input_required"
    ) Boolean isUserInputRequired,
    @Nullable @JsonProperty(
      "is_max_per_stream_enabled"
    ) Boolean isMaxPerStreamEnabled,
    @Nullable @JsonProperty("max_per_stream") Integer maxPerStream,
    @Nullable @JsonProperty(
      "is_max_per_user_per_stream_enabled"
    ) Boolean isMaxPerUserPerStreamEnabled,
    @Nullable @JsonProperty(
      "max_per_user_per_stream"
    ) Integer maxPerUserPerStream,
    @Nullable @JsonProperty(
      "is_global_cooldown_enabled"
    ) Boolean isGlobalCooldownEnabled,
    @Nullable @JsonProperty(
      "global_cooldown_seconds"
    ) Integer globalCooldownSeconds,
    @Nullable @JsonProperty(
      "should_redemptions_skip_request_queue"
    ) Boolean shouldRedemptionsSkipRequestQueue
  ) {}

  @Serdeable
  public static record UpdateCustomRewardRequest(
    @Nullable String title,
    @Nullable Integer cost,
    @Nullable String prompt,
    @Nullable @JsonProperty("is_enabled") Boolean isEnabled,
    @Nullable @JsonProperty("background_color") String backgroundColor,
    @Nullable @JsonProperty(
      "is_user_input_required"
    ) Boolean isUserInputRequired,
    @Nullable @JsonProperty(
      "is_max_per_stream_enabled"
    ) Boolean isMaxPerStreamEnabled,
    @Nullable @JsonProperty("max_per_stream") Integer maxPerStream,
    @Nullable @JsonProperty(
      "is_max_per_user_per_stream_enabled"
    ) Boolean isMaxPerUserPerStreamEnabled,
    @Nullable @JsonProperty(
      "max_per_user_per_stream"
    ) Integer maxPerUserPerStream,
    @Nullable @JsonProperty(
      "is_global_cooldown_enabled"
    ) Boolean isGlobalCooldownEnabled,
    @Nullable @JsonProperty(
      "global_cooldown_seconds"
    ) Integer globalCooldownSeconds,
    @Nullable @JsonProperty(
      "should_redemptions_skip_request_queue"
    ) Boolean shouldRedemptionsSkipRequestQueue,
    @Nullable @JsonProperty("is_paused") Boolean isPaused
  ) {}
}
