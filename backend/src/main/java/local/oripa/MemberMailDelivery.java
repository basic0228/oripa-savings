package local.oripa;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import jakarta.annotation.PreDestroy;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import static local.oripa.Api.fault;

/** Stub messages exist only in the dedicated test DB JVM. */
@Service
class MemberMailDelivery {
  record Message(String purpose, String to, String link) {}

  final boolean enabled;
  final String mode;
  final ResendMemberMail resend;
  private final List<Message> messages = new ArrayList<>();
  boolean failNext;

  MemberMailDelivery(Environment env, RuntimePolicy policy) {
    mode = env.getProperty("oripa.mail-delivery", "DISABLED");
    if (!Set.of("DISABLED", "LOCAL_STUB", "RESEND").contains(mode)) {
      throw new IllegalStateException("Unsupported mail delivery mode");
    }
    if (mode.equals("LOCAL_STUB") && (policy.publicMode || !env.getProperty("spring.datasource.url", "")
        .matches("jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/oripa_mock_test"))) {
      throw new IllegalStateException("Mail stub requires the isolated local test database");
    }
    enabled = !mode.equals("DISABLED");
    resend = mode.equals("RESEND") ? new ResendMemberMail(env, policy) : null;
  }

  synchronized void sendStub(Message message) {
    if (!mode.equals("LOCAL_STUB")) throw new IllegalStateException("Mail stub is disabled");
    if (failNext) {
      failNext = false;
      throw fault(503, "MAIL_UNAVAILABLE", "이메일 요청을 처리하지 못했어요. 잠시 후 다시 시도해 주세요.", "TRY_LATER");
    }
    while (messages.size() >= 100) messages.remove(0);
    messages.add(message);
  }

  @PreDestroy void stop() {
    if (resend != null) resend.close();
  }

  synchronized List<Message> testMessages() { return List.copyOf(messages); }
  synchronized void clearTestMessages() { messages.clear(); }
}
