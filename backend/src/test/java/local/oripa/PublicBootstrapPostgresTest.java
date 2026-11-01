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
    String url=System.getenv("ORIPA_TEST_DB_URL"),user=System.getenv("ORIPA_DB_USER"),password=System.getenv("ORIPA_DB_PASSWORD"),schema="oripa_pub_"+UUID.randomUUID().toString().replace("-",""),history=schema+"_history";assertTrue(schema.matches("oripa_pub_[a-f0-9]{32}"));Path scripts=Files.createTempDirectory("oripa-public-migrations-");
    try(Connection c=DriverManager.getConnection(url,user,password)){
      assertEquals("PostgreSQL",c.getMetaData().getDatabaseProductName());assertEquals("oripa_mock_test",c.getCatalog());
      try{
        for(String name:List.of("V1__ledger_schema.sql","V2__mock_provider_and_seed.sql","V3__local_members.sql","V4__imported_catalog.sql","V5__publish_catalog.sql","V6__virtual_catalog_rewards.sql","V7__catalog_reward_activation.sql"))try(var in=getClass().getClassLoader().getResourceAsStream("db/public/"+name)){assertNotNull(in);Files.writeString(scripts.resolve(name),new String(in.readAllBytes(),StandardCharsets.UTF_8).replace("oripa_mock",schema));}
        var migrations=Flyway.configure().dataSource(url,user,password).defaultSchema(history).schemas(history).cleanDisabled(true).locations("filesystem:"+scripts.toAbsolutePath().toString().replace('\\','/'));
        migrations.target("4").load().migrate();
        UUID priorUser=UUID.randomUUID();try(var stmt=c.prepareStatement("INSERT INTO "+schema+".app_user(user_id,identity_ref,status) VALUES (?,?,'ACTIVE')")){stmt.setObject(1,priorUser);stmt.setString(2,"mock:publication-preservation-fixture");stmt.executeUpdate();}
        migrations.target("7").load().migrate();
        try(var stmt=c.prepareStatement("SELECT identity_ref FROM "+schema+".app_user WHERE user_id=?")){stmt.setObject(1,priorUser);try(var rs=stmt.executeQuery()){assertTrue(rs.next());assertEquals("mock:publication-preservation-fixture",rs.getString(1));}}
        for(String table:List.of("app_user","linked_account","user_consent","opening","card_grant","card_draw_result"))try(var rs=c.createStatement().executeQuery("SELECT count(*) FROM "+schema+"."+table)){rs.next();assertEquals(table.equals("app_user")?1:0,rs.getInt(1),table);}
        try(var rs=c.createStatement().executeQuery("SELECT count(*) FROM "+schema+".catalog_card")){rs.next();assertEquals(10896,rs.getInt(1));}
        try(var rs=c.createStatement().executeQuery("SELECT preserved_tables,core_unchanged FROM "+schema+".catalog_publication_audit")){assertTrue(rs.next());assertEquals(23,rs.getInt(1));assertTrue(rs.getBoolean(2));}
        for(String table:List.of("pack","card_catalog"))try(var rs=c.createStatement().executeQuery("SELECT count(*) FROM "+schema+"."+table)){rs.next();assertEquals(3,rs.getInt(1),table);}
      }finally{try(var s=c.createStatement()){s.execute("DROP SCHEMA IF EXISTS "+schema+" CASCADE");s.execute("DROP SCHEMA IF EXISTS "+history+" CASCADE");}}
    }finally{try(var files=Files.list(scripts)){for(Path f:files.toList())Files.deleteIfExists(f);}Files.deleteIfExists(scripts);}
  }
}
