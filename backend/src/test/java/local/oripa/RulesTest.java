package local.oripa;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class RulesTest {
  Models.Create request(UUID key){return new Models.Create(UUID.fromString("30000000-0000-4000-8000-000000000001"),UUID.fromString("20000000-0000-4000-8000-000000000001"),UUID.fromString("40000000-0000-4000-8000-000000000001"),UUID.fromString("40000000-0000-4000-8000-000000000002"),key);}
  @Test void canonicalHashExcludesRequestKey(){assertArrayEquals(request(UUID.randomUUID()).hash(),request(UUID.randomUUID()).hash());assertEquals(32,request(UUID.randomUUID()).hash().length);}
  @Test void debitOnlyCannotBecomeFailed(){assertFalse(Models.allows("DEBIT_ONLY","FAILED"));assertTrue(Models.allows("DEBIT_ONLY","SUCCEEDED"));assertTrue(Models.allows("DEBIT_ONLY","REVERSED"));}
  @Test void terminalStatesNeverRegress(){assertFalse(Models.allows("SUCCEEDED","PROCESSING"));assertFalse(Models.allows("REVERSED","SUCCEEDED"));assertFalse(Models.allows("UNKNOWN","PROCESSING"));}
  @Test void koreanMonthHasUtcBoundary(){assertArrayEquals(new String[]{"2026-09-30T15:00:00Z","2026-10-31T15:00:00Z"},Models.monthBounds("2026-10"));}
  @Test void rejectLiveAndExternalConfiguration(){
    MockEnvironment live=new MockEnvironment().withProperty("oripa.finance-provider","LIVE");assertThrows(IllegalStateException.class,()->Application.guard(live));
    MockEnvironment external=new MockEnvironment().withProperty("spring.datasource.url","jdbc:postgresql://example.com:5432/other");assertThrows(IllegalStateException.class,()->Application.guard(external));
    MockEnvironment key=new MockEnvironment().withProperty("FINANCE_API_KEY","dummy-no-secret");assertThrows(IllegalStateException.class,()->Application.guard(key));
  }
}
