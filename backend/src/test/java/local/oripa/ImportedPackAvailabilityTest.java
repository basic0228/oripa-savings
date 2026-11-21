package local.oripa;

import java.util.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.mock.env.MockEnvironment;
import static local.oripa.Api.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ImportedPackAvailabilityTest {
  @Test void productionDefaultOffIsReversibleAndLocalFixturesAreUnchanged(){
    var env=new MockEnvironment().withProperty("oripa.runtime","RAILWAY_MOCK")
      .withProperty("oripa.allowed-origin","https://fixture.up.railway.app")
      .withProperty("oripa.cookie-secure","true").withProperty("server.servlet.session.cookie.secure","true");
    assertFalse(new RuntimePolicy(env).importedPacksEnabled);
    assertFalse(new RuntimePolicy(env).importedCardsEnabled);
    assertFalse(new RuntimePolicy(env.withProperty("oripa.imported-packs-enabled","true")).importedPacksEnabled);
    assertTrue(new RuntimePolicy(env.withProperty("oripa.imported-cards-enabled","true")).importedPacksEnabled);
    assertTrue(new RuntimePolicy(new MockEnvironment()).importedPacksEnabled);
  }
  @Test void disablingPacksDoesNotDisableStandaloneCatalogAndCardPreview(){
    var snapshot=UUID.randomUUID();var card=UUID.randomUUID();var pack=UUID.randomUUID();
    var sql=mock(SqlSessionTemplate.class);
    var cardRow=obj("id",card,"name","fixture","source_record_id",1L,"original_rarity","R","payload","{}");
    when(sql.selectOne("Catalog.snapshot")).thenReturn(obj("snapshot_id",snapshot));
    when(sql.selectOne(eq("Catalog.card"),any())).thenReturn(cardRow);
    when(sql.selectList(eq("Catalog.cards"),any())).thenReturn(List.of(cardRow));
    when(sql.selectOne(eq("Catalog.cardCount"),any())).thenReturn(1L);
    when(sql.selectList(eq("Catalog.pool"),any())).thenReturn(List.of(obj("id",card)));
    var env=new MockEnvironment().withProperty("oripa.imported-packs-enabled","false");
    var catalog=new CatalogController(sql,new ObjectMapper(),new RuntimePolicy(env),true);
    assertEquals(0,((Map<?,?>)catalog.packs(24,null,null).get("data")).get("total"));
    assertEquals(404,assertThrows(Api.Fault.class,()->catalog.pack(pack)).status);
    assertEquals(404,assertThrows(Api.Fault.class,()->catalog.cards(24,null,null,null,null,pack)).status);
    assertEquals(card,((Map<?,?>)catalog.card(card).get("data")).get("id"));
    assertEquals(1L,((Map<?,?>)catalog.cards(24,null,null,null,null,null).get("data")).get("total"));
    assertEquals(List.of(card),((Map<?,?>)catalog.pool().get("data")).get("ids"));
    verify(sql,never()).selectOne(eq("Catalog.pack"),any());
    verify(sql,never()).selectList(eq("Catalog.packs"),any());
  }
  @Test void disablingImportedCardsAlsoHidesPackAndAllStandaloneDiscoveryWithoutTouchingRows(){
    var snapshot=UUID.randomUUID();var imported=UUID.randomUUID();
    var sql=mock(SqlSessionTemplate.class);
    when(sql.selectOne("Catalog.snapshot")).thenReturn(obj("snapshot_id",snapshot));
    var env=new MockEnvironment().withProperty("oripa.imported-cards-enabled","false");
    var catalog=new CatalogController(sql,new ObjectMapper(),new RuntimePolicy(env),true);
    var list=(Map<?,?>)catalog.cards(24,null,"fixture",null,null,null).get("data");
    assertEquals(0,list.get("total"));assertEquals(List.of(),list.get("items"));
    assertEquals(404,assertThrows(Api.Fault.class,()->catalog.card(imported)).status);
    assertEquals(404,assertThrows(Api.Fault.class,()->catalog.cards(24,null,null,null,null,imported)).status);
    assertEquals(0,((Map<?,?>)catalog.packs(24,null,null).get("data")).get("total"));
    assertEquals(404,assertThrows(Api.Fault.class,()->catalog.pack(imported)).status);
    assertEquals(List.of(),((Map<?,?>)catalog.filters().get("data")).get("rarities"));
    var preview=(Map<?,?>)catalog.pool().get("data");
    assertEquals(List.of(),preview.get("ids"));assertEquals(true,preview.get("originalsOnly"));assertEquals(false,preview.get("saved"));
    verify(sql,never()).selectOne(anyString(),any());
    verify(sql,never()).selectList(anyString(),any());
  }

}
