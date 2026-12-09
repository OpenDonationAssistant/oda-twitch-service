package io.github.opendonationassistant.twitch.repository;

import io.micronaut.serde.annotation.Serdeable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

@Serdeable
public record RewardAccessRuleData(
  @Nullable String mode,
  List<String> roles,
  List<String> users,
  List<String> excludedUsers
) {
  private static final String KEY_MODE = "mode";
  private static final String KEY_ROLES = "roles";
  private static final String KEY_USERS = "users";
  private static final String KEY_EXCLUDED_USERS = "excludedUsers";
  private static final String MODE_SELECTED = "selected";

  public enum Mode {
    ALL("all"),
    SELECTED("selected");

    private final String id;

    Mode(String id) {
      this.id = id;
    }

    public String id() {
      return id;
    }
  }

  public enum Role {
    BROADCASTER("broadcaster", "Стример"),
    MODERATOR("moderator", "Модератор"),
    VIP("vip", "VIP"),
    SUBSCRIBER("subscriber", "Подписчик");

    private final String id;
    private final String label;

    Role(String id, String label) {
      this.id = id;
      this.label = label;
    }

    public String id() {
      return id;
    }

    public String label() {
      return label;
    }

    public static Optional<Role> of(@Nullable String id) {
      if (id == null) {
        return Optional.empty();
      }
      final var normalized = id.strip().toLowerCase(Locale.ROOT);
      for (var role : values()) {
        if (role.id.equals(normalized)) {
          return Optional.of(role);
        }
      }
      return Optional.empty();
    }
  }

  public RewardAccessRuleData {
    roles = roles == null ? List.of() : List.copyOf(roles);
    users = users == null ? List.of() : List.copyOf(users);
    excludedUsers = excludedUsers == null
      ? List.of()
      : List.copyOf(excludedUsers);
  }

  public static RewardAccessRuleData allowingAll() {
    return new RewardAccessRuleData(
      Mode.ALL.id(),
      List.of(),
      List.of(),
      List.of()
    );
  }

  public static RewardAccessRuleData from(@Nullable Object value) {
    if (!(value instanceof Map<?, ?> properties)) {
      return allowingAll();
    }
    return new RewardAccessRuleData(
      stringValue(properties.get(KEY_MODE)),
      stringList(properties.get(KEY_ROLES)),
      stringList(properties.get(KEY_USERS)),
      stringList(properties.get(KEY_EXCLUDED_USERS))
    );
  }

  public Mode resolvedMode() {
    if (mode == null) {
      return Mode.ALL;
    }
    return switch (mode.strip().toLowerCase(Locale.ROOT)) {
      case MODE_SELECTED -> Mode.SELECTED;
      default -> Mode.ALL;
    };
  }

  public boolean allowsUser(@Nullable String nickname) {
    return containsNickname(users, nickname);
  }

  public boolean excludesUser(@Nullable String nickname) {
    return containsNickname(excludedUsers, nickname);
  }

  public List<Role> requestedRoles() {
    return roles
      .stream()
      .map(Role::of)
      .flatMap(Optional::stream)
      .distinct()
      .toList();
  }

  private static boolean containsNickname(
    List<String> entries,
    @Nullable String nickname
  ) {
    if (nickname == null) {
      return false;
    }
    final var viewer = nickname.strip();
    if (viewer.isEmpty()) {
      return false;
    }
    for (var entry : entries) {
      final var stored = normalizeNickname(entry);
      if (!stored.isEmpty() && viewer.equalsIgnoreCase(stored)) {
        return true;
      }
    }
    return false;
  }

  private static @Nullable String stringValue(@Nullable Object value) {
    return value instanceof String text ? text : null;
  }

  private static List<String> stringList(@Nullable Object value) {
    if (!(value instanceof List<?> items)) {
      return List.of();
    }
    final var result = new ArrayList<String>();
    for (var item : items) {
      if (item instanceof String text) {
        result.add(text);
      }
    }
    return List.copyOf(result);
  }

  private static String normalizeNickname(String entry) {
    final var trimmed = entry.strip();
    if (!trimmed.startsWith("@")) {
      return trimmed;
    }
    return trimmed.substring(1).strip();
  }
}
