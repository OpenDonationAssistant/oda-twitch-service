package io.github.opendonationassistant.twitch.listener;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import io.github.opendonationassistant.events.widget.Widget;
import io.github.opendonationassistant.events.widget.Widget.WidgetConfig;
import io.github.opendonationassistant.events.widget.Widget.WidgetProperty;
import io.github.opendonationassistant.events.widget.WidgetChangedEvent;
import io.github.opendonationassistant.integration.media.MediaRPC;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.CustomReward;
import io.github.opendonationassistant.integration.twitch.TwitchApiClient.DataWrapper;
import io.github.opendonationassistant.integration.twitch.TwitchClient;
import io.github.opendonationassistant.twitch.repository.RewardAccessRuleData;
import io.github.opendonationassistant.twitch.repository.TwitchAccount;
import io.github.opendonationassistant.twitch.repository.TwitchAccountData;
import io.github.opendonationassistant.twitch.repository.TwitchAccountRepository;
import io.github.opendonationassistant.twitch.repository.TwitchRewardData;
import io.github.opendonationassistant.twitch.repository.TwitchRewardDataRepository;
import io.micronaut.serde.ObjectMapper;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

public class ConfigListenerTest {

  private static final RewardAccessRuleData RULE = new RewardAccessRuleData(
    "selected",
    List.of("moderator"),
    List.of("nick"),
    List.of("badnick")
  );

  private TwitchRewardDataRepository rewardRepository;
  private TwitchAccountRepository accountRepository;
  private TwitchClient twitch;
  private TwitchAccount account;
  private ConfigListener listener;

  @BeforeEach
  public void setUp() {
    rewardRepository = mock(TwitchRewardDataRepository.class);
    accountRepository = mock(TwitchAccountRepository.class);
    twitch = mock(TwitchClient.class);
    account = mock(TwitchAccount.class);
    listener = new ConfigListener(
      mock(ObjectMapper.class),
      rewardRepository,
      accountRepository,
      twitch
    );
    when(account.recipientId()).thenReturn("rec");
    when(account.refreshTokenId()).thenReturn("rt");
    when(account.twitchId()).thenReturn("b-1");
    when(accountRepository.findByRecipientId("rec")).thenReturn(
      Optional.of(account)
    );
  }

  @Test
  public void storesRuleOnNewRewardRow() throws IOException {
    givenNoReward();
    givenRewardCreated("r-1");

    listener.handle(event(mediaProperties(RULE)));

    var data = captureSavedReward();
    assertEquals("r-1", data.id());
    assertEquals("w-1", data.widgetId());
    assertEquals("music", data.type());
    assertEquals(RULE, data.allowRule());
  }

  @Test
  public void storesAllowingRuleWhenPropertyIsAbsent() throws IOException {
    givenNoReward();
    givenRewardCreated("r-1");

    listener.handle(event(mediaProperties(null)));

    assertEquals(RewardAccessRuleData.allowingAll(), captureSavedReward().allowRule());
  }

  @Test
  public void updatesRuleOnRowResolvedByRecipientAndType() throws IOException {
    var existing = new TwitchRewardData(
      "r-1",
      "rec",
      "rt",
      "other-widget",
      "music",
      RewardAccessRuleData.allowingAll()
    );
    when(rewardRepository.findByRecipientIdAndType("rec", "music")).thenReturn(
      CompletableFuture.completedFuture(Optional.of(existing))
    );
    when(rewardRepository.findOneByWidgetId("w-1")).thenReturn(
      Optional.empty()
    );
    givenRewardUpdated();

    listener.handle(event(mediaProperties(RULE)));

    verify(twitch).updateCustomReward(
      eq("rec"),
      eq("rt"),
      eq("b-1"),
      eq("r-1"),
      any()
    );
    var data = captureUpdatedReward();
    assertEquals("r-1", data.id());
    assertEquals("w-1", data.widgetId());
    assertEquals(RULE, data.allowRule());
    verify(rewardRepository, never()).findOneByWidgetId(anyString());
    verify(rewardRepository, never()).save(any());
  }

  @Test
  public void persistsRuleWhenPlatformUpdateThrows() {
    when(rewardRepository.findByRecipientIdAndType("rec", "music")).thenReturn(
      CompletableFuture.completedFuture(Optional.of(existingRow()))
    );
    when(
      twitch.updateCustomReward(eq("rec"), eq("rt"), eq("b-1"), eq("r-1"), any())
    ).thenThrow(new RuntimeException("invalid token"));

    assertThrows(
      RuntimeException.class,
      () -> listener.handle(event(mediaProperties(RULE)))
    );

    var inOrder = inOrder(rewardRepository, twitch);
    inOrder.verify(rewardRepository).update(any());
    inOrder
      .verify(twitch)
      .updateCustomReward(eq("rec"), eq("rt"), eq("b-1"), eq("r-1"), any());
    var data = captureUpdatedReward();
    assertEquals("r-1", data.id());
    assertEquals(RULE, data.allowRule());
  }

