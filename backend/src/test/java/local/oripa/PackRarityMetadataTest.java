package local.oripa;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static local.oripa.Api.obj;
class PackRarityMetadataTest {
 PackRarityMetadata fixture() throws Exception {return new PackRarityMetadata(new ObjectMapper().readTree("""
 {"version":"PACK_RARITY_REFERENCE_V1","activation":"PREVIEW_ONLY","provisionalPreviewRatio":2,"sourceSnapshotId":"snapshot","printedCorrections":[{"sourceCardId":"printed","cardNumber":"X 003/010","imageUrl":"https://cards.image.pokemonkorea.co.kr/a.png","code":"SR"}],"identityReview":[{"sourceCardId":"held","cardNumber":"X 003/010","imageUrl":"https://cards.image.pokemonkorea.co.kr/a.png"}],"unmarkedSelectors":[{"prefix":"X","numberDenominator":10,"collectorNumbers":[3],"expectedCount":1,"sourceCardIds":["variant"]}],"packRules":[{"catalogPackId":"pack","referenceStatus":"PRIMARY_SOURCE","orderedLabels":["C","R","SR"],"sourceUrls":[]},{"catalogPackId":"convention","referenceStatus":"CONVENTIONAL","orderedLabels":["C","R","SR"]}]}
 """));}
 Map<String,Object> card(String id,String rarity){return obj("id",id,"source_card_id",id,"source_snapshot_id","snapshot","original_rarity",rarity,"card_number","X 003/010","image_url","https://cards.image.pokemonkorea.co.kr/a.png");}
 @Test void correctionsRequireImmutableIdentityAndKeepRaw() throws Exception {
  var f=fixture();var c=card("printed","");assertEquals("SR",f.resolve(c).get("resolvedRarity"));assertEquals("",f.resolve(c).get("sourceRarityRaw"));assertEquals("",c.get("original_rarity"));
  c.put("source_snapshot_id","other");assertEquals("UNKNOWN",f.resolve(c).get("resolvedRarity"));
  c=card("printed","R");assertEquals("R",f.resolve(c).get("resolvedRarity"));
  c=card("printed","");c.put("image_url","https://evil.invalid/a.png");assertEquals("UNKNOWN",f.resolve(c).get("resolvedRarity"));
  c=card("printed","");c.put("image_url","http://cards.image.pokemonkorea.co.kr/a.png?cache=1#fragment");assertEquals("SR",f.resolve(c).get("resolvedRarity"));
  c=card("printed","");c.put("image_url","https://cards.image.pokemonkorea.co.kr/changed.png");assertEquals("IDENTITY_REVIEW",f.resolve(c).get("resolvedRarity"));
  assertEquals("IDENTITY_REVIEW",f.resolve(card("held","")).get("resolvedRarity"));
  assertEquals("NO_PRINTED_RARITY",f.resolve(card("variant","")).get("resolvedRarity"));
  for(String number:List.of("X 9999999999999999999999/010","X 003/9999999999999999999999","X broken/010")){c=card("variant","");c.put("card_number",number);assertEquals("UNKNOWN",f.resolve(c).get("resolvedRarity"));}
 }
 @SuppressWarnings("unchecked")
 @Test void perCardOddsStrictlyDecreaseDespiteCountsAndNormalizeExactly()throws Exception{
  var f=fixture();List<Map<String,Object>> cards=new ArrayList<>();for(int i=0;i<100;i++)cards.add(card("common"+i,"C"));cards.add(card("rare","R"));cards.add(card("super","SR"));
  var preview=(Map<String,Object>)f.pack("pack","snapshot",cards).get("rarityProbabilityPreview");assertEquals(true,preview.get("eligible"));var weights=(List<Map<String,Object>>)preview.get("weights");
  BigInteger sum=BigInteger.ZERO;for(var w:weights)sum=sum.add(new BigInteger((String)w.get("numerator")));assertEquals(sum.toString(),weights.get(0).get("denominator"));
  assertTrue(((BigDecimal)weights.get(0).get("probability")).compareTo((BigDecimal)weights.get(100).get("probability"))>0);assertTrue(((BigDecimal)weights.get(100).get("probability")).compareTo((BigDecimal)weights.get(101).get("probability"))>0);
  assertFalse(cards.get(0).containsKey("probability"));
 }
 @SuppressWarnings("unchecked")
 @Test void incompleteSpecialUnknownSnapshotAndConventionalOrdersNeverPreview()throws Exception{
  var f=fixture();for(var label:List.of("NO_PRINTED_RARITY","UNKNOWN","IDENTITY_REVIEW","PR","AR")){var p=(Map<String,Object>)f.pack("pack","snapshot",List.of(card("x",label))).get("rarityProbabilityPreview");assertEquals("BLOCKED",p.get("status"));assertEquals(List.of(),p.get("weights"));}
  for(var pack:List.of("convention","missing"))assertEquals(false,((Map<String,Object>)f.pack(pack,"snapshot",List.of(card("x","C"))).get("rarityProbabilityPreview")).get("eligible"));
  assertEquals(false,((Map<String,Object>)f.pack("pack","different",List.of(card("x","C"))).get("rarityProbabilityPreview")).get("eligible"));
 }
 @Test void duplicateOrIncompleteReferenceRejected()throws Exception {
  var f=fixture();var duplicate=f.reference.deepCopy();((com.fasterxml.jackson.databind.node.ArrayNode)duplicate.path("packRules")).add(duplicate.path("packRules").get(0));assertThrows(IllegalArgumentException.class,()->new PackRarityMetadata(duplicate));
  var mismatch=f.reference.deepCopy();((com.fasterxml.jackson.databind.node.ObjectNode)mismatch.path("unmarkedSelectors").get(0)).put("expectedCount",2);assertThrows(IllegalArgumentException.class,()->new PackRarityMetadata(mismatch));
 }
 @SuppressWarnings("unchecked")
 @Test void gapsCompactAndUnknownVariantDoesNotInheritUnmarkedStatus()throws Exception {
  var f=fixture();assertEquals("UNKNOWN",f.resolve(card("new-variant","")).get("resolvedRarity"));
  var result=f.pack("pack","snapshot",List.of(card("c","C"),card("sr","SR")));var preview=(Map<String,Object>)result.get("rarityProbabilityPreview");var weights=(List<Map<String,Object>>)preview.get("weights");assertEquals("2",weights.get(0).get("numerator"));assertEquals("1",weights.get(1).get("numerator"));
 }

