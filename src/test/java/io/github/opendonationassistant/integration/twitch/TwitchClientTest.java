package io.github.opendonationassistant.integration.twitch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.github.opendonationassistant.integration.twitch.TwitchApiClient.CreateCustomRewardRequest;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.CustomReward;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.DataWrapper;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.FollowersResponse;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.GetUserResponse;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.SendAnnouncementRequest;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.SendChatMessageRequest;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.SendChatMessageResponse;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.Stream;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.SubscribeRequest;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.Subscription;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.Transport;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.UpdateRedemptionStatusRequest;
import io.github.opendonationassistant.integration.twitch.TwitchIdClient.GetAccessRecordResponse;
import io.github.opendonationassistant.rabbit.AsyncTokenRPC;
import io.github.opendonationassistant.rabbit.TokenRPC.TokenRequest;
import io.github.opendonationassistant.rabbit.TokenRPC.TokenResponse;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.zalando.problem.Problem;
import org.zalando.problem.Status;

public class TwitchClientTest {

  private static final String CLIENT_ID = "client-id";
  private static final String CLIENT_SECRET = "client-secret";

  private TwitchApiClient api;
  private TwitchIdClient id;
  private AsyncTokenRPC asyncTokenRpc;
  private TwitchClient client;

  @BeforeEach
  public void setUp() {
    api = mock(TwitchApiClient.class);
    id = mock(TwitchIdClient.class);
    asyncTokenRpc = mock(AsyncTokenRPC.class);
    client = new TwitchClient(api, id, asyncTokenRpc, CLIENT_ID, CLIENT_SECRET);
  }

  private void givenAppToken(String value) {
    when(id.getToken(any()))
      .thenReturn(
        CompletableFuture.completedFuture(new GetAccessRecordResponse(value, null))
      );
  }

  private void givenUserToken(String value) {
    when(asyncTokenRpc.token(any()))
      .thenReturn(CompletableFuture.completedFuture(new TokenResponse(value, "ok")));
  }

  private static SubscribeRequest subscribeRequest() {
    return new SubscribeRequest(
      "channel.follow",
      "2",
      Map.of("broadcaster_user_id", "1"),
      new Transport("webhook", "https://example.test/events", "secret")
    );
  }

  private static CreateCustomRewardRequest createRewardRequest() {
    return new CreateCustomRewardRequest(
      "Song",
      100,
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
      null
    );
  }

  @Test
  public void getAppTokenRequestsClientCredentialsGrant() {
    givenAppToken("app-token");

    var token = client.getAppToken().join();

    assertEquals("app-token", token.accessToken());
    verify(id)
      .getToken(
        Map.of(
          "client_id",
          CLIENT_ID,
          "client_secret",
          CLIENT_SECRET,
          "grant_type",
          "client_credentials"
        )
      );
  }

  @Test
  public void subscribeSendsAppTokenInBearerHeader() {
    givenAppToken("app-token");
    var request = subscribeRequest();
    when(api.subscribe(eq(CLIENT_ID), eq("Bearer app-token"), eq(request)))
      .thenReturn(
        CompletableFuture.completedFuture(
          new DataWrapper<Subscription[]>(new Subscription[0], null, null, null)
        )
      );

    client.subscribe(request).join();

    verify(api).subscribe(CLIENT_ID, "Bearer app-token", request);
  }

  @Test
  public void getSubscriptionsSendsAppTokenInBearerHeader() {
    givenAppToken("app-token");
    when(api.getSubscriptions(eq(CLIENT_ID), eq("Bearer app-token")))
      .thenReturn(
        CompletableFuture.completedFuture(
          new DataWrapper<Subscription[]>(new Subscription[0], null, null, null)
        )
      );

    client.getSubscriptions().join();

    verify(api).getSubscriptions(CLIENT_ID, "Bearer app-token");
  }

  @Test
  public void deleteSubscriptionSendsAppTokenInBearerHeader() {
    givenAppToken("app-token");
    when(
      api.deleteSubscription(
        eq(CLIENT_ID),
        eq("Bearer app-token"),
        isNull(),
        eq("sub-1")
      )
    ).thenReturn(CompletableFuture.<Void>completedFuture(null));

    client.deleteSubscription(null, "sub-1").join();

    verify(api).deleteSubscription(CLIENT_ID, "Bearer app-token", null, "sub-1");
  }

  @Test
  public void sendChatMessageUsesUserTokenFromRpc() {
    givenUserToken("user-token");
    var request = new SendChatMessageRequest("broadcaster", "sender", "hi");
    when(api.sendChatMessage(eq(CLIENT_ID), eq("Bearer user-token"), eq(request)))
      .thenReturn(
        CompletableFuture.completedFuture(
          new DataWrapper<List<SendChatMessageResponse>>(
            List.of(new SendChatMessageResponse("m-1", true)),
            null,
            null,
            null
          )
        )
      );

    client.sendChatMessage("rec-1", "rt-1", request).join();

    verify(asyncTokenRpc).token(new TokenRequest("rec-1", "rt-1"));
    verify(api).sendChatMessage(CLIENT_ID, "Bearer user-token", request);
  }

