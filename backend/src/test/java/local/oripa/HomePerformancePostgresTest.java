package local.oripa;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="ORIPA_TEST_DB_URL",matches="jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/oripa_mock_test")
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
    "spring.datasource.url=${ORIPA_TEST_DB_URL}","oripa.worker-enabled=false"})
class HomePerformancePostgresTest {
 @Autowired TestRestTemplate http;
 @Autowired ObjectMapper json;
 @Autowired LedgerService ledger;

 @SuppressWarnings("unchecked")
 @Test void compactGuestListPreservesActivePackIdentityCoverAndCountWithoutSendingCards() throws Exception {
   var guest=new AuthClient(http.getRootUri(),json);
   var full=guest.get("/packs?limit=100");
   var compact=guest.get("/packs?summary=true&limit=100");
   assertEquals(200,full.status());
   assertEquals(200,compact.status());
   var old=(List<Map<String,Object>>)full.data().get("items");
   var lean=(List<Map<String,Object>>)compact.data().get("items");
   assertFalse(old.isEmpty());
   assertEquals(old.size(),lean.size());
   for(int i=0;i<old.size();i++){
     var before=old.get(i); var after=lean.get(i);
     for(String field:List.of("id","versionId","name","description","amountKrw","imageUrl","originalSeriesId","cardCount"))
       assertEquals(before.get(field),after.get(field),field);
     assertEquals(List.of(),after.get("cards"));
     assertFalse(after.containsKey("weights"));
     assertFalse(after.containsKey("weightTotal"));
   }
   assertEquals(401,guest.get("/me/savings-summary?historyPresence=true").status());
   assertEquals(0,ledger.db.number("confirmedHistoryPresence",Api.obj("user",java.util.UUID.randomUUID(),
       "start","2026-11-01T00:00:00+09:00","end","2026-12-01T00:00:00+09:00")));
 }
}