 @Test void reviewedResourceLoadsAllGuardedCorrectionsAndHeldCards() {
  var f=PackRarityMetadata.INSTANCE;assertEquals(36,f.reference.path("printedCorrections").size());assertEquals(56,f.reference.path("identityReview").size());assertEquals(121,f.reference.path("packRules").size());
  Map<String,Integer> statuses=new HashMap<>();for(var r:f.reference.path("packRules"))statuses.merge(r.path("referenceStatus").asText(),1,Integer::sum);assertEquals(Map.of("PRIMARY_SOURCE",58,"CONVENTIONAL",22,"UNRESOLVED",41),statuses);
  for(String section:List.of("printedCorrections","identityReview"))for(var r:f.reference.path(section)) {
   var c=obj("source_card_id",r.path("sourceCardId").asText(),"source_snapshot_id",f.reference.path("sourceSnapshotId").asText(),"original_rarity","","card_number",r.path("cardNumber").asText(),"image_url",r.path("imageUrl").asText());
   assertEquals(section.equals("printedCorrections")?r.path("code").asText():"IDENTITY_REVIEW",f.resolve(c).get("resolvedRarity"));assertEquals("",f.resolve(c).get("sourceRarityRaw"));
   c.put("source_snapshot_id","wrong-snapshot");assertEquals("UNKNOWN",f.resolve(c).get("resolvedRarity"));
  }
  int count=0;for(var r:f.reference.path("unmarkedSelectors")){assertEquals(r.path("expectedCount").asInt(),r.path("sourceCardIds").size());count+=r.path("sourceCardIds").size();}assertEquals(558,count);assertEquals(650,count+f.reference.path("printedCorrections").size()+f.reference.path("identityReview").size());
  boolean cp2=false,s8a=false;for(var r:f.reference.path("printedCorrections")){if(r.path("cardNumber").asText().equals("CP2 009/027")){assertEquals("R",r.path("code").asText());cp2=true;}if(r.path("cardNumber").asText().startsWith("S8A "))s8a=true;}assertTrue(cp2);assertTrue(s8a);
 }

