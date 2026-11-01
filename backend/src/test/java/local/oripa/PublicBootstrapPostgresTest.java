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
  @Test void freshPublicMigrationsCreateOnlyCatalogAndNoMembersOrAssets()throws Exception{
    String url=System.getenv("ORIPA_TEST_DB_URL"),user=System.getenv("ORIPA_DB_USER"),password=System.getenv("ORIPA_DB_PASSWORD"),schema="oripa_pub_"+UUID.randomUUID().toString().replace("-",""),history=schema+"_history";assertTrue(schema.matches("oripa_pub_[a-f0-9]{32}"));Path scripts=Files.createTempDirectory("oripa-public-migrations-");
    try(Connection c=DriverManager.getConnection(url,user,password)){
      assertEquals("PostgreSQL",c.getMetaData().getDatabaseProductName());assertEquals("oripa_mock_test",c.getCatalog());
      try{
        for(String name:List.of("V1__ledger_schema.sql","V2__mock_provider_and_seed.sql","V3__local_members.sql"))try(var in=getClass().getClassLoader().getResourceAsStream("db/public/"+name)){assertNotNull(in);Files.writeString(scripts.resolve(name),new String(in.readAllBytes(),StandardCharsets.UTF_8).replace("oripa_mock",schema));}
        Flyway.configure().dataSource(url,user,password).defaultSchema(history).schemas(history).cleanDisabled(true).locations("filesystem:"+scripts.toAbsolutePath().toString().replace('\\','/')).load().migrate();
        for(String table:List.of("app_user","linked_account","user_consent","opening","card_grant","card_draw_result"))try(var rs=c.createStatement().executeQuery("SELECT count(*) FROM "+schema+"."+table)){rs.next();assertEquals(0,rs.getInt(1),table);}
        for(String table:List.of("pack","card_catalog"))try(var rs=c.createStatement().executeQuery("SELECT count(*) FROM "+schema+"."+table)){rs.next();assertEquals(3,rs.getInt(1),table);}
      }finally{try(var s=c.createStatement()){s.execute("DROP SCHEMA IF EXISTS "+schema+" CASCADE");s.execute("DROP SCHEMA IF EXISTS "+history+" CASCADE");}}
    }finally{try(var files=Files.list(scripts)){for(Path f:files.toList())Files.deleteIfExists(f);}Files.deleteIfExists(scripts);}
  }
}
