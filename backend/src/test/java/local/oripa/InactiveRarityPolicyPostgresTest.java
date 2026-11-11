package local.oripa;
import java.util.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static local.oripa.Api.obj;
@EnabledIfEnvironmentVariable(named="ORIPA_TEST_DB_URL",matches="jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/oripa_mock_test")
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"spring.datasource.url=${ORIPA_TEST_DB_URL}","oripa.worker-enabled=false"})
class InactiveRarityPolicyPostgresTest {
 @Autowired org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping mappings;@Autowired JdbcTemplate jdbc;@Autowired Db db;@Autowired InactiveRarityPolicyService disabled;@Autowired TestRestTemplate http;@Autowired com.fasterxml.jackson.databind.ObjectMapper json;
 @Test void internalDraftAndSimulationAreAppendOnlyAndNeverActivateOrGrant()throws Exception {
  assertEquals("oripa_mock_test",jdbc.queryForObject("select current_database()",String.class));
  var audit=InactiveRarityPolicyTest.audited().get(0);UUID pack=UUID.fromString(audit.get(0).asText()),snapshot=UUID.fromString(PackRarityMetadata.INSTANCE.reference.path("sourceSnapshotId").asText());UUID prior=jdbc.queryForObject("select snapshot_id from catalog_current",UUID.class),series=UUID.randomUUID(),box=UUID.randomUUID();
  var active=jdbc.queryForList("select * from pack_active_version order by pack_id");long draws=jdbc.queryForObject("select count(*) from card_draw_result",Long.class),grants=jdbc.queryForObject("select count(*) from card_grant",Long.class);
  try {
   jdbc.update("insert into catalog_snapshot values (?,md5(?::text)||md5(?::text),'TRADING_CARD_MANAGER',?,now()) ON CONFLICT(snapshot_id) DO NOTHING",snapshot,snapshot.toString(),snapshot.toString(),prior);
   jdbc.update("insert into catalog_series values (?,?,8000001,'Synthetic policy fixture','{}')",snapshot,series);
   jdbc.update("insert into catalog_box values (?,?,8000001,?,'Synthetic policy fixture','{}')",snapshot,box,series);
   jdbc.update("insert into catalog_pack values (?,?,8000001,?,'Synthetic policy fixture','{}')",snapshot,pack,box);
   int index=8000000;for(var card:InactiveRarityPolicyTest.cards(audit)){index++;jdbc.update("insert into catalog_card(snapshot_id,id,source_record_id,source_provider,name,original_rarity,card_number,payload) values (?,?,?,'SYNTHETIC_AGGREGATE_TEST',?,?,?,?::jsonb)",snapshot,card.get("id"),index,card.get("name"),card.get("original_rarity"),card.get("card_number"),json.writeValueAsString(obj("imageUrl",card.get("image_url"))));jdbc.update("insert into catalog_inclusion values (?,?,?,?, '{}')",snapshot,index,card.get("id"),box);}
   jdbc.update("update catalog_current set snapshot_id=?",snapshot);
   assertThrows(IllegalStateException.class,()->disabled.persist(pack));
   // The release exposes no draft HTTP endpoint. Validate the internal service without broadening public API.
   assertTrue(mappings.getHandlerMethods().keySet().stream().flatMap(info->info.getPatternValues().stream()).noneMatch(path->path.contains("rarity-policy-draft")),"Excluded draft endpoint must not be registered");
   // HEAD Errors.unexpected maps an unmapped resource exception to 500/INTERNAL_ERROR, not 404.
   var client=new AuthClient(http.getRootUri(),json);client.fresh();var missing=client.get("/catalog/packs/"+pack+"/rarity-policy-draft");assertEquals(500,missing.status());assertEquals("INTERNAL_ERROR",missing.code());
   long before=jdbc.queryForObject("select count(*) from inactive_rarity_policy_snapshot",Long.class);
   var proposal=InactiveRarityPolicy.prepare(PackRarityMetadata.INSTANCE,pack,snapshot,db.list("rarityDraftSourceCards",obj("pack",pack,"snapshot",snapshot)));assertEquals("INACTIVE",InactiveRarityPolicy.validate(proposal).path("status").asText());assertEquals(before,jdbc.queryForObject("select count(*) from inactive_rarity_policy_snapshot",Long.class));
   var service=new InactiveRarityPolicyService(db,true);var frozen=service.persist(pack);assertEquals(frozen,service.persist(pack));assertEquals(frozen,service.load(frozen.policyId()));assertEquals(proposal.snapshotHash(),frozen.snapshotHash());
   var evidence=service.simulate(frozen.policyId(),new Random(123));assertTrue(service.verifyPersisted(evidence.simulationId()));assertTrue(service.verify(frozen.policyId(),evidence));assertFalse(service.verifyPersisted(UUID.randomUUID()));
   assertThrows(org.springframework.dao.DataAccessException.class,()->jdbc.update("update inactive_rarity_policy_snapshot set status='INACTIVE' where policy_id=?",frozen.policyId()));
   assertThrows(org.springframework.dao.DataAccessException.class,()->jdbc.update("delete from inactive_rarity_policy_snapshot where policy_id=?",frozen.policyId()));
   assertThrows(org.springframework.dao.DataAccessException.class,()->jdbc.update("update inactive_rarity_simulation_evidence set purpose='SIMULATION_ONLY' where simulation_id=?",evidence.simulationId()));
   assertThrows(org.springframework.dao.DataAccessException.class,()->jdbc.update("delete from inactive_rarity_simulation_evidence where simulation_id=?",evidence.simulationId()));
   for(String field:List.of("mode","status","purpose","provisional","candidateCount","referenceVersion","sourceSnapshotId","catalogPackId","referenceHash")){var malformed=(ObjectNode)InactiveRarityPolicy.parse(frozen.canonicalJson());malformed.remove(field);var bad=InactiveRarityPolicyTest.rehash(malformed);assertThrows(org.springframework.dao.DataAccessException.class,()->db.write("inactiveRarityPolicyInsert",obj("id",bad.policyId(),"hash",bad.snapshotHash(),"canonical",bad.canonicalJson())));}
   var bad=(ObjectNode)InactiveRarityPolicy.parse(frozen.canonicalJson());bad.put("ratio",2.5);var badSnapshot=InactiveRarityPolicyTest.rehash(bad);assertThrows(org.springframework.dao.DataAccessException.class,()->db.write("inactiveRarityPolicyInsert",obj("id",badSnapshot.policyId(),"hash",badSnapshot.snapshotHash(),"canonical",badSnapshot.canonicalJson())));
   var altered=(ObjectNode)InactiveRarityPolicy.parse(evidence.canonicalJson());UUID alteredId=UUID.randomUUID();altered.put("simulationId",alteredId.toString());altered.put("ticket",InactiveRarityPolicy.validate(frozen).path("totalWeight").asText());String value=InactiveRarityPolicy.canonical(InactiveRarityPolicy.JSON.convertValue(altered,Object.class));assertThrows(org.springframework.dao.DataAccessException.class,()->db.write("inactiveRaritySimulationInsert",obj("id",alteredId,"policy",frozen.policyId(),"hash",InactiveRarityPolicy.digest(value),"canonical",value)));
   assertEquals(active,jdbc.queryForList("select * from pack_active_version order by pack_id"));assertEquals(draws,jdbc.queryForObject("select count(*) from card_draw_result",Long.class));assertEquals(grants,jdbc.queryForObject("select count(*) from card_grant",Long.class));
  } finally {jdbc.update("update catalog_current set snapshot_id=?",prior);}
 }
}