 PackRarityMetadata resolvedFixture()throws Exception {
  var root=(com.fasterxml.jackson.databind.node.ObjectNode)fixture().reference.deepCopy();
  root.putArray("identityResolutions").add(new ObjectMapper().readTree("""
  {"sourceCardId":"held","cardNumber":"X 003/010","imageUrl":"https://cards.image.pokemonkorea.co.kr/a.png","sourceName":"Verified card","printedCardNumber":"X 004/010","printedName":"Verified card","rarity":"NO_PRINTED_RARITY","resolution":"CATALOG_IMAGE_NUMBER_DISAGREEMENT","sourceUrls":["https://pokemonkorea.co.kr/cards/detail/1"],"verificationMethod":"Official name and artwork comparison"}
  """));return new PackRarityMetadata(root);
 }
 @Test void identityResolutionPreservesRawFieldsAndRequiresEveryGuard()throws Exception {
  var f=resolvedFixture();var c=card("held","");c.put("name","Verified card");var before=new HashMap<>(c);var result=f.resolve(c);
  assertEquals("NO_PRINTED_RARITY",result.get("resolvedRarity"));assertEquals("X 004/010",result.get("printedCardNumber"));assertEquals("X 003/010",result.get("sourceCardNumberRaw"));assertEquals("CATALOG_IMAGE_NUMBER_DISAGREEMENT",result.get("cardIdentityStatus"));assertEquals(before,c);
  for(var change:Map.of("name","Other card","card_number","X 005/010","image_url","https://cards.image.pokemonkorea.co.kr/other.png","source_card_id","unknown","source_snapshot_id","other","original_rarity","R").entrySet()) {
   var altered=new HashMap<>(c);altered.put(change.getKey(),change.getValue());assertFalse(f.resolve(altered).containsKey("printedCardNumber"));assertNotEquals("NO_PRINTED_RARITY",f.resolve(altered).get("resolvedRarity"));
  }
  c.put("image_url","http://cards.image.pokemonkorea.co.kr/a.png?cache=1");assertEquals("NO_PRINTED_RARITY",f.resolve(c).get("resolvedRarity"));
 }
 @Test void duplicateOrUnguardedIdentityResolutionRejected()throws Exception {
  var f=resolvedFixture();var duplicate=f.reference.deepCopy();((com.fasterxml.jackson.databind.node.ArrayNode)duplicate.path("identityResolutions")).add(duplicate.path("identityResolutions").get(0));assertThrows(IllegalArgumentException.class,()->new PackRarityMetadata(duplicate));
  for(String field:List.of("sourceCardId","cardNumber","imageUrl")){var changed=f.reference.deepCopy();((com.fasterxml.jackson.databind.node.ObjectNode)changed.path("identityResolutions").get(0)).put(field,"wrong");assertThrows(IllegalArgumentException.class,()->new PackRarityMetadata(changed));}
 }

 @Test void officialEvidenceHostIsExplicitAndDoesNotExpandImageHosts() {
  assertTrue(PackRarityMetadata.officialEvidenceUrl("https://pokemoncard.co.kr/cards/detail/BS2016004113"));
  for(String url:List.of("https://pokemoncard.co.kr.evil.invalid/cards/detail/1","https://user@pokemoncard.co.kr/cards/detail/1","https://pokemoncard.co.kr:444/cards/detail/1","javascript:alert(1)","https://unverified.invalid/cards/detail/1"))assertFalse(PackRarityMetadata.officialEvidenceUrl(url));
  assertNull(CatalogController.imageUrl("https://pokemoncard.co.kr/cards/detail/BS2016004113"));
 }

 @Test void allReviewedIdentityResolutionsMatchAndGuardEveryOriginalField() {
  var f=PackRarityMetadata.INSTANCE;assertEquals(56,f.reference.path("identityResolutions").size());Map<String,Integer> statuses=new HashMap<>();
  for(var r:f.reference.path("identityResolutions")) {
   statuses.merge(r.path("resolution").asText(),1,Integer::sum);
   var c=obj("source_card_id",r.path("sourceCardId").asText(),"source_snapshot_id",f.reference.path("sourceSnapshotId").asText(),"original_rarity","","name",r.path("sourceName").asText(),"card_number",r.path("cardNumber").asText(),"image_url",r.path("imageUrl").asText());var before=new HashMap<>(c);var result=f.resolve(c);
   assertEquals("NO_PRINTED_RARITY",result.get("resolvedRarity"));assertEquals(r.path("printedCardNumber").asText(),result.get("printedCardNumber"));assertEquals(r.path("printedName").asText(),result.get("printedName"));assertEquals(r.path("cardNumber").asText(),result.get("sourceCardNumberRaw"));assertEquals(r.path("resolution").asText(),result.get("cardIdentityStatus"));assertEquals(before,c);
   for(String key:List.of("source_card_id","source_snapshot_id","name","card_number","image_url","original_rarity")){var bad=new HashMap<>(c);bad.put(key,"mismatch");assertFalse(f.resolve(bad).containsKey("printedCardNumber"));assertNotEquals("NO_PRINTED_RARITY",f.resolve(bad).get("resolvedRarity"));}
  }
  assertEquals(Map.of("CATALOG_IMAGE_NUMBER_DISAGREEMENT",53,"VERIFIED_MATCH",3),statuses);
 }
 @SuppressWarnings("unchecked")
 @Test void packEvidenceScopeAndCaveatRemainInApi() {
  var f=PackRarityMetadata.INSTANCE;int checked=0;
  for(var r:f.reference.path("packRules"))if(r.has("referenceScope")) {
   var result=(Map<String,Object>)f.pack(r.path("catalogPackId").asText(),f.reference.path("sourceSnapshotId").asText(),List.of()).get("rarityTaxonomy");assertEquals(r.path("referenceScope").asText(),result.get("referenceScope"));
   if(r.has("referenceCaveat"))assertEquals(r.path("referenceCaveat").asText(),result.get("referenceCaveat"));if(r.has("sourcePage"))assertEquals(r.path("sourcePage").asInt(),((Number)result.get("sourcePage")).intValue());checked++;
  }
  assertTrue(checked>=30);
 }

}
