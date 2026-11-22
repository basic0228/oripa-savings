package local.oripa;

import java.net.URI;
import java.time.Duration;

/** Pure transactional template: no fetches, remote assets, or access to the recipient or provider key. */
final class MemberMailTemplate {
  static final String BRAND = "티끌 모아 도감";
  private static final String IGNORE = "본인이 요청하지 않았다면 이 메일을 무시해 주세요.";
  private static final String SAFETY = "티끌 모아 도감은 이메일로 비밀번호나 인증 정보를 요구하지 않아요.";

  enum Purpose {
    VERIFY_EMAIL("이메일 인증", "이메일 인증하기", "verify-email", Duration.ofHours(24),
        "가입 또는 인증 안내 재요청에 따라 보내드렸어요. 아래 버튼을 눌러 가입한 이메일을 확인해 주세요."),
    RESET_PASSWORD("비밀번호 재설정", "비밀번호 재설정하기", "reset-password", Duration.ofMinutes(30),
        "비밀번호 재설정 요청을 받아 보내드렸어요. 아래 버튼을 눌러 새 비밀번호를 정해 주세요.");

    final String title, action, route, context;
    final Duration validity;

    Purpose(String title, String action, String route, Duration validity, String context) {
      this.title = title;
      this.action = action;
      this.route = route;
      this.validity = validity;
      this.context = context;
    }

    String validityLabel() {
      long minutes = validity.toMinutes();
      return minutes % 60 == 0 ? (minutes / 60) + "시간" : minutes + "분";
    }
  }

  record Content(String subject, String text, String html) {}

  static Content render(Purpose purpose, String approvedOrigin, String link) {
    // The caller already validates the configured origin against RuntimePolicy's approved list.
    URI origin = URI.create(approvedOrigin);
    String host = origin.getHost();
    String expected = approvedOrigin + "/#/" + purpose.route + "?token=";
    if (!"https".equals(origin.getScheme()) || host == null || !link.startsWith(expected)
        || !link.substring(expected.length()).matches("[A-Za-z0-9_-]{1,128}")) {
      throw new IllegalArgumentException("Invalid member email destination");
    }
    String expiry = "이 링크는 발급 후 " + purpose.validityLabel() + " 동안 한 번만 사용할 수 있어요.";
    String trustedHost = "링크를 열기 전에 주소의 도메인이 " + host + "인지 확인해 주세요.";
    String subject = "[" + BRAND + "] " + purpose.title + " 안내";
    String text = String.join("\n\n", BRAND + "\n" + purpose.title + " 안내",
        purpose.context, purpose.action + "\n" + link, expiry, trustedHost, IGNORE, SAFETY);
    String html = """
        <!doctype html>
        <html lang="ko">
        <head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>%s</title></head>
        <body style="margin:0;padding:0;background:#f5f1e7;color:#22364f;font-family:Arial,'Malgun Gothic',sans-serif">
        <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="background:#f5f1e7">
         <tr><td align="center" style="padding:24px 12px">
          <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="max-width:520px;background:#fffdf8;border:1px solid #e4d7ba;border-radius:18px;text-align:left">
           <tr><td style="padding:26px 22px 14px;border-bottom:1px solid #e4d7ba">
            <p style="margin:0 0 6px;color:#6b562e;font-size:14px;font-weight:bold">%s</p>
            <h1 style="margin:0;color:#22364f;font-size:26px;line-height:1.35">%s 안내</h1>
           </td></tr>
           <tr><td style="padding:20px 22px">
            <p style="margin:0 0 18px;font-size:16px;line-height:1.65">%s</p>
            <table role="presentation" cellspacing="0" cellpadding="0"><tr><td bgcolor="#304966" style="border-radius:8px">
             <a href="%s" style="display:inline-block;padding:13px 18px;border-radius:8px;background:#304966;color:#ffffff;text-decoration:none;font-size:16px;font-weight:bold;line-height:1.25">%s</a>
            </td></tr></table>
            <p style="margin:18px 0 0;font-size:14px;line-height:1.6">%s</p>
            <p style="margin:10px 0 4px;font-size:13px;line-height:1.6">버튼이 열리지 않으면 이 주소를 브라우저에 붙여 넣어 주세요.</p>
            <p style="margin:0;font-size:13px;line-height:1.55;overflow-wrap:anywhere;word-break:break-all"><a href="%s" style="color:#304966;text-decoration:underline">%s</a></p>
           </td></tr>
           <tr><td style="padding:16px 22px 20px;border-top:1px solid #e4d7ba;font-size:13px;line-height:1.65;color:#3f5063">
            <p style="margin:0 0 5px">%s</p><p style="margin:0 0 5px">%s</p><p style="margin:0">%s</p>
           </td></tr>
          </table>
         </td></tr>
        </table>
        </body></html>
        """.formatted(htmlEscape(subject), htmlEscape(BRAND), htmlEscape(purpose.title), htmlEscape(purpose.context),
        htmlEscape(link), htmlEscape(purpose.action), htmlEscape(expiry), htmlEscape(link), htmlEscape(link),
        htmlEscape(trustedHost), htmlEscape(IGNORE), htmlEscape(SAFETY));
    return new Content(subject, text, html);
  }

  static String htmlEscape(String value) {
    return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;").replace("'", "&#39;");
  }

  private MemberMailTemplate() {}
}
