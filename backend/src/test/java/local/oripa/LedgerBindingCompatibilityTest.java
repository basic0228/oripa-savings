package local.oripa;

import java.sql.*;
import java.util.*;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.mapping.*;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class LedgerBindingCompatibilityTest {
  Configuration configuration()throws Exception{
    var c=new Configuration();new LedgerMyBatisConfiguration().ledgerValueBinding().customize(c);
    try(var in=Resources.getResourceAsStream("mapper/Ledger.xml")){new XMLMapperBuilder(in,c,"mapper/Ledger.xml",c.getSqlFragments()).parse();}
    try(var in=Resources.getResourceAsStream("mapper/Catalog.xml")){new XMLMapperBuilder(in,c,"mapper/Catalog.xml",c.getSqlFragments()).parse();}
    return c;
  }
  @Test void uuidAndTextBindActualValuesWithoutMetadataOrWholeMap()throws Exception{
    var c=configuration();var user=UUID.randomUUID();var p=new HashMap<String,Object>();
    p.put("user",user);p.put("email","binding@example.invalid");p.put("nickname","Binding");p.put("hash","synthetic-hash");
    var statement=c.getMappedStatement("Ledger.insertMember");var bound=statement.getBoundSql(p);var ps=mock(PreparedStatement.class);
    when(ps.getParameterMetaData()).thenThrow(new SQLException("Describe must not be called"));
    statement.getLang().createParameterHandler(statement,p,bound).setParameters(ps);
    for(int i=0;i<bound.getParameterMappings().size();i++){
      String key=bound.getParameterMappings().get(i).getProperty();
      if(key.equals("user"))verify(ps).setObject(i+1,user);else verify(ps).setString(i+1,(String)p.get(key));
    }
    verify(ps,never()).getParameterMetaData();assertSame(p,bound.getParameterObject());
  }
  @Test void nullableByteArrayAndIntegerKeepJdbcTypesAndDoNotDescribe()throws Exception{
    var c=configuration();var driver=new LedgerLanguageDriver();var source=driver.createSqlSource(c,"SELECT #{payload},#{limit},#{missing,jdbcType=VARCHAR}",Map.class);
    var statement=new MappedStatement.Builder(c,"Ledger.bindingFixture",source,SqlCommandType.SELECT).lang(driver).build();
    var p=new HashMap<String,Object>();byte[] bytes={1,2,3};p.put("payload",bytes);p.put("limit",20);p.put("missing",null);
    var ps=mock(PreparedStatement.class);driver.createParameterHandler(statement,p,source.getBoundSql(p)).setParameters(ps);
    verify(ps).setBytes(1,bytes);verify(ps).setInt(2,20);verify(ps).setNull(3,Types.VARCHAR);verify(ps,never()).getParameterMetaData();
  }
  @Test void foreachAdditionalValuesRemainBoundRatherThanInterpolated()throws Exception{
    var c=configuration();var driver=new LedgerLanguageDriver();var source=driver.createSqlSource(c,"<script>SELECT <foreach collection='items' item='v' separator=','>#{v}</foreach></script>",Map.class);
    var statement=new MappedStatement.Builder(c,"Ledger.foreachFixture",source,SqlCommandType.SELECT).lang(driver).build();var a=UUID.randomUUID();var b=UUID.randomUUID();var p=Map.of("items",List.of(a,b));var bound=source.getBoundSql(p);var ps=mock(PreparedStatement.class);
    driver.createParameterHandler(statement,p,bound).setParameters(ps);
    verify(ps).setObject(1,a);verify(ps).setObject(2,b);verify(ps,never()).getParameterMetaData();assertFalse(bound.getSql().contains(a.toString()));
  }
  @Test void otherNamespacesRetainUpstreamHandler()throws Exception{
    var c=configuration();var driver=new LedgerLanguageDriver();var source=driver.createSqlSource(c,"SELECT 1",Map.class);var statement=new MappedStatement.Builder(c,"Other.fixture",source,SqlCommandType.SELECT).build();
    assertInstanceOf(org.apache.ibatis.scripting.defaults.DefaultParameterHandler.class,driver.createParameterHandler(statement,Map.of(),source.getBoundSql(Map.of())));
  }
  @Test void publicCatalogUuidFiltersUseSameSafeMapBinding()throws Exception{
    var c=configuration();var a=UUID.randomUUID();var b=UUID.randomUUID();var p=Map.of("snapshot",a,"id",b);
    var statement=c.getMappedStatement("Catalog.card");var bound=statement.getBoundSql(p);var ps=mock(PreparedStatement.class);
    when(ps.getParameterMetaData()).thenThrow(new SQLException("Describe must not be called"));
    statement.getLang().createParameterHandler(statement,p,bound).setParameters(ps);
    for(int i=0;i<bound.getParameterMappings().size();i++)verify(ps).setObject(i+1,p.get(bound.getParameterMappings().get(i).getProperty()));
    verify(ps,never()).getParameterMetaData();
  }
}