  @Test
  public void sendChatMessageFailsWithProblemWhenRpcTokenValueMissing() {
    var request = new SendChatMessageRequest("broadcaster", "sender", "hi");
    when(asyncTokenRpc.token(any()))
      .thenReturn(
        CompletableFuture.completedFuture(new TokenResponse(null, "no access token"))
      );

    var thrown = assertThrows(
      CompletionException.class,
      () -> client.sendChatMessage("rec-1", "rt-1", request).join()
    );

    var problem = assertInstanceOf(Problem.class, thrown.getCause());
    assertEquals("Unauthorized", problem.getTitle());
    assertEquals("no access token", problem.getDetail());
    assertEquals(Status.UNAUTHORIZED, problem.getStatus());
    assertEquals("upstream_unauthorized", problem.getParameters().get("code"));
    assertEquals(URI.create("/problems/upstream_unauthorized"), problem.getType());
  }

  @Test
  public void sendChatMessageFallsBackWhenRpcMessageIsMissing() {
    var tokenResponse = mock(TokenResponse.class);
    doReturn(null).when(tokenResponse).message();
    when(asyncTokenRpc.token(any()))
      .thenReturn(CompletableFuture.completedFuture(tokenResponse));
    var request = new SendChatMessageRequest("broadcaster", "sender", "hi");

    var thrown = assertThrows(
      CompletionException.class,
      () -> client.sendChatMessage("rec-1", "rt-1", request).join()
    );

    var problem = assertInstanceOf(Problem.class, thrown.getCause());
    assertEquals("Unauthorized", problem.getTitle());
    assertEquals("Unauthorized", problem.getDetail());
  }

  @Test
  public void sendChatMessageFailsWithUnauthorizedWhenRpcReturnsNoResponse() {
    when(asyncTokenRpc.token(any())).thenReturn(
      CompletableFuture.completedFuture(null)
    );
    var request = new SendChatMessageRequest("broadcaster", "sender", "hi");

    var future = client.sendChatMessage("rec-1", "rt-1", request);

    var thrown = assertThrows(CompletionException.class, future::join);
    var problem = assertInstanceOf(Problem.class, thrown.getCause());
    assertEquals("Unauthorized", problem.getTitle());
    assertEquals("Unauthorized", problem.getDetail());
    assertEquals(Status.UNAUTHORIZED, problem.getStatus());
    assertEquals("upstream_unauthorized", problem.getParameters().get("code"));
  }

  @Test
  public void sendChatMessagePropagatesTokenRpcFailure() {
    when(asyncTokenRpc.token(any()))
      .thenReturn(CompletableFuture.failedFuture(new IllegalStateException("rpc down")));
    var request = new SendChatMessageRequest("broadcaster", "sender", "hi");

    var future = client.sendChatMessage("rec-1", "rt-1", request);

    var thrown = assertThrows(CompletionException.class, future::join);
    var cause = assertInstanceOf(IllegalStateException.class, thrown.getCause());
    assertEquals("rpc down", cause.getMessage());
  }

  @Test
  public void sendAnnouncementPassesColorToApi() {
    givenUserToken("user-token");
    var expected = new SendAnnouncementRequest("hi", "green");
    when(
      api.sendAnnouncement(
        eq(CLIENT_ID),
        eq("Bearer user-token"),
        eq("b-1"),
        eq("m-1"),
        eq(expected)
      )
    ).thenReturn(CompletableFuture.<Void>completedFuture(null));

    client.sendAnnouncement("rec-1", "rt-1", "b-1", "m-1", "hi", "green").join();

    verify(api)
      .sendAnnouncement(CLIENT_ID, "Bearer user-token", "b-1", "m-1", expected);
  }

  @Test
  public void pinChatMessagePassesDurationToApi() {
    givenUserToken("user-token");
    when(
      api.pinChatMessage(
        eq(CLIENT_ID),
        eq("Bearer user-token"),
        eq("b-1"),
        eq("m-1"),
        eq("msg-1"),
        eq(30)
      )
    ).thenReturn(
      CompletableFuture.completedFuture(new DataWrapper<Void>(null, null, null, null))
    );

    client.pinChatMessage("rec-1", "rt-1", "b-1", "m-1", "msg-1", 30).join();

    verify(api)
      .pinChatMessage(CLIENT_ID, "Bearer user-token", "b-1", "m-1", "msg-1", 30);
  }

