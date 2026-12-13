package io.github.opendonationassistant.integration.twitch;

import io.github.opendonationassistant.commons.problem.ApiProblem;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.CreateCustomRewardRequest;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.CustomReward;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.DataWrapper;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.FollowersResponse;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.GetUserResponse;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.RoleMember;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.SendAnnouncementRequest;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.SendChatMessageRequest;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.SendChatMessageResponse;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.Stream;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.SubscribeRequest;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.Subscriber;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.Subscription;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.UpdateCustomRewardRequest;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.UpdateRedemptionStatusRequest;
import io.github.opendonationassistant.integration.twitch.TwitchIdClient.GetAccessRecordResponse;
import io.github.opendonationassistant.integration.twitch.TwitchIdClient.ValidationResponse;
import io.github.opendonationassistant.rabbit.AsyncTokenRPC;
import io.github.opendonationassistant.rabbit.TokenRPC.TokenRequest;
import io.github.opendonationassistant.rabbit.TokenRPC.TokenResponse;
import io.micronaut.context.annotation.Value;
import jakarta.inject.Inject;
import jakarta.inject.Singleton;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.zalando.problem.Status;

@Singleton
public class TwitchClient {

  private static final String CANCELED_REDEMPTION_STATUS = "CANCELED";

  private final TwitchApiClient api;
  private final TwitchIdClient id;
  private final String clientId;
  private final String clientSecret;
  private final AsyncTokenRPC asyncTokenRpc;

  @Inject
  public TwitchClient(
    TwitchApiClient api,
    TwitchIdClient id,
    AsyncTokenRPC asyncTokenRpc,
    @Value("${twitch.client.id}") String clientId,
    @Value("${twitch.client.secret}") String clientSecret
  ) {
    this.api = api;
    this.id = id;
    this.asyncTokenRpc = asyncTokenRpc;
    this.clientId = clientId;
    this.clientSecret = clientSecret;
  }

  public CompletableFuture<GetAccessRecordResponse> getToken(
    Map<String, String> request
  ) {
    return id.getToken(request);
  }

  public CompletableFuture<GetAccessRecordResponse> getAppToken() {
    return id.getToken(
      Map.of(
        "client_id",
        clientId,
        "client_secret",
        clientSecret,
        "grant_type",
        "client_credentials"
      )
    );
  }

  public CompletableFuture<ValidationResponse> validate(String auth) {
    return id.validate(auth);
  }

  public CompletableFuture<DataWrapper<Subscription[]>> subscribe(
    SubscribeRequest request
  ) {
    return getAppToken()
      .thenCompose(response ->
        api.subscribe(
          clientId,
          "Bearer %s".formatted(response.accessToken()),
          request
        )
      );
  }

  public CompletableFuture<DataWrapper<Subscription[]>> getSubscriptions() {
    return getAppToken()
      .thenCompose(response ->
        api.getSubscriptions(
          clientId,
          "Bearer %s".formatted(response.accessToken())
        )
      );
  }

  public CompletableFuture<Void> deleteSubscription(
    @Nullable String status,
    @Nullable String id
  ) {
    return getAppToken()
      .thenCompose(response ->
        api.deleteSubscription(
          clientId,
          "Bearer %s".formatted(response.accessToken()),
          status,
          id
        )
      );
  }

  public CompletableFuture<DataWrapper<List<Stream>>> getStreams(
    String recipientId,
    String refreshTokenId,
    String userId,
    String type
  ) {
    return runWithToken(recipientId, refreshTokenId, auth ->
      api.getStreams(clientId, auth, userId, type)
    );
  }

  public CompletableFuture<DataWrapper<GetUserResponse>> getUser(
    String recipientId,
    String refreshTokenId,
    String login
  ) {
    return runWithToken(recipientId, refreshTokenId, auth ->
      api.getUser(clientId, auth, login)
    );
  }

  public CompletableFuture<
    DataWrapper<List<SendChatMessageResponse>>
  > sendChatMessage(
    String recipientId,
    String refreshTokenId,
    SendChatMessageRequest request
  ) {
    return runWithToken(recipientId, refreshTokenId, auth ->
      api.sendChatMessage(clientId, auth, request)
    );
  }

  public CompletableFuture<Void> sendShoutout(
    String recipientId,
    String refreshTokenId,
    String fromBroadcasterId,
    String toBroadcasterId,
    String moderatorId
  ) {
    return runWithToken(recipientId, refreshTokenId, auth ->
      api.sendShoutout(
        clientId,
        auth,
        fromBroadcasterId,
        toBroadcasterId,
        moderatorId
      )
    );
  }

  public CompletableFuture<Void> sendAnnouncement(
    String recipientId,
    String refreshTokenId,
    String broadcasterId,
    String moderatorId,
    String message,
    @Nullable String color
  ) {
    return runWithToken(recipientId, refreshTokenId, auth ->
      api.sendAnnouncement(
        clientId,
        auth,
        broadcasterId,
        moderatorId,
        new SendAnnouncementRequest(message, color)
      )
    );
  }

