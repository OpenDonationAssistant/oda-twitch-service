package io.github.opendonationassistant.twitch.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

public class TwitchRewardDataTest {

  @Test
  public void defaultsRuleOfConvenienceConstructorToAllowingEveryone() {
    var data = new TwitchRewardData(
      "id",
      "recipientId",
      "refreshTokenId",
      "widgetId",
      "music"
    );

    assertEquals(
      RewardAccessRuleData.allowingAll(),
      data.allowRule()
    );
  }

  @Test
  public void keepsConfiguredSelectedRule() {
    var configured = new RewardAccessRuleData(
      "selected",
      List.of("moderator"),
      List.of(),
      List.of()
    );

    var data = new TwitchRewardData(
      "id",
      "recipientId",
      "refreshTokenId",
      "widgetId",
      "music",
      configured
    );

    assertEquals(configured, data.allowRule());
    assertEquals(
      RewardAccessRuleData.Mode.SELECTED,
      data.allowRule().resolvedMode()
    );
  }
}
