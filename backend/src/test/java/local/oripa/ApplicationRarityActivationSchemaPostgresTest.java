package local.oripa;

import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.mybatis.spring.SqlSessionTemplate;
import static org.junit.jupiter.api.Assertions.*;
import static local.oripa.Api.*;

/** Synthetic fixed-pack history only; no user's pack or current catalog pointer is changed. */
@EnabledIfEnvironmentVariable(named="ORIPA_TEST_DB_URL",matches="jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/oripa_mock_test")
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"spring.datasource.url=${ORIPA_TEST_DB_URL}","oripa.worker-enabled=false"})
class ApplicationRarityActivationSchemaPostgresTest {
 @Autowired JdbcTemplate jdbc; @Autowired SqlSessionTemplate sql;
 UUID snapshot,catalog,pack,oldVersion;
 final UUID seed=UUID.fromString("20000000-0000-4000-8000-000000000001");
 @BeforeEach void fixture(){
  assertEquals("oripa_mock_test",jdbc.queryForObject("select current_database()",String.class));
  snapshot=UUID.randomUUID();catalog=UUID.randomUUID();pack=UUID.randomUUID();oldVersion=UUID.randomUUID();UUID series=UUID.randomUUID(),box=UUID.randomUUID(),card=UUID.randomUUID();
  jdbc.update("insert into catalog_snapshot(snapshot_id,source_hash,source_system,previous_snapshot_id,created_at) select ?,md5(?::text)||md5(?::text),'TRADING_CARD_MANAGER',snapshot_id,now() from catalog_current",snapshot,snapshot.toString(),snapshot.toString());
  jdbc.update("insert into catalog_series values (?,?,1,'Synthetic history series','{}')",snapshot,series);
  jdbc.update("insert into catalog_box values (?,?,1,?,'Synthetic history box','{}')",snapshot,box,series);
  jdbc.update("insert into catalog_pack values (?,?,1,?,'Synthetic fixed history','{}')",snapshot,catalog,box);
  jdbc.update("insert into catalog_card(snapshot_id,id,source_record_id,source_provider,name,language,original_rarity,card_number,payload) values (?,?,1,'SYNTHETIC','Synthetic card','KOR','C','SYN001','{}')",snapshot,card);
  jdbc.update("insert into catalog_inclusion values (?,1,?,?,'{}')",snapshot,card,box);
  createPack(pack);version(oldVersion,pack,1,"UNIFORM_CARD_WEIGHT_V1");
  jdbc.update("insert into fixed_catalog_pack_version values (?,?,?)",oldVersion,snapshot,catalog);
  jdbc.update("insert into pack_active_version values (?,?)",pack,oldVersion);
  jdbc.update("update pack_version set published_at=now() where pack_version_id=?",oldVersion);
  jdbc.update("update pack set status='LIVE' where pack_id=?",pack);
 }
 @AfterEach void hideFixture(){jdbc.update("update pack set status='DRAFT' where pack_id=?",pack);}
 void createPack(UUID pid){jdbc.update("insert into pack(pack_id,pack_code,status,sort_order) values (?,?,'DRAFT',99998)",pid,"HISTORY-"+pid);}
 void version(UUID vid,UUID pid,int no,String policy){
  jdbc.update("insert into pack_version(pack_version_id,pack_id,version_no,title,amount_krw,cover_asset_id,starts_at) select ?,?,?,'Synthetic fixed history',amount_krw,cover_asset_id,now() from pack_version where pack_version_id=?",vid,pid,no,seed);
  jdbc.update("insert into reward_pack_version values (?,?,?,?)",vid,snapshot,seed,policy);
  jdbc.update("insert into pack_card_pool select ?,card_id,weight,card_name_snapshot,rarity_label_snapshot,asset_id_snapshot from pack_card_pool where pack_version_id=?",vid,seed);
 }
 Map<String,Object> params(){return obj("snapshot",snapshot,"after",0,"limit",100,"q",null,"id",catalog);}
 @Test void sameSnapshotHistoryHasOnlyOneCurrentCatalogRow(){
  UUID next=UUID.randomUUID();version(next,pack,2,"UNIFORM_CARD_WEIGHT_V1");jdbc.update("insert into fixed_catalog_pack_version values (?,?,?)",next,snapshot,catalog);
  assertCatalogSingle();assertEquals(2,jdbc.queryForObject("select count(*) from fixed_catalog_pack_version where snapshot_id=? and catalog_pack_id=?",Integer.class,snapshot,catalog));
  jdbc.update("update pack_active_version set pack_version_id=? where pack_id=?",next,pack);jdbc.update("update pack_version set published_at=now() where pack_version_id=?",next);
  assertCatalogSingle();assertEquals(next,jdbc.queryForObject("select pack_version_id from pack_active_version where pack_id=?",UUID.class,pack));
  assertEquals(jdbc.queryForObject("select amount_krw from pack_version where pack_version_id=?",Long.class,oldVersion),jdbc.queryForObject("select amount_krw from pack_version where pack_version_id=?",Long.class,next));
  assertNotNull(jdbc.queryForObject("select published_at from pack_version where pack_version_id=?",java.sql.Timestamp.class,oldVersion));
  jdbc.update("update pack_active_version set pack_version_id=? where pack_id=?",oldVersion,pack);assertCatalogSingle();
 }
 void assertCatalogSingle(){
  Number count=sql.selectOne("Catalog.packCount",params());assertEquals(1,count.intValue());
  List<Map<String,Object>> rows=sql.selectList("Catalog.packs",params());assertEquals(1,rows.size());
  Map<String,Object> detail=sql.selectOne("Catalog.pack",params());assertEquals(pack,detail.get("reward_pack_id"));
 }
 @Test void catalogOwnerCannotMoveToAnotherPackOrSnapshot(){
  UUID other=UUID.randomUUID(),vid=UUID.randomUUID();createPack(other);version(vid,other,1,"UNIFORM_CARD_WEIGHT_V1");
  assertThrows(org.springframework.dao.DataAccessException.class,()->jdbc.update("insert into fixed_catalog_pack_version values (?,?,?)",vid,snapshot,catalog));
  assertEquals(pack,jdbc.queryForObject("select pack_id from fixed_catalog_pack_owner where snapshot_id=? and catalog_pack_id=?",UUID.class,snapshot,catalog));
  UUID unpublished=UUID.randomUUID();version(unpublished,pack,2,"UNIFORM_CARD_WEIGHT_V1");jdbc.update("insert into fixed_catalog_pack_version values (?,?,?)",unpublished,snapshot,catalog);
  assertThrows(org.springframework.dao.DataAccessException.class,()->jdbc.update("update pack_version set pack_id=?,version_no=3 where pack_version_id=?",other,unpublished));
  assertThrows(org.springframework.dao.DataAccessException.class,()->jdbc.update("update fixed_catalog_pack_owner set pack_id=? where snapshot_id=? and catalog_pack_id=?",other,snapshot,catalog));
  assertThrows(org.springframework.dao.DataAccessException.class,()->jdbc.update("delete from fixed_catalog_pack_version where pack_version_id=?",oldVersion));
 }
 @Test void explicitPolicyCannotActivateOrPublishWithoutBinding(){
  UUID next=UUID.randomUUID();version(next,pack,2,"APPLICATION_RARITY_V1");jdbc.update("insert into fixed_catalog_pack_version values (?,?,?)",next,snapshot,catalog);
  assertThrows(org.springframework.dao.DataAccessException.class,()->jdbc.update("update pack_active_version set pack_version_id=? where pack_id=?",next,pack));
  assertThrows(org.springframework.dao.DataAccessException.class,()->jdbc.update("update pack_version set published_at=now() where pack_version_id=?",next));
  assertEquals(oldVersion,jdbc.queryForObject("select pack_version_id from pack_active_version where pack_id=?",UUID.class,pack));
  assertNull(jdbc.queryForObject("select published_at from pack_version where pack_version_id=?",java.sql.Timestamp.class,next));
 }
 @Test void activationManifestIsImmutableAndRollbackIsSingleTransition(){
  UUID id=UUID.randomUUID();String body="{\"fixture\":\""+id+"\"}";
  jdbc.update("insert into application_rarity_activation(activation_id,manifest_hash,canonical_manifest) values (?,encode(sha256(convert_to(?,'UTF8')),'hex'),?)",id,body,body);
  assertThrows(org.springframework.dao.DataAccessException.class,()->jdbc.update("update application_rarity_activation set canonical_manifest='{}' where activation_id=?",id));
  assertThrows(org.springframework.dao.DataAccessException.class,()->jdbc.update("delete from application_rarity_activation where activation_id=?",id));
  jdbc.update("update application_rarity_activation set state='ROLLED_BACK',rolled_back_at=now() where activation_id=?",id);
  assertThrows(org.springframework.dao.DataAccessException.class,()->jdbc.update("update application_rarity_activation set state='APPLIED',rolled_back_at=null where activation_id=?",id));
  assertEquals("ROLLED_BACK",jdbc.queryForObject("select state from application_rarity_activation where activation_id=?",String.class,id));
 }
}
