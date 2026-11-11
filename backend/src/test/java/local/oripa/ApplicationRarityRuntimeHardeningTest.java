package local.oripa;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;
import static local.oripa.Api.obj;
class ApplicationRarityRuntimeHardeningTest {
 record Fixture(Db db,ApplicationRarityPolicyService service,UUID version,UUID catalog,Map<String,Object> binding,List<Map<String,Object>> rows){}
 Fixture fixture()throws Exception{
  var audit=InactiveRarityPolicyTest.audited().get(0);var draft=InactiveRarityPolicyTest.snapshot(audit);var source=InactiveRarityPolicy.validate(draft);UUID version=UUID.randomUUID(),catalog=UUID.fromString(audit.get(0).asText());List<Map<String,Object>> rows=new ArrayList<>();
  for(var c:source.path("candidates"))rows.add(obj("id",UUID.randomUUID(),"source_card_id",UUID.fromString(c.path("sourceCardId").asText()),"asset_id_snapshot",UUID.randomUUID(),"source_snapshot_id",UUID.fromString(source.path("sourceSnapshotId").asText()),"name",c.path("sourceName").asText(),"card_number",c.path("sourceCardNumber").asText(),"image_url",c.path("sourceImageUrl").asText(),"original_rarity",c.path("sourceRarityRaw").asText(),"language","ko"));
  var prepared=ApplicationRarityPolicyService.prepareBinding(version,catalog,draft,rows);var binding=obj("binding_id",prepared.id(),"pack_version_id",version,"catalog_pack_id",catalog,"source_policy_id",draft.policyId(),"snapshot_hash",prepared.hash(),"canonical_snapshot",prepared.canonical());
  var db=mock(Db.class);var drafts=mock(InactiveRarityPolicyService.class);when(drafts.load(draft.policyId())).thenReturn(draft);when(db.one(eq("applicationRarityBinding"),any())).thenReturn(binding);when(db.one(eq("rewardVersion"),any())).thenReturn(obj("policy",ApplicationRarityPolicyService.POLICY));when(db.list(eq("pool"),any())).thenReturn(rows);
  return new Fixture(db,new ApplicationRarityPolicyService(db,drafts,true),version,catalog,binding,rows);
 }
 @Test void explicitPolicyCannotFallbackWithoutBinding(){for(boolean enabled:List.of(false,true)){var db=mock(Db.class);when(db.one(eq("applicationRarityBinding"),any())).thenReturn(null);when(db.one(eq("rewardVersion"),any())).thenReturn(obj("policy",ApplicationRarityPolicyService.POLICY));var service=new ApplicationRarityPolicyService(db,mock(InactiveRarityPolicyService.class),enabled);assertThrows(IllegalArgumentException.class,()->service.available(UUID.randomUUID(),null));}}
 @Test void existingOpeningCannotFallbackWhenItsBindingIsMissing(){var db=mock(Db.class);when(db.one(eq("applicationRarityOpening"),any())).thenReturn(null);when(db.one(eq("applicationRarityOpeningVersion"),any())).thenReturn(obj("policy",ApplicationRarityPolicyService.POLICY));var service=new ApplicationRarityPolicyService(db,mock(InactiveRarityPolicyService.class),true);assertThrows(IllegalArgumentException.class,()->service.opening(UUID.randomUUID()));}
 @Test void validFrozenBindingUsesExactWeightsAndNoLiveReferenceQuery()throws Exception{var f=fixture();assertSame(f.binding,f.service.available(f.version,f.catalog));assertTrue(f.rows.stream().allMatch(c->((java.math.BigDecimal)c.get("weight")).signum()>0));verify(f.db,never()).one(eq("rarityDraftSourcePack"),any());}
 @Test void missingAddedOrDuplicatedCandidateFailsClosed()throws Exception{for(int mode=0;mode<3;mode++){var f=fixture();if(mode==0)f.rows.remove(0);else if(mode==1)f.rows.add(new HashMap<>(f.rows.get(0)));else f.rows.set(1,new HashMap<>(f.rows.get(0)));assertThrows(IllegalArgumentException.class,()->f.service.available(f.version,f.catalog));}}
 @Test void changedIdentityAssetLanguageAndHashFailClosed()throws Exception{for(String key:List.of("source_card_id","asset_id_snapshot","source_snapshot_id","name","card_number","image_url","original_rarity","language")){var f=fixture();f.rows.get(0).put(key,"wrong");assertThrows(IllegalArgumentException.class,()->f.service.available(f.version,f.catalog),key);}var f=fixture();f.binding.put("snapshot_hash","0".repeat(64));assertThrows(IllegalArgumentException.class,()->f.service.available(f.version,f.catalog));}
 @Test void flagOffBlocksBoundReadWhileLegacyStillAvailable()throws Exception{var f=fixture();var off=new ApplicationRarityPolicyService(f.db,f.service.drafts,false);assertThrows(Api.Fault.class,()->off.available(f.version,f.catalog));when(f.db.one(eq("applicationRarityBinding"),any())).thenReturn(null);when(f.db.one(eq("rewardVersion"),any())).thenReturn(obj("policy","UNIFORM_CARD_WEIGHT_V1"));assertNull(off.available(f.version,f.catalog));}
 @Test void lockStatementPrecedesActivePointerRead(){var db=mock(Db.class);var ledger=new LedgerService(db,mock(CollectionUpgradeService.class),mock(OriginalRewards.class),mock(DailyRewardQuota.class));UUID pack=UUID.randomUUID(),version=UUID.randomUUID();assertThrows(Api.Fault.class,()->ledger.validPack(pack,version));var order=inOrder(db);order.verify(db).one(eq("lockPackForOpening"),any());order.verify(db).one(eq("pack"),any());}

