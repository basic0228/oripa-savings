package local.oripa;

import java.io.IOException;
import java.util.Map;
import jakarta.servlet.*;
import jakarta.servlet.http.*;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.security.core.context.SecurityContextHolder;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Revoke old credentials, inactive members and expired sessions before protected requests. */
final class SessionVersionFilter extends OncePerRequestFilter {
  final AuthService auth;
  final ObjectMapper json;
  final SessionSecurityPolicy sessions;

  SessionVersionFilter(AuthService auth, ObjectMapper json, SessionSecurityPolicy sessions) {
    this.auth = auth;
    this.json = json;
    this.sessions = sessions;
  }

  @Override protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
      throws ServletException, IOException {
    SecurityConfig.Member member = SecurityConfig.memberOrNull();
    if (member != null) {
      HttpSession session = req.getSession(false);
      if (sessions.expired(session)) {
        revoke(session);
      } else {
        Map<String, Object> row;
        try {
          row = auth.db.one("memberById", Api.obj("user", member.id()));
        } catch (org.springframework.dao.DataAccessException e) {
          SecurityConfig.write(json, res, Api.fault(503, "MOCK_TEMPORARILY_UNAVAILABLE",
              "계정 상태를 확인하지 못했어요. 잠시 후 다시 시도해 주세요.", "TRY_LATER"));
          return; // Never continue to a protected handler when account status is unknown.
        }
        if (row == null || !"ACTIVE".equals(row.get("status"))
            || !(row.get("credential_version") instanceof Number version)
            || version.longValue() != member.credentialVersion()) revoke(session);
      }
    }
    chain.doFilter(req, res);
  }

  private void revoke(HttpSession session) {
    if (session != null) session.invalidate();
    SecurityContextHolder.clearContext();
  }
}