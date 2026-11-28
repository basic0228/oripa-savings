package local.oripa;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;

/** Execute unchanged public scripts in uniquely isolated test schemas, not the user's ledger. */
@EnabledIfEnvironmentVariable(named="ORIPA_TEST_DB_URL",matches="jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/oripa_mock_test")
class PublicBootstrapPostgresTest {
  @Test void publicationPreservesPriorMemberAndImportsNoLocalMembersOrAssets()throws Exception{
    String url=System.getenv("ORIPA_TEST_DB_URL"),user=System.getenv("ORIPA_DB_USER"),password=System.getenv("ORIPA_DB_PASSWORD"),schema="oripa_pub_"+UUID.randomUUID().toString().replace("-",""),history=schema+"_history";assertTrue(schema.matches("oripa_pub_[a-f0-9]{32}"));Path scripts=Files.createTempDirectory("oripa-public-migrations-"), legacy=Files.createTempDirectory("oripa-public-legacy-migrations-");
    try(Connection c=DriverManager.getConnection(url,user,password)){
      assertEquals("PostgreSQL",c.getMetaData().getDatabaseProductName());assertEquals("oripa_mock_test",c.getCatalog());
      try{
        for(String name:List.of("V1__ledger_schema.sql","V2__mock_provider_and_seed.sql","V3__local_members.sql","V4__imported_catalog.sql","V5__publish_catalog.sql","V6__virtual_catalog_rewards.sql","V7__catalog_reward_activation.sql","V8__activate_virtual_catalog_rewards.sql","V9__member_mail_security.sql","V10__collection_policy.sql","V11__activate_collection_policy.sql","V13__original_rewards.sql","V14__activate_original_rewards.sql","V15__fixed_pack_prices.sql","V16__activate_fixed_pack_prices.sql","V17__bank_account_links.sql","V18__bank_mask_positions.sql","V19__sandbox_bank_transfers.sql","V20__sandbox_recipient_check.sql","V21__inactive_rarity_policy_drafts.sql","V22__application_rarity_binding.sql","V23__application_rarity_activation.sql","V24__mail_delivery_replacement.sql","V25__collector_points.sql","V26__collector_profile.sql","V27__qa_transfer_accounts.sql","V28__bank_consent_intent.sql"))try(var in=getClass().getClassLoader().getResourceAsStream("db/public/"+name)){assertNotNull(in);Files.writeString(scripts.resolve(name),new String(in.readAllBytes(),StandardCharsets.UTF_8).replace("oripa_mock",schema));}
        var migrations=Flyway.configure().dataSource(url,user,password).defaultSchema(history).schemas(history).cleanDisabled(true).locations("filesystem:"+scripts.toAbsolutePath().toString().replace('\\','/'));
        migrations.target("4").load().migrate();
        UUID priorUser=UUID.randomUUID();try(var stmt=c.prepareStatement("INSERT INTO "+schema+".app_user(user_id,identity_ref,status) VALUES (?,?,'ACTIVE')")){stmt.setObject(1,priorUser);stmt.setString(2,"mock:publication-preservation-fixture");stmt.executeUpdate();}
        migrations.target("7").load().migrate();
        try(var stmt=c.prepareStatement("SELECT identity_ref FROM "+schema+".app_user WHERE user_id=?")){stmt.setObject(1,priorUser);try(var rs=stmt.executeQuery()){assertTrue(rs.next());assertEquals("mock:publication-preservation-fixture",rs.getString(1));}}
        for(String table:List.of("app_user","linked_account","user_consent","opening","card_grant","card_draw_result"))try(var rs=c.createStatement().executeQuery("SELECT count(*) FROM "+schema+"."+table)){rs.next();assertEquals(table.equals("app_user")?1:0,rs.getInt(1),table);}
        try(var rs=c.createStatement().executeQuery("SELECT count(*) FROM "+schema+".catalog_card")){rs.next();assertEquals(10896,rs.getInt(1));}
        try(var rs=c.createStatement().executeQuery("SELECT preserved_tables,core_unchanged FROM "+schema+".catalog_publication_audit")){assertTrue(rs.next());assertEquals(23,rs.getInt(1));assertTrue(rs.getBoolean(2));}
        for(String table:List.of("pack","card_catalog"))try(var rs=c.createStatement().executeQuery("SELECT count(*) FROM "+schema+"."+table)){rs.next();assertEquals(3,rs.getInt(1),table);}
        // Existing completed legacy grant before activation: preserve its full original rows.
        UUID source=UUID.randomUUID(),target=UUID.randomUUID(),opening=UUID.randomUUID(),transfer=UUID.randomUUID(),draw=UUID.randomUUID(),grant=UUID.randomUUID();
        c.setAutoCommit(false);
        try(var st=c.createStatement()){st.execute("SET LOCAL search_path TO "+schema+",pg_catalog");}
        for(int i=0;i<2;i++)try(var st=c.prepareStatement("INSERT INTO "+schema+".linked_account(account_id,user_id,account_role,bank_code,account_type,product_name,account_mask,provider_account_ref,owner_verified,deposit_capability,receive_eligibility,link_status) VALUES(?,?,?,'MOCK001','DEMAND','Synthetic migration fixture','**** 1001',?,true,'ELIGIBLE','PASS','ACTIVE')")){UUID aid=i==0?source:target;st.setObject(1,aid);st.setObject(2,priorUser);st.setString(3,i==0?"WITHDRAWAL":"SAVINGS");st.setString(4,"mock:upgrade:"+aid);st.executeUpdate();}
        try(var st=c.prepareStatement("INSERT INTO "+schema+".opening(opening_id,user_id,pack_version_id,source_account_id,target_account_id,source_display_snapshot,target_display_snapshot,amount_krw,client_request_id,request_payload_hash,idempotency_key) VALUES(?,?,'20000000-0000-4000-8000-000000000001',?,?,'Synthetic source ****1001','Synthetic target ****2001',1000,?,decode(repeat('00',32),'hex'),?)")){st.setObject(1,opening);st.setObject(2,priorUser);st.setObject(3,source);st.setObject(4,target);st.setObject(5,UUID.randomUUID());st.setString(6,"mock:upgrade:"+opening);st.executeUpdate();}
        try(var st=c.prepareStatement("INSERT INTO "+schema+".transfer(transfer_id,opening_id,provider_idempotency_key,route_type) VALUES(?,?,?,'DIRECT')")){st.setObject(1,transfer);st.setObject(2,opening);st.setString(3,"mock:upgrade:"+opening);st.executeUpdate();}
        try(var st=c.createStatement()){
         st.executeUpdate("UPDATE "+schema+".opening SET status='REQUESTED' WHERE opening_id='"+opening+"'");
         st.executeUpdate("UPDATE "+schema+".transfer SET status='REQUESTED' WHERE opening_id='"+opening+"'");
         st.executeUpdate("UPDATE "+schema+".transfer SET status='SUCCEEDED',finalized_at=now() WHERE opening_id='"+opening+"'");
         st.executeUpdate("UPDATE "+schema+".opening SET status='TRANSFER_SUCCEEDED',transfer_succeeded_at=now() WHERE opening_id='"+opening+"'");
        }
        try(var st=c.prepareStatement("INSERT INTO "+schema+".card_draw_result(draw_id,opening_id,user_id,pack_version_id,card_id,card_name_snapshot,rarity_label_snapshot,asset_id_snapshot,algorithm_version) VALUES(?,?,?,'20000000-0000-4000-8000-000000000001','10000000-0000-4000-8000-000000000001','fixture','N','50000000-0000-4000-8000-000000000001','migration-preservation-test')")){st.setObject(1,draw);st.setObject(2,opening);st.setObject(3,priorUser);st.executeUpdate();}
        try(var st=c.prepareStatement("INSERT INTO "+schema+".card_grant(grant_id,opening_id,user_id,card_id,draw_id,card_name_snapshot,rarity_label_snapshot,asset_id_snapshot,pack_version_id) VALUES(?,?,?,'10000000-0000-4000-8000-000000000001',?,'fixture','N','50000000-0000-4000-8000-000000000001','20000000-0000-4000-8000-000000000001')")){st.setObject(1,grant);st.setObject(2,opening);st.setObject(3,priorUser);st.setObject(4,draw);st.executeUpdate();}
        try(var st=c.createStatement()){st.executeUpdate("UPDATE "+schema+".opening SET status='GRANTED' WHERE opening_id='"+opening+"'");}
        c.commit();c.setAutoCommit(true);
        Map<String,String> preserved=new HashMap<>();for(String table:List.of("opening","transfer","card_draw_result","card_grant"))try(var rs=c.createStatement().executeQuery("SELECT md5(to_jsonb(r)::text) FROM "+schema+"."+table+" r WHERE opening_id='"+opening+"'")){assertTrue(rs.next());preserved.put(table,rs.getString(1));}
        migrations.target("8").load().migrate();
        migrations.target("9").load().migrate();
        migrations.target("11").load().migrate();
        try(var rs=c.createStatement().executeQuery("SELECT preserved_core_tables,core_unchanged,active_plans,grouped_source_packs,uniform_source_packs FROM "+schema+".collection_policy_release_audit")){assertTrue(rs.next());assertEquals(23,rs.getInt(1));assertTrue(rs.getBoolean(2));assertEquals(3,rs.getInt(3));assertEquals(80,rs.getInt(4));assertEquals(41,rs.getInt(5));}
        try(var rs=c.createStatement().executeQuery("SELECT mode,count(*) FROM "+schema+".collection_probability_policy GROUP BY mode")){int kinds=0;while(rs.next()){assertEquals(rs.getString(1).equals("RARITY_GROUP_V1")?240:123,rs.getInt(2));kinds++;}assertEquals(2,kinds);}
        try(var rs=c.createStatement().executeQuery("SELECT count(*) FROM "+schema+".collection_probability_candidate")){rs.next();assertEquals(31239,rs.getInt(1));}
        try(var rs=c.createStatement().executeQuery("SELECT credential_version,email_verified FROM "+schema+".app_user WHERE user_id='"+priorUser+"'")){assertTrue(rs.next());assertEquals(0,rs.getLong(1));assertFalse(rs.getBoolean(2));}
        migrations.target("13").load().migrate();
        try(var rs=c.createStatement().executeQuery("SELECT count(*) FROM "+schema+".original_reward_card")){rs.next();assertEquals(150,rs.getInt(1));}
        try(var rs=c.createStatement().executeQuery("SELECT count(*) FROM "+schema+".pack WHERE status='DRAFT' AND pack_code LIKE 'ORIGINAL-%'")){rs.next();assertEquals(9,rs.getInt(1));}
        try(var rs=c.createStatement().executeQuery("SELECT count(*) FROM "+schema+".pack WHERE status='LIVE'")){rs.next();assertEquals(3,rs.getInt(1));}
        migrations.target("14").load().migrate();
        try(var rs=c.createStatement().executeQuery("SELECT plans,series,cards,policy FROM "+schema+".original_reward_release_audit")){assertTrue(rs.next());assertEquals(9,rs.getInt(1));assertEquals(3,rs.getInt(2));assertEquals(150,rs.getInt(3));assertEquals("ORIGINAL_UNIFORM_50_V1",rs.getString(4));}
        try(var rs=c.createStatement().executeQuery("SELECT count(*) FROM "+schema+".pack WHERE status='LIVE'")){rs.next();assertEquals(12,rs.getInt(1));}
        migrations.target("15").load().migrate();
        try(var rs=c.createStatement().executeQuery("SELECT count(*) FROM "+schema+".fixed_catalog_pack_version")){rs.next();assertEquals(121,rs.getInt(1));}
        migrations.target("16").load().migrate();
        try(var rs=c.createStatement().executeQuery("SELECT count(*) FROM "+schema+".pack WHERE status='LIVE'")){rs.next();assertEquals(124,rs.getInt(1));}
        try(var rs=c.createStatement().executeQuery("SELECT count(*) FROM "+schema+".fixed_catalog_pack_version f JOIN "+schema+".collection_probability_policy np USING(pack_version_id) JOIN "+schema+".reward_pack_version r USING(pack_version_id) JOIN "+schema+".collection_probability_policy op ON op.pack_version_id=r.previous_version_id AND op.catalog_pack_id=f.catalog_pack_id WHERE np.mode<>op.mode OR EXISTS(SELECT card_id,group_code,group_mass FROM "+schema+".collection_probability_candidate WHERE policy_id=np.policy_id EXCEPT SELECT card_id,group_code,group_mass FROM "+schema+".collection_probability_candidate WHERE policy_id=op.policy_id) OR EXISTS(SELECT card_id,group_code,group_mass FROM "+schema+".collection_probability_candidate WHERE policy_id=op.policy_id EXCEPT SELECT card_id,group_code,group_mass FROM "+schema+".collection_probability_candidate WHERE policy_id=np.policy_id)")){rs.next();assertEquals(0,rs.getInt(1));}
        for(String table:preserved.keySet())try(var rs=c.createStatement().executeQuery("SELECT md5(to_jsonb(r)::text) FROM "+schema+"."+table+" r WHERE opening_id='"+opening+"'")){assertTrue(rs.next());assertEquals(preserved.get(table),rs.getString(1),table);}
        try(var rs=c.createStatement().executeQuery("SELECT preserved_core_tables,active_plans,source_packs,reward_cards FROM "+schema+".virtual_reward_release_audit")){assertTrue(rs.next());assertEquals(23,rs.getInt(1));assertEquals(3,rs.getInt(2));assertEquals(121,rs.getInt(3));assertEquals(10413,rs.getInt(4));}
        try(var rs=c.createStatement().executeQuery("SELECT count(*) FROM "+schema+".app_user")){rs.next();assertEquals(1,rs.getInt(1));}
        try(var rs=c.createStatement().executeQuery("SELECT count(*) FROM "+schema+".card_grant")){rs.next();assertEquals(1,rs.getInt(1));}
        try(var rs=c.createStatement().executeQuery("SELECT count(*) FROM "+schema+".card_catalog WHERE card_code LIKE 'GEO-%'")){rs.next();assertEquals(3,rs.getInt(1));}
        // Release compatibility: the new binary reads rarity tables even when activation remains disabled.
        migrations.target("20").load().migrate();
        List<String> unchanged=List.of("app_user","linked_account","user_consent","opening","transfer","card_draw_result","card_grant","pack","pack_version","pack_card_pool","pack_active_version","fixed_catalog_pack_version","reward_pack_version","collection_probability_policy","collection_probability_candidate");
        Map<String,String> preRarity=new HashMap<>();for(String table:unchanged)try(var rs=c.createStatement().executeQuery("SELECT md5(coalesce(string_agg(to_jsonb(r)::text,',' ORDER BY to_jsonb(r)::text),'')) FROM "+schema+"."+table+" r")){assertTrue(rs.next());preRarity.put(table,rs.getString(1));}
        migrations.target("23").load().migrate();
        for(String table:unchanged)try(var rs=c.createStatement().executeQuery("SELECT md5(coalesce(string_agg(to_jsonb(r)::text,',' ORDER BY to_jsonb(r)::text),'')) FROM "+schema+"."+table+" r")){assertTrue(rs.next());assertEquals(preRarity.get(table),rs.getString(1),table);}
        for(String table:List.of("inactive_rarity_policy_snapshot","application_rarity_binding","application_rarity_opening","application_rarity_draw_evidence","application_rarity_activation","application_rarity_activation_item"))try(var rs=c.createStatement().executeQuery("SELECT count(*) FROM "+schema+"."+table)){assertTrue(rs.next());assertEquals(0,rs.getInt(1),table);}
        try(var rs=c.createStatement().executeQuery("SELECT count(*) FROM "+schema+".fixed_catalog_pack_owner")){assertTrue(rs.next());assertEquals(121,rs.getInt(1));}
        // Rehearse the deployed production version (V24) with a preserved prior member and receipt.
        migrations.target("24").load().migrate();
        try(var files=Files.list(scripts)){
          for(Path f:files.toList())if(Integer.parseInt(f.getFileName().toString().split("__")[0].substring(1))<=24)
            Files.copy(f,legacy.resolve(f.getFileName()));
        }
        assertEquals(3,migrations.target("27").load().migrate().migrationsExecuted);
        for(String table:List.of("collector_profile","qa_transfer_account","qa_transfer_receipt"))
          try(var rs=c.createStatement().executeQuery("SELECT count(*) FROM "+schema+"."+table)){assertTrue(rs.next());assertEquals(0,rs.getInt(1),table);}
        try(var rs=c.createStatement().executeQuery("SELECT collector_points,md5((to_jsonb(r)-'collector_points')::text) FROM "+schema+".card_grant r WHERE opening_id='"+opening+"'")){
          assertTrue(rs.next());assertNull(rs.getObject(1));assertEquals(preserved.get("card_grant"),rs.getString(2));
        }
        assertEquals(1,migrations.target("28").load().migrate().migrationsExecuted);
        try(var rs=c.createStatement().executeQuery("SELECT data_type,is_nullable FROM information_schema.columns WHERE table_schema='"+schema+"' AND table_name='bank_link_intent' AND column_name='consent_account_id'")){
          assertTrue(rs.next());assertEquals("uuid",rs.getString(1));assertEquals("YES",rs.getString(2));
        }
        // Older deployed artifact: old SQL resource set, target 24, and default Flyway validation.
        var rollback=Flyway.configure().dataSource(url,user,password).defaultSchema(history).schemas(history)
          .cleanDisabled(true).locations("filesystem:"+legacy.toAbsolutePath().toString().replace('\\','/')).target("24").load();
        rollback.validate();
        assertEquals(0,rollback.migrate().migrationsExecuted);
        Properties profile=new Properties();try(var in=getClass().getResourceAsStream("/application-railway.properties")){assertNotNull(in);profile.load(in);}
        assertEquals("28",profile.getProperty("spring.flyway.target"));
        assertEquals("classpath:db/public",profile.getProperty("spring.flyway.locations"));
        assertNull(profile.getProperty("oripa.application-rarity-enabled"));

      }finally{if(!c.getAutoCommit()){c.rollback();c.setAutoCommit(true);}try(var s=c.createStatement()){s.execute("DROP SCHEMA IF EXISTS "+schema+" CASCADE");s.execute("DROP SCHEMA IF EXISTS "+history+" CASCADE");}}
    }finally{for(Path directory:List.of(scripts,legacy)){try(var files=Files.list(directory)){for(Path f:files.toList())Files.deleteIfExists(f);}Files.deleteIfExists(directory);}}
  }
}
