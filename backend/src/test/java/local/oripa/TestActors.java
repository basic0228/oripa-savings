package local.oripa;
import java.util.*;
import java.util.function.Supplier;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
final class TestActors {
  static final UUID DEMO=UUID.fromString("00000000-0000-4000-8000-000000000001");
  static void demo(){var c=SecurityContextHolder.createEmptyContext();c.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(new SecurityConfig.Member(DEMO,"fixture@example.invalid","Fixture"),null,List.of(new SimpleGrantedAuthority("ROLE_MEMBER"))));SecurityContextHolder.setContext(c);}
  static <T>T asDemo(Supplier<T> work){var old=SecurityContextHolder.getContext();try{demo();return work.get();}finally{SecurityContextHolder.setContext(old);}}
}