  @Test
  public void updateRedemptionStatusUsesUserTokenAndPassesIdentifiers() {
    givenUserToken("user-token");
    when(
      api.updateRedemptionStatus(
        eq(CLIENT_ID),
        eq("Bearer user-token"),
        eq("b-1"),
        eq("reward-1"),
        eq("redemption-1"),
        eq(new UpdateRedemptionStatusRequest("CANCELED"))
      )
    ).thenReturn(CompletableFuture.<Void>completedFuture(null));

    client
      .updateRedemptionStatus(
        "rec-1",
        "rt-1",
        "b-1",
        "reward-1",
        "redemption-1",
        "CANCELED"
      )
      .join();

    verify(asyncTokenRpc).token(new TokenRequest("rec-1", "rt-1"));
    verify(api)
      .updateRedemptionStatus(
        CLIENT_ID,
        "Bearer user-token",
        "b-1",
        "reward-1",
        "redemption-1",
        new UpdateRedemptionStatusRequest("CANCELED")
      );
  }

  @Test
  public void sendShoutoutPassesIdentifiersToApi() {
    givenUserToken("user-token");
    when(
      api.sendShoutout(
        eq(CLIENT_ID),
        eq("Bearer user-token"),
        eq("from-1"),
        eq("to-1"),
        eq("mod-1")
      )
    ).thenReturn(CompletableFuture.<Void>completedFuture(null));

    client.sendShoutout("rec-1", "rt-1", "from-1", "to-1", "mod-1").join();

    verify(api)
      .sendShoutout(CLIENT_ID, "Bearer user-token", "from-1", "to-1", "mod-1");
  }

  @Test
  public void getStreamsUsesUserTokenFromRpc() {
    givenUserToken("user-token");
    when(
      api.getStreams(eq(CLIENT_ID), eq("Bearer user-token"), eq("tw-1"), eq("live"))
    ).thenReturn(
      CompletableFuture.completedFuture(
        new DataWrapper<List<Stream>>(
          List.of(new Stream("thumb.jpg")),
          null,
          null,
          null
        )
      )
    );

    client.getStreams("rec-1", "rt-1", "tw-1", "live").join();

    verify(api).getStreams(CLIENT_ID, "Bearer user-token", "tw-1", "live");
  }

  @Test
  public void getUserUsesUserTokenFromRpc() {
    givenUserToken("user-token");
    when(api.getUser(eq(CLIENT_ID), eq("Bearer user-token"), eq("login")))
      .thenReturn(
        CompletableFuture.completedFuture(
          new DataWrapper<GetUserResponse>(
            new GetUserResponse("user-1", "login", "Login"),
            null,
            null,
            null
          )
        )
      );

    client.getUser("rec-1", "rt-1", "login").join();

    verify(api).getUser(CLIENT_ID, "Bearer user-token", "login");
  }

  @Test
  public void createCustomRewardSendsBroadcasterIdAsProvidedByCaller() {
    givenUserToken("user-token");
    var request = createRewardRequest();
    when(
      api.createCustomReward(
        eq(CLIENT_ID),
        eq("Bearer user-token"),
        eq("tw-1"),
        eq(request)
      )
    ).thenReturn(
      CompletableFuture.completedFuture(
        new DataWrapper<List<CustomReward>>(List.of(), null, null, null)
      )
    );

    client.createCustomReward("rec-1", "rt-1", "tw-1", request).join();

    verify(api).createCustomReward(CLIENT_ID, "Bearer user-token", "tw-1", request);
  }

  @Test
  public void getFollowersCountReturnsHelixTotal() {
    givenUserToken("user-token");
    when(api.getFollowers(eq(CLIENT_ID), eq("Bearer user-token"), eq("tw-1"), eq(1)))
      .thenReturn(
        CompletableFuture.completedFuture(
          new FollowersResponse(1234, List.of())
        )
      );

    var count = client.getFollowersCount("rec-1", "rt-1", "tw-1").join();

    assertEquals(Integer.valueOf(1234), count);
  }

  @Test
  public void getFollowersCountKeepsRealZero() {
    givenUserToken("user-token");
    when(api.getFollowers(any(), any(), any(), any()))
      .thenReturn(
        CompletableFuture.completedFuture(new FollowersResponse(0, List.of()))
      );

    var count = client.getFollowersCount("rec-1", "rt-1", "tw-1").join();

    assertEquals(Integer.valueOf(0), count);
  }

  @Test
  public void getFollowersCountFailsWhenTotalIsMissing() {
    givenUserToken("user-token");
    when(api.getFollowers(any(), any(), any(), any()))
      .thenReturn(
        CompletableFuture.completedFuture(
          new FollowersResponse(null, List.of())
        )
      );

    var thrown = assertThrows(
      CompletionException.class,
      () -> client.getFollowersCount("rec-1", "rt-1", "tw-1").join()
    );

    assertInstanceOf(IllegalStateException.class, thrown.getCause());
  }

  @Test
  public void getFollowersCountFailsWhenPayloadIsMissing() {
    givenUserToken("user-token");
    when(api.getFollowers(any(), any(), any(), any())).thenReturn(
      CompletableFuture.completedFuture(null)
    );

    var thrown = assertThrows(
      CompletionException.class,
      () -> client.getFollowersCount("rec-1", "rt-1", "tw-1").join()
    );

    assertInstanceOf(IllegalStateException.class, thrown.getCause());
  }
}
