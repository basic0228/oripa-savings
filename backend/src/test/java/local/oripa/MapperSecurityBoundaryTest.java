package local.oripa;

import java.io.*;import java.nio.charset.StandardCharsets;import java.util.*;
import javax.sql.DataSource;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.session.Configuration;
import org.mybatis.spring.SqlSessionFactoryBean;
import org.springframework.core.io.ClassPathResource;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** MyBatis/Spring binary and dynamic-SQL boundary checks without a DB connection. */
class MapperSecurityBoundaryTest {
 Configuration configuration()throws Exception{var c=new Configuration();try(var in=Resources.getResourceAsStream("mapper/Ledger.xml")){new XMLMapperBuilder(in,c,"mapper/Ledger.xml",c.getSqlFragments()).parse();}return c;}
 @Test void allMapperExpressionsAreServerOwnedAndNoDollarSubstitutionExists()throws Exception{try(var in=Resources.getResourceAsStream("mapper/Ledger.xml")){String xml=new String(in.readAllBytes(),StandardCharsets.UTF_8);assertFalse(xml.contains("${"),"Raw SQL substitution must not be added to this mapper");}assertTrue(configuration().hasStatement("Ledger.newOpening"));}
 @Test void expressionLookingInputRemainsBoundDataAndOwnerIsAlwaysBound()throws Exception{var c=configuration();String input="synthetic-bound-value ' OR true -- @java.lang.String@class";var params=new HashMap<String,Object>();params.put("user",UUID.randomUUID());params.put("status",input);params.put("limit",20);var bound=c.getMappedStatement("Ledger.history").getBoundSql(params);assertFalse(bound.getSql().contains(input));assertTrue(bound.getSql().contains("o.user_id=?"));assertTrue(bound.getParameterMappings().stream().anyMatch(p->p.getProperty().equals("user")));assertEquals(2,bound.getParameterMappings().stream().filter(p->p.getProperty().equals("status")).count());assertSame(params,bound.getParameterObject());}
 @Test void existingMybatisSpringBuildsFactoryWithUpdatedCoreWithoutOpeningConnection()throws Exception{DataSource source=mock(DataSource.class);var bean=new SqlSessionFactoryBean();bean.setDataSource(source);bean.setMapperLocations(new ClassPathResource("mapper/Ledger.xml"));bean.afterPropertiesSet();assertNotNull(bean.getObject());assertTrue(bean.getObject().getConfiguration().hasStatement("Ledger.newOpening"));verify(source,never()).getConnection();verify(source,never()).getConnection(anyString(),anyString());}
 @Test void embeddedOgnlActuallyContainsPatchedVersion()throws Exception{var p=new Properties();try(var in=Resources.getResourceAsStream("META-INF/maven/ognl/ognl/pom.properties")){p.load(in);}String[] v=p.getProperty("version").split("\\.");int major=Integer.parseInt(v[0]),minor=Integer.parseInt(v[1]),patch=Integer.parseInt(v[2]);assertTrue(major>3||major==3&&(minor>4||minor==4&&patch>=13),"The relocated OGNL copy, not an unrelated standalone JAR, must be patched");}
}
