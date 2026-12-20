package io.github.opendonationassistant.twitch.listener.handler;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.github.opendonationassistant.events.twitch.TwitchFollowersRPC;
import io.github.opendonationassistant.integration.twitch.TwitchClient;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;

public class FollowersCountHandlerTest {

  private TwitchClient twitch = mock(TwitchClient.class);
  private FollowersCountHandler handler = new FollowersCountHandler(twitch);

  private static TwitchFollowersRPC.FollowersCountRequest request() {
    return new TwitchFollowersRPC.FollowersCountRequest(
      "rec",
      "rt-1",
      "tw-1"
    );
  }

  @Test
  public void returnsFollowersCount() {
    when(twitch.getFollowersCount("rec", "rt-1", "tw-1")).thenReturn(
      CompletableFuture.completedFuture(8)
    );

    var response = handler.handle(request());

    assertEquals(Integer.valueOf(8), response.followers());
    assertEquals("", response.message());
  }

  @Test
  public void returnsNullCountAndDeepestErrorMessageOnFailure() {
    when(twitch.getFollowersCount("rec", "rt-1", "tw-1")).thenReturn(
      CompletableFuture.failedFuture(
        new IllegalStateException(
          "followers request failed",
          new RuntimeException("unauthorized")
        )
      )
    );

    var response = assertDoesNotThrow(() -> handler.handle(request()));

    assertNull(response.followers());
    assertEquals("unauthorized", response.message());
  }
}
