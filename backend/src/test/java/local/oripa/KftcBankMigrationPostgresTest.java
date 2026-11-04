package local.oripa;

import java.nio.charset.StandardCharsets;import java.sql.*;import java.util.*;
import org.junit.jupiter.api.Test;import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;import static org.junit.jupiter.api.Assertions.*;

/** Public migration history is in public; application and bank tables belong to oripa_mock. */
@EnabledIfEnvironmentVariable(named="ORIPA_TEST_DB_URL",matches="jdbc:postgresql://127\\.0\\.0\\.1:[0-9]+/oripa_mock_test")
class KftcBankMigrationPostgresTest {
 @Test void publicBankMigrationUsesTheApplicationSchemaAndPreservesItsMember()throws Exception{
  String schema="oripa_bank_mig_"+UUID.randomUUID().toString().replace("-","");assertTrue(schema.matches("oripa_bank_mig_[a-f0-9]{32}"));
  try(var c=DriverManager.getConnection(System.getenv("ORIPA_TEST_DB_URL"),System.getenv("ORIPA_DB_USER"),System.getenv("ORIPA_DB_PASSWORD"))){
   assertEquals("oripa_mock_test",c.getCatalog());c.setAutoCommit(false);
   try(var st=c.createStatement();var script=getClass().getClassLoader().getResourceAsStream("db/public/V17__bank_account_links.sql")){
    assertNotNull(script);st.execute("CREATE SCHEMA "+schema);st.execute("CREATE TABLE "+schema+".app_user(user_id uuid PRIMARY KEY)");UUID user=UUID.randomUUID();st.execute("INSERT INTO "+schema+".app_user VALUES('"+user+"')");
    st.execute(new String(script.readAllBytes(),StandardCharsets.UTF_8).replace("oripa_mock",schema));
    for(String table:List.of("bank_link_profile","bank_link_connection","bank_link_account","bank_link_intent"))try(var rs=st.executeQuery("SELECT to_regclass('"+schema+"."+table+"') IS NOT NULL")){assertTrue(rs.next());assertTrue(rs.getBoolean(1),table);}
    try(var rs=st.executeQuery("SELECT count(*) FROM pg_constraint k JOIN pg_class t ON t.oid=k.conrelid JOIN pg_namespace n ON n.oid=t.relnamespace JOIN pg_class ref ON ref.oid=k.confrelid JOIN pg_namespace target ON target.oid=ref.relnamespace WHERE k.contype='f' AND n.nspname='"+schema+"' AND target.nspname<>'"+schema+"'")){rs.next();assertEquals(0,rs.getInt(1));}
    st.execute("INSERT INTO "+schema+".bank_link_profile(user_id) VALUES('"+user+"')");
    try(var rs=st.executeQuery("SELECT count(*) FROM "+schema+".app_user")){rs.next();assertEquals(1,rs.getInt(1));}
   }finally{c.rollback();c.setAutoCommit(true);try(var st=c.createStatement()){st.execute("DROP SCHEMA IF EXISTS "+schema+" CASCADE");}}
  }
 }
}