  @Test
  public void persistsRuleWhenPlatformUpdateFutureFails() {
    when(rewardRepository.findByRecipientIdAndType("rec", "music")).thenReturn(
      CompletableFuture.completedFuture(Optional.of(existingRow()))
    );
    when(
      twitch.updateCustomReward(eq("rec"), eq("rt"), eq("b-1"), eq("r-1"), any())
    ).thenReturn(CompletableFuture.failedFuture(new RuntimeException("limited")));

    assertThrows(
      RuntimeException.class,
      () -> listener.handle(event(mediaProperties(RULE)))
    );

    var data = captureUpdatedReward();
    assertEquals("r-1", data.id());
    assertEquals(RULE, data.allowRule());
  }

  @Test
  public void writesTheRowTheRedemptionResolves() throws IOException {
    var stored = new AtomicReference<>(
      new TwitchRewardData(
        "r-1",
        "rec",
        "rt",
        "other-widget",
        "music",
        RewardAccessRuleData.allowingAll()
      )
    );
    when(rewardRepository.findByRecipientIdAndType("rec", "music")).thenAnswer(
      invocation ->
        CompletableFuture.completedFuture(Optional.of(stored.get()))
    );
    doAnswer(invocation -> {
      stored.set(invocation.getArgument(0));
      return null;
    })
      .when(rewardRepository)
      .update(any());
    givenRewardUpdated();

    listener.handle(event(mediaProperties(RULE)));

    var redemptionAccount = new TwitchAccount(
      new TwitchAccountData("rec", "b-1", "login", "rt"),
      rewardRepository,
      mock(MediaRPC.class),
      mock(TwitchClient.class)
    );
    var resolved = redemptionAccount.reward("music").join().orElseThrow();

    assertEquals(stored.get().id(), resolved.data().id());
    assertEquals(RULE, resolved.data().allowRule());
  }

  @Test
  public void ignoresNonMediaWidgetUpdates() throws IOException {
    listener.handle(
      new WidgetChangedEvent(
        "updated",
        new Widget(
          "w-1",
          "donationgoal",
          1,
          "Goal",
          true,
          "rec",
          false,
          new WidgetConfig(List.of())
        ),
        "config",
        null
      )
    );

    verifyNoInteractions(rewardRepository, twitch);
  }

  @Test
  public void ignoresCreatedWidgets() throws IOException {
    listener.handle(
      new WidgetChangedEvent(
        "created",
        new Widget(
          "w-1",
          "media",
          1,
          "Media",
          true,
          "rec",
          false,
          new WidgetConfig(mediaProperties(RULE))
        ),
        "config",
        null
      )
    );

    verifyNoInteractions(rewardRepository, twitch);
  }

  private static TwitchRewardData existingRow() {
    return new TwitchRewardData(
      "r-1",
      "rec",
      "rt",
      "other-widget",
      "music",
      RewardAccessRuleData.allowingAll()
    );
  }

  private void givenNoReward() {
    when(rewardRepository.findByRecipientIdAndType("rec", "music")).thenReturn(
      CompletableFuture.completedFuture(Optional.empty())
    );
  }

  private void givenRewardCreated(String rewardId) {
    when(
      twitch.createCustomReward(eq("rec"), eq("rt"), eq("b-1"), any())
    ).thenReturn(
      CompletableFuture.completedFuture(
        new DataWrapper<>(
          List.of(
            new CustomReward(
              rewardId,
              "b-1",
              "login",
              "Name",
              "Song",
              100,
              true,
              false,
              true,
              false,
              null,
              false,
              "#000000"
            )
          ),
          null,
          null,
          null
        )
      )
    );
  }

  private void givenRewardUpdated() {
    when(
      twitch.updateCustomReward(eq("rec"), eq("rt"), eq("b-1"), any(), any())
    ).thenReturn(
      CompletableFuture.completedFuture(
        new DataWrapper<>(List.of(), null, null, null)
      )
    );
  }

  private static WidgetChangedEvent event(
    List<WidgetProperty> properties
  ) {
    return new WidgetChangedEvent(
      "updated",
      new Widget(
        "w-1",
        "media",
        1,
        "Media",
        true,
        "rec",
        false,
        new WidgetConfig(properties)
      ),
      "config",
      null
    );
  }

  private static List<WidgetProperty> mediaProperties(
    @Nullable RewardAccessRuleData rule
  ) {
    var properties = new ArrayList<WidgetProperty>();
    properties.add(property("twitchPointsRequestsEnabled", true));
    properties.add(property("music-twitch-request-title", "Song"));
    properties.add(property("music-twitch-request-cost", 100));
    if (rule != null) {
      properties.add(
        property(
          "music-twitch-request-allow",
          Map.of(
            "mode",
            rule.mode(),
            "roles",
            rule.roles(),
            "users",
            rule.users(),
            "excludedUsers",
            rule.excludedUsers()
          )
        )
      );
    }
    return properties;
  }

  private static WidgetProperty property(
    String name,
    Object value
  ) {
    return new WidgetProperty(name, name, "STRING", value);
  }

  private TwitchRewardData captureSavedReward() {
    var captor = ArgumentCaptor.forClass(TwitchRewardData.class);
    verify(rewardRepository).save(captor.capture());
    return captor.getValue();
  }

  private TwitchRewardData captureUpdatedReward() {
    var captor = ArgumentCaptor.forClass(TwitchRewardData.class);
    verify(rewardRepository).update(captor.capture());
    return captor.getValue();
  }
}
