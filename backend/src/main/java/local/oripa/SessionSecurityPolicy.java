package local.oripa;

import java.time.Clock;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Local session lifetime policy, not an identity-assurance or financial authorization policy. */
@Component
final class SessionSecurityPolicy {
  static final String AUTHENTICATED_AT = "oripa.authenticatedAtMillis";
  final int idleSeconds;
  final long absoluteMillis;
  final Clock clock;

  SessionSecurityPolicy(@Value("${oripa.session-idle-seconds:1800}") int idleSeconds,
      @Value("${oripa.session-absolute-seconds:43200}") int absoluteSeconds, Clock clock) {
    if (idleSeconds < 2 || idleSeconds > 86400) throw new IllegalArgumentException("Session idle interval out of range");
    if (absoluteSeconds < 60 || absoluteSeconds > 86400 || absoluteSeconds < idleSeconds)
      throw new IllegalArgumentException("Session absolute interval out of range");
    this.idleSeconds = idleSeconds;
    this.absoluteMillis = absoluteSeconds * 1000L;
    this.clock = clock;
  }

  void authenticated(HttpSession session) {
    session.setMaxInactiveInterval(idleSeconds);
    session.setAttribute(AUTHENTICATED_AT, clock.millis());
  }

  boolean expired(HttpSession session) {
    if (session == null) return true;
    Object issued = session.getAttribute(AUTHENTICATED_AT);
    if (!(issued instanceof Long at)) return true; // Older or malformed sessions must reauthenticate.
    long now = clock.millis();
    return at > now || at <= now - absoluteMillis;
  }
}