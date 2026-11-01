package local.oripa;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import static local.oripa.Api.*;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named="ORIPA_TEST_DB_URL",matches="jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/oripa_mock_test")
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"spring.datasource.url=${ORIPA_TEST_DB_URL}","oripa.worker-enabled=false"})
class CatalogPostgresTest {
 @Autowired JdbcTemplate jdbc;@Autowired TestRestTemplate http;@Autowired com.fasterxml.jackson.databind.ObjectMapper json;@Autowired LedgerService ledger;
 UUID previous,snapshot,series,box,emptyBox,pack,emptyPack,first,second;
 AuthClient client;
 @BeforeEach void fixture()throws Exception{
  assertEquals("oripa_mock_test",jdbc.queryForObject("select current_database()",String.class));
  previous=jdbc.queryForObject("select snapshot_id from catalog_current",UUID.class);snapshot=UUID.randomUUID();series=UUID.randomUUID();box=UUID.randomUUID();emptyBox=UUID.randomUUID();pack=UUID.randomUUID();emptyPack=UUID.randomUUID();first=UUID.randomUUID();second=UUID.randomUUID();
  jdbc.update("insert into catalog_snapshot values (?,md5(?::text)||md5(?::text),'TRADING_CARD_MANAGER',?,now())",snapshot,snapshot.toString(),snapshot.toString(),previous);
  jdbc.update("insert into catalog_series values (?,?,1,'합성 시리즈','{}')",snapshot,series);
  for(UUID b:List.of(box,emptyBox))jdbc.update("insert into catalog_box values (?,?,?,?,?, '{}'::jsonb)",snapshot,b,b.equals(box)?1:2,series,"합성 박스");
  jdbc.update("insert into catalog_pack values (?,?,1,?,'합성 팩','{}')",snapshot,pack,box);jdbc.update("insert into catalog_pack values (?,?,2,?,'빈 팩','{}')",snapshot,emptyPack,emptyBox);
  jdbc.update("insert into catalog_card(snapshot_id,id,source_record_id,source_provider,source_external_id,name,language,original_rarity,card_number,payload) values (?,?,1,'SYNTHETIC','variant-1','별빛 카드','KOR','','SYN 001',?::jsonb)",snapshot,first,json.writeValueAsString(obj("imageUrl","https://cards.image.pokemonkorea.co.kr/test.jpg?private=omitted")));
  jdbc.update("insert into catalog_card(snapshot_id,id,source_record_id,source_provider,source_external_id,name,language,original_rarity,card_number,payload) values (?,?,2,'SYNTHETIC','variant-2','Star card','ENG','AR','SYN 001','{}')",snapshot,second);
  jdbc.update("insert into catalog_card(snapshot_id,id,source_record_id,source_provider,source_external_id,name,language,original_rarity,card_number,payload) values (?,?,3,'SYNTHETIC','no-pack','단독 카드','JPN','R','SYN 003','{}')",snapshot,UUID.randomUUID());
  int n=0;for(UUID c:List.of(first,second))jdbc.update("insert into catalog_inclusion values (?,?,?,?, '{}')",snapshot,++n,c,box);
  jdbc.update("update catalog_current set snapshot_id=?",snapshot);client=new AuthClient(http.getRootUri(),json);client.fresh();
 }
 @AfterEach void restore(){jdbc.update("update catalog_current set snapshot_id=?",previous);}
 @Test void anonymousCatalogPreservesVariantsMissingRarityAndLanguage()throws Exception{
  var r=client.get("/catalog/cards");assertEquals(200,r.status());assertEquals(3,((Number)r.data().get("total")).intValue());
  var c=client.get("/catalog/cards/"+first).data();assertEquals("미분류",c.get("rarity"));assertEquals("",c.get("originalRarity"));assertEquals("KOR",c.get("language"));assertEquals("variant-1",c.get("sourceId"));assertEquals("PENDING",c.get("rightsStatus"));assertEquals("https://cards.image.pokemonkorea.co.kr/test.jpg",c.get("imageUrl"));
  assertEquals(1,((Number)client.get("/catalog/cards?language=ENG&rarity=AR").data().get("total")).intValue());
  assertEquals(3,((List<?>)client.get("/catalog/preview-pool").data().get("ids")).size());
  assertEquals(401,client.get("/me/collection").status());assertEquals(401,client.get("/me/transfers").status());
 }
 @Test void emptyPacksHiddenAndImportedProductsCannotStartFinancialOpening()throws Exception{
  assertEquals(1,((Number)client.get("/catalog/packs").data().get("total")).intValue());assertEquals(404,client.get("/catalog/packs/"+emptyPack).status());
  assertEquals(2,((Number)client.get("/catalog/cards?packId="+pack).data().get("total")).intValue());
  assertEquals(404,assertThrows(Api.Fault.class,()->ledger.detail(pack)).status);
 }
 @Test void paginationIsStableAndStaleCursorCannotMixSnapshots()throws Exception{
  var p=client.get("/catalog/cards?limit=1");String token=p.data().get("nextCursor").toString();var next=client.get("/catalog/cards?limit=1&cursor="+token);assertEquals(200,next.status());assertNotEquals(((List<?>)p.data().get("items")).get(0),((List<?>)next.data().get("items")).get(0));
  jdbc.update("update catalog_current set snapshot_id=?",previous);assertEquals(409,client.get("/catalog/cards?cursor="+token).status());
 }
 @Test void invalidInputAndMutationAreRejectedAndSnapshotsStayImmutable()throws Exception{
  assertEquals(400,client.get("/catalog/cards?limit=101").status());assertEquals(400,client.get("/catalog/cards?cursor=bad").status());assertEquals(400,client.get("/catalog/cards?q="+"x".repeat(81)).status());
  assertEquals(0,((Number)client.get("/catalog/cards?q=unmatched-synthetic-value").data().get("total")).intValue());
  assertEquals(401,client.post("/catalog/cards",Map.of()).status());assertThrows(org.springframework.dao.DataAccessException.class,()->jdbc.update("update catalog_card set name='changed' where snapshot_id=?",snapshot));
 }
}