  public CompletableFuture<DataWrapper<Void>> pinChatMessage(
    String recipientId,
    String refreshTokenId,
    String broadcasterId,
    String moderatorId,
    String messageId,
    @Nullable Integer durationSeconds
  ) {
    return runWithToken(recipientId, refreshTokenId, auth ->
      api.pinChatMessage(
        clientId,
        auth,
        broadcasterId,
        moderatorId,
        messageId,
        durationSeconds
      )
    );
  }

  public CompletableFuture<DataWrapper<List<Subscriber>>> getSubscriber(
    String recipientId,
    String refreshTokenId,
    String broadcasterId,
    String userId
  ) {
    return runWithToken(recipientId, refreshTokenId, auth ->
      api.getSubscriber(clientId, auth, broadcasterId, userId)
    );
  }

  public CompletableFuture<DataWrapper<List<RoleMember>>> getModerator(
    String recipientId,
    String refreshTokenId,
    String broadcasterId,
    String userId
  ) {
    return runWithToken(recipientId, refreshTokenId, auth ->
      api.getModerator(clientId, auth, broadcasterId, userId)
    );
  }

  public CompletableFuture<DataWrapper<List<RoleMember>>> getVip(
    String recipientId,
    String refreshTokenId,
    String broadcasterId,
    String userId
  ) {
    return runWithToken(recipientId, refreshTokenId, auth ->
      api.getVip(clientId, auth, broadcasterId, userId)
    );
  }

  public CompletableFuture<Integer> getFollowersCount(
    String recipientId,
    String refreshTokenId,
    String broadcasterId
  ) {
    return runWithToken(recipientId, refreshTokenId, auth ->
      api.getFollowers(clientId, auth, broadcasterId, 1)
    ).thenApply(TwitchClient::knownFollowers);
  }

  private static Integer knownFollowers(
    @Nullable FollowersResponse response
  ) {
    if (response == null) {
      throw new IllegalStateException("Twitch returned no followers payload");
    }
    var total = response.total();
    if (total == null) {
      throw new IllegalStateException("Twitch returned no followers total");
    }
    return total;
  }

  public CompletableFuture<DataWrapper<List<CustomReward>>> createCustomReward(
    String recipientId,
    String refreshTokenId,
    String broadcasterId,
    CreateCustomRewardRequest request
  ) {
    return runWithToken(recipientId, refreshTokenId, auth ->
      api.createCustomReward(clientId, auth, broadcasterId, request)
    );
  }

  public CompletableFuture<DataWrapper<List<CustomReward>>> updateCustomReward(
    String recipientId,
    String refreshTokenId,
    String broadcasterId,
    String id,
    UpdateCustomRewardRequest request
  ) {
    return runWithToken(recipientId, refreshTokenId, auth ->
      api.updateCustomReward(clientId, auth, broadcasterId, id, request)
    );
  }

  public CompletableFuture<Void> deleteCustomReward(
    String recipientId,
    String refreshTokenId,
    String broadcasterId,
    String id
  ) {
    return runWithToken(recipientId, refreshTokenId, auth ->
      api.deleteCustomReward(clientId, auth, broadcasterId, id)
    );
  }

  public CompletableFuture<Void> updateRedemptionStatus(
    String recipientId,
    String refreshTokenId,
    String broadcasterId,
    String rewardId,
    String redemptionId,
    String status
  ) {
    return runWithToken(recipientId, refreshTokenId, auth ->
      api.updateRedemptionStatus(
        clientId,
        auth,
        broadcasterId,
        rewardId,
        redemptionId,
        new UpdateRedemptionStatusRequest(status)
      )
    );
  }

  public CompletableFuture<Void> cancelRedemption(
    String recipientId,
    String refreshTokenId,
    String broadcasterId,
    String rewardId,
    String redemptionId
  ) {
    return updateRedemptionStatus(
      recipientId,
      refreshTokenId,
      broadcasterId,
      rewardId,
      redemptionId,
      CANCELED_REDEMPTION_STATUS
    );
  }

  private <T> CompletableFuture<T> runWithToken(
    String recipientId,
    String refreshTokenId,
    Function<String, CompletableFuture<T>> fn
  ) {
    return asyncTokenRpc
      .token(new TokenRequest(recipientId, refreshTokenId))
      .thenCompose(token -> {
        if (token == null || token.token() == null) {
          return CompletableFuture.failedFuture(
            ApiProblem.of(
              Status.UNAUTHORIZED,
              "upstream_unauthorized",
              "Unauthorized",
              Optional.ofNullable(token)
                .map(TokenResponse::message)
                .orElse("Unauthorized")
            )
          );
        }
        var authHeader = "Bearer %s".formatted(token.token());
        return fn.apply(authHeader);
      });
  }
}