 @Test void boundDisclosureOverridesChangedLiveMetadataAndRemovesInactiveOverlays()throws Exception{
  var f=fixture();var source=InactiveRarityPolicy.validate(f.service.drafts.load((UUID)f.binding.get("source_policy_id")));
  List<Map<String,Object>> cards=f.rows.stream().map(c->obj("id",c.get("id"),"sourceCardId",c.get("source_card_id"),"rarity","CHANGED_LIVE_RARITY","resolvedRarity","CHANGED_LIVE_RARITY","sourceRarityRaw","CHANGED_RAW","rarityResolutionStatus","CHANGED_LIVE_STATUS")).toList();
  var detail=obj("cards",cards,"rarityTaxonomy",obj("referenceHash","changed-live-reference","levels",List.of(obj("label","CHANGED_LIVE_RARITY","rank",999))),"rarityProbabilityPreview",obj("eligible",true,"weights",List.of()),"rarityPolicyDraft",obj("status","INACTIVE"),"weights",List.of());
  f.service.decorate(detail,f.binding);
  assertFalse(detail.containsKey("rarityProbabilityPreview"));assertFalse(detail.containsKey("rarityPolicyDraft"));
  var taxonomy=(Map<?,?>)detail.get("rarityTaxonomy");assertEquals(source.path("referenceHash").asText(),taxonomy.get("referenceHash"));assertEquals(source.path("referenceStatus").asText(),taxonomy.get("referenceStatus"));assertEquals(InactiveRarityPolicy.JSON.convertValue(source.path("levels"),Object.class),taxonomy.get("levels"));
  for(String key:List.of("referenceScope","referenceCaveat","sourceUrls","sourcePage"))if(source.hasNonNull(key))assertEquals(InactiveRarityPolicy.JSON.convertValue(source.get(key),Object.class),taxonomy.get(key));
  var resolved=(List<Map<String,Object>>)detail.get("cards");var weights=(List<Map<String,Object>>)detail.get("weights");
  for(var card:resolved){var expected=java.util.stream.StreamSupport.stream(source.path("candidates").spliterator(),false).filter(c->c.path("sourceCardId").asText().equals(card.get("sourceCardId").toString())).findFirst().orElseThrow();assertEquals(expected.path("rarity").asText(),card.get("rarity"));assertEquals(expected.path("rarity").asText(),card.get("resolvedRarity"));assertEquals(expected.path("rank").asInt(),card.get("rarityRank"));assertEquals(expected.path("sourceRarityRaw").asText(),card.get("sourceRarityRaw"));var w=weights.stream().filter(x->x.get("cardId").equals(card.get("id"))).findFirst().orElseThrow();assertEquals(new java.math.BigDecimal(expected.path("weight").asText()),w.get("numerator"));assertEquals(new java.math.BigDecimal(source.path("totalWeight").asText()),w.get("denominator"));}
  assertEquals("CHANGED_LIVE_RARITY",cards.get(0).get("resolvedRarity"),"Do not mutate shared input DTO maps");
 }
 @Test void unboundViewIsUntouchedAndHistoryDecorationDoesNotLoadDraft(){
  var db=mock(Db.class);var drafts=mock(InactiveRarityPolicyService.class);var service=new ApplicationRarityPolicyService(db,drafts,true);var view=obj("cards",List.of(obj("resolvedRarity","LIVE")),"rarityPolicyDraft",obj("status","INACTIVE"));var before=new HashMap<>(view);service.decorate(view,null);assertEquals(before,view);
  var history=obj("openingId",UUID.randomUUID());service.decorate(history,obj("binding_id",UUID.randomUUID()));assertEquals(true,history.get("applicationPoolBound"));assertFalse(history.containsKey("rarityTaxonomy"));verifyNoInteractions(drafts);
 }
}
