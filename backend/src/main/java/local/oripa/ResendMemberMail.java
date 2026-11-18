package local.oripa;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.env.Environment;

import static local.oripa.Api.fault;

final class ResendMemberMail implements AutoCloseable {
  enum Result { SENT, REJECTED, UNKNOWN }

  private static final URI SEND_ENDPOINT = URI.create("https://api.resend.com/emails");
  private static final Logger LOG = LoggerFactory.getLogger(ResendMemberMail.class);
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final int QUEUE_CAPACITY = 32;

  final String origin;
  private final String key;
  private final String from;
  private final HttpClient http;
  private final ThreadPoolExecutor worker;

  ResendMemberMail(Environment env, RuntimePolicy policy) {
    this(env, policy, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
        .followRedirects(HttpClient.Redirect.NEVER).build());
  }

  ResendMemberMail(Environment env, RuntimePolicy policy, HttpClient http) {
    key = env.getProperty("oripa.resend.api-key", "");
    from = env.getProperty("oripa.resend.from", "noreply@auth.bitstobinder.com");
    origin = env.getProperty("oripa.resend.link-origin", "https://bitstobinder.com");
    if (!policy.publicMode || !policy.publicOrigins.contains(origin)
        || !key.matches("re_[A-Za-z0-9_-]+")
        || !from.matches("[a-z0-9._+-]+@auth\\.bitstobinder\\.com")) {
      throw new IllegalStateException("Resend requires an approved HTTPS origin, sender and configured API key");
    }
    this.http = http;
    worker = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(QUEUE_CAPACITY), task -> {
          Thread thread = new Thread(task, "oripa-member-mail");
          thread.setDaemon(true);
          return thread;
        });
  }

  boolean enqueue(Runnable task, boolean reportUnavailable) {
    try {
      worker.execute(() -> {
        try {
          task.run();
        } catch (RuntimeException ex) {
          LOG.warn("member_mail_job_failed type={}", ex.getClass().getSimpleName());
        }
      });
      return true;
    } catch (RejectedExecutionException ex) {
      LOG.warn("member_mail_queue_unavailable");
      if (reportUnavailable) {
        throw fault(503, "MAIL_UNAVAILABLE", "메일 요청이 많아요. 잠시 후 다시 시도해 주세요.", "TRY_LATER");
      }
      return false;
    }
  }

  Result send(UUID id, MemberMailDelivery.Message message) {
    boolean verification = message.purpose().equals("VERIFY_EMAIL");
    String title = verification ? "이메일 인증" : "비밀번호 재설정";
    String expiry = verification ? "24시간" : "30분";
    String body = "티끌모아도감 " + title + " 링크예요. 아래 링크를 열고 화면의 안내를 따라 주세요.\n\n"
        + message.link() + "\n\n이 링크는 " + expiry + " 동안 한 번만 사용할 수 있어요. "
        + "본인이 요청한 적이 없다면 이 메일을 무시해 주세요.";

    boolean previousOutcomeUnknown = false;
    for (int attempt = 0; attempt < 2; attempt++) {
      try {
        HttpRequest request = HttpRequest.newBuilder(SEND_ENDPOINT)
            .timeout(Duration.ofSeconds(10))
            .header("Authorization", "Bearer " + key)
            .header("Content-Type", "application/json")
            .header("Idempotency-Key", "oripa-member-mail/" + id)
            .POST(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(Map.of(
                "from", from, "to", List.of(message.to()), "subject", "[티끌모아도감] " + title,
                "text", body))))
            .build();
        int status = http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
        if (status >= 200 && status < 300) return Result.SENT;
        LOG.warn("member_mail_provider_status status={}", status);
        if (status != 429 && status < 500) {
          return previousOutcomeUnknown || status == 409 ? Result.UNKNOWN : Result.REJECTED;
        }
        previousOutcomeUnknown |= status >= 500;
      } catch (IOException ex) {
        previousOutcomeUnknown = true;
        LOG.warn("member_mail_provider_io type={}", ex.getClass().getSimpleName());
      } catch (InterruptedException ex) {
        Thread.currentThread().interrupt();
        return Result.UNKNOWN;
      }
      if (attempt == 0) {
        try {
          Thread.sleep(1000);
        } catch (InterruptedException ex) {
          Thread.currentThread().interrupt();
          return previousOutcomeUnknown ? Result.UNKNOWN : Result.REJECTED;
        }
      }
    }
    return previousOutcomeUnknown ? Result.UNKNOWN : Result.REJECTED;
  }

  @Override
  public void close() {
    worker.shutdownNow();
  }
}
