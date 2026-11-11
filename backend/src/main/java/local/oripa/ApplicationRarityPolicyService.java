package local.oripa;

import java.util.*;
import java.math.BigInteger;
import java.util.random.RandomGenerator;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import static local.oripa.Api.*;

/** Inactive integration seam. No HTTP writes or activation operation. */
@Service
class ApplicationRarityPolicyService {
 static final String POLICY="APPLICATION_RARITY_V1";
 static final String ALGORITHM="secure-random-per-card-rarity-v1";
 final Db db;final InactiveRarityPolicyService drafts;final boolean enabled;
 ApplicationRarityPolicyService(Db db,InactiveRarityPolicyService drafts,@Value("${oripa.application-rarity-enabled:false}")boolean enabled){this.db=db;this.drafts=drafts;this.enabled=enabled;}
 void requireEnabled(){if(!enabled)throw fault(422,"RARITY_POLICY_INACTIVE","This rarity policy is not activated.","BACK_TO_PACK");}
 Map<String,Object> find(UUID version,UUID catalog){return db.one("applicationRarityBinding",obj("version",version,"catalog",catalog));}
 Map<String,Object> available(UUID version,UUID catalog){
  var row=find(version,catalog);var policy=db.one("rewardVersion",obj("version",version));
  if(row==null){if(policy!=null&&POLICY.equals(policy.get("policy")))throw new IllegalArgumentException("APPLICATION_BINDING_REQUIRED");return null;}
  requireEnabled();if(catalog!=null&&!Objects.equals(catalog,row.get("catalog_pack_id")))throw new IllegalArgumentException("APPLICATION_CATALOG_MISMATCH");
  if(!version.equals(row.get("pack_version_id")))throw new IllegalArgumentException("APPLICATION_VERSION_MISMATCH");pool(row);return row;
 }
 com.fasterxml.jackson.databind.JsonNode frozen(Map<String,Object> binding){
  String canonical=str(binding,"canonical_snapshot");var frozen=InactiveRarityPolicy.parse(canonical);
  if(!InactiveRarityPolicy.digest(canonical).equals(str(binding,"snapshot_hash"))||!"APPLICATION_PACK_VERSION".equals(frozen.path("kind").asText())||!Objects.toString(binding.get("pack_version_id")).equals(frozen.path("packVersionId").asText())||!Objects.toString(binding.get("catalog_pack_id")).equals(frozen.path("catalogPackId").asText())||!Objects.toString(binding.get("source_policy_id")).equals(frozen.path("sourcePolicyId").asText())||!InactiveRarityPolicy.MODE.equals(frozen.path("mode").asText()))throw new IllegalArgumentException("APPLICATION_BINDING_CORRUPT");
  return frozen;
 }
 // Internal preparation only: source IDs and candidates are obtained from the database, never the caller.
 UUID bindDraft(UUID version,UUID catalog,UUID proposal){requireEnabled();return db.tx(()->{
  var binding=prepareBinding(version,catalog,drafts.load(proposal),db.list("pool",obj("version",version,"catalogPack",catalog)));
  db.write("applicationRarityBind",obj("id",binding.id(),"version",version,"catalog",catalog,"proposal",proposal,"hash",binding.hash(),"canonical",binding.canonical()));return binding.id();
 });}
 record Binding(UUID id,String hash,String canonical){}
 static Binding prepareBinding(UUID version,UUID catalog,InactiveRarityPolicy.Snapshot draft,List<Map<String,Object>> pool){
  UUID proposal=draft.policyId();var s=InactiveRarityPolicy.validate(draft);
  if(!catalog.toString().equals(s.path("catalogPackId").asText()))throw new IllegalArgumentException("CATALOG_BINDING_MISMATCH");
  Map<String,Map<String,Object>> bySource=new HashMap<>();
  for(var c:pool)if(bySource.put(Objects.toString(c.get("source_card_id")),c)!=null)throw new IllegalArgumentException("DUPLICATE_SOURCE");
  if(pool.size()!=s.path("candidates").size())throw new IllegalArgumentException("INCOMPLETE_APPLICATION_POOL");
  List<Map<String,Object>> mapping=new ArrayList<>();Set<Object> ids=new HashSet<>(),assets=new HashSet<>();
  for(var source:s.path("candidates")){var card=bySource.get(source.path("sourceCardId").asText());if(card==null||!(card.get("id") instanceof UUID)||!(card.get("asset_id_snapshot") instanceof UUID)||!s.path("sourceSnapshotId").asText().equals(Objects.toString(card.get("source_snapshot_id")))||!ids.add(card.get("id"))||!assets.add(card.get("asset_id_snapshot")))throw new IllegalArgumentException("APPLICATION_POOL_MISMATCH");if(!source.path("sourceName").asText().equals(card.get("name"))||!source.path("sourceCardNumber").asText().equals(card.get("card_number"))||!source.path("sourceImageUrl").asText().equals(card.get("image_url"))||!source.path("sourceRarityRaw").asText().equals(card.get("original_rarity")))throw new IllegalArgumentException("SOURCE_IDENTITY_DRIFT");mapping.add(obj("cardId",card.get("id"),"sourceCardId",card.get("source_card_id"),"assetId",card.get("asset_id_snapshot"),"weight",source.path("weight").asText(),"rarity",source.path("rarity").asText(),"language",card.get("language")));}
  String canonical=InactiveRarityPolicy.canonical(obj("kind","APPLICATION_PACK_VERSION","packVersionId",version,"catalogPackId",catalog,"sourcePolicyId",proposal,"sourceSnapshotHash",draft.snapshotHash(),"sourceSnapshotId",s.path("sourceSnapshotId").asText(),"mode",InactiveRarityPolicy.MODE,"totalWeight",s.path("totalWeight").asText(),"candidates",mapping));
  String hash=InactiveRarityPolicy.digest(canonical);UUID id=UUID.nameUUIDFromBytes(hash.getBytes(java.nio.charset.StandardCharsets.UTF_8));
  return new Binding(id,hash,canonical);
 }
 List<Map<String,Object>> pool(Map<String,Object> binding){
  requireEnabled();var frozen=frozen(binding);var draft=drafts.load(id(binding,"source_policy_id"));var source=InactiveRarityPolicy.validate(draft);
  if(!draft.snapshotHash().equals(frozen.path("sourceSnapshotHash").asText())||!source.path("totalWeight").asText().equals(frozen.path("totalWeight").asText())||!source.path("sourceSnapshotId").asText().equals(frozen.path("sourceSnapshotId").asText()))throw new IllegalArgumentException("BOUND_SOURCE_MISMATCH");
  var rows=db.list("pool",obj("version",binding.get("pack_version_id"),"catalogPack",binding.get("catalog_pack_id")));
  if(rows.size()!=frozen.path("candidates").size()||rows.size()!=source.path("candidates").size()||rows.isEmpty())throw new IllegalArgumentException("BOUND_POOL_UNAVAILABLE");
  Map<String,com.fasterxml.jackson.databind.JsonNode> mapping=new HashMap<>(),sources=new HashMap<>();Set<String> sourceIds=new HashSet<>(),assets=new HashSet<>();
  for(var c:source.path("candidates"))sources.put(c.path("sourceCardId").asText(),c);
  for(var c:frozen.path("candidates")){if(mapping.put(c.path("cardId").asText(),c)!=null||!sourceIds.add(c.path("sourceCardId").asText())||!assets.add(c.path("assetId").asText()))throw new IllegalArgumentException("BOUND_POOL_DUPLICATE");}
  for(var row:rows){var c=mapping.remove(Objects.toString(row.get("id")));if(c==null)throw new IllegalArgumentException("BOUND_POOL_MISMATCH");var original=sources.get(c.path("sourceCardId").asText());
   if(original==null||!c.path("sourceCardId").asText().equals(Objects.toString(row.get("source_card_id")))||!c.path("assetId").asText().equals(Objects.toString(row.get("asset_id_snapshot")))||!frozen.path("sourceSnapshotId").asText().equals(Objects.toString(row.get("source_snapshot_id")))||!original.path("weight").asText().equals(c.path("weight").asText())||!original.path("rarity").asText().equals(c.path("rarity").asText())||!original.path("sourceName").asText().equals(row.get("name"))||!original.path("sourceCardNumber").asText().equals(row.get("card_number"))||!original.path("sourceImageUrl").asText().equals(row.get("image_url"))||!original.path("sourceRarityRaw").asText().equals(row.get("original_rarity"))||(c.has("language")&&!c.path("language").asText().equals(Objects.toString(row.get("language")))))throw new IllegalArgumentException("BOUND_IDENTITY_MISMATCH");
   row.put("weight",new java.math.BigDecimal(c.path("weight").asText()));
  }return rows;
 }
 void confirm(UUID opening,Map<String,Object> binding){if(binding!=null){requireEnabled();db.write("applicationRarityConfirm",obj("opening",opening,"binding",binding.get("binding_id")));}}
 Map<String,Object> opening(UUID opening){var binding=db.one("applicationRarityOpening",obj("opening",opening));if(binding==null){var policy=db.one("applicationRarityOpeningVersion",obj("opening",opening));if(policy!=null&&POLICY.equals(policy.get("policy")))throw new IllegalArgumentException("APPLICATION_OPENING_BINDING_REQUIRED");}else frozen(binding);return binding;}
 void decorate(Map<String,Object> view,Map<String,Object> binding){
  if(binding==null)return;
  view.putAll(obj("probabilityPolicy",InactiveRarityPolicy.MODE,"probabilityVersionId",binding.get("binding_id"),"applicationPoolBound",true,"rarityPolicyStatus",enabled?"INTERNAL_OPT_IN":"INACTIVE"));
  // Summary/history have no candidate detail. Do not re-resolve historical classifications.
  if(!(view.get("cards") instanceof List<?> cards)||cards.isEmpty())return;
  var frozen=frozen(binding);var draft=drafts.load(id(binding,"source_policy_id"));var source=InactiveRarityPolicy.validate(draft);
  if(!draft.snapshotHash().equals(frozen.path("sourceSnapshotHash").asText())||!source.path("totalWeight").asText().equals(frozen.path("totalWeight").asText())||!source.path("catalogPackId").asText().equals(frozen.path("catalogPackId").asText())||!source.path("sourceSnapshotId").asText().equals(frozen.path("sourceSnapshotId").asText()))throw new IllegalArgumentException("BOUND_DISCLOSURE_SOURCE_MISMATCH");
  Map<String,com.fasterxml.jackson.databind.JsonNode> sources=new HashMap<>(),boundCards=new HashMap<>();
  for(var c:source.path("candidates"))sources.put(c.path("sourceCardId").asText(),c);
  for(var c:frozen.path("candidates"))if(boundCards.put(c.path("cardId").asText(),c)!=null)throw new IllegalArgumentException("BOUND_DISCLOSURE_DUPLICATE");
  if(cards.size()!=sources.size()||cards.size()!=boundCards.size())throw new IllegalArgumentException("BOUND_DISCLOSURE_INCOMPLETE");
  var denominator=new java.math.BigDecimal(source.path("totalWeight").asText());List<Map<String,Object>> resolved=new ArrayList<>(),weights=new ArrayList<>();
  for(var value:cards){
   if(!(value instanceof Map<?,?> card))throw new IllegalArgumentException("BOUND_DISCLOSURE_CARD_INVALID");
   var bound=boundCards.remove(Objects.toString(card.get("id")));var c=sources.remove(Objects.toString(card.get("sourceCardId")));
   if(bound==null||c==null||!bound.path("sourceCardId").asText().equals(c.path("sourceCardId").asText())||!bound.path("weight").asText().equals(c.path("weight").asText())||!bound.path("rarity").asText().equals(c.path("rarity").asText()))throw new IllegalArgumentException("BOUND_DISCLOSURE_CARD_MISMATCH");
   Map<String,Object> corrected=new HashMap<>();card.forEach((k,v)->corrected.put(k.toString(),v));
   corrected.putAll(obj("rarity",c.path("rarity").asText(),"resolvedRarity",c.path("rarity").asText(),"rarityRank",c.path("rank").asInt(),"sourceRarityRaw",c.path("sourceRarityRaw").asText(),"rarityResolutionStatus","FROZEN_APPLICATION_POLICY"));resolved.add(corrected);
   var numerator=new java.math.BigDecimal(c.path("weight").asText());weights.add(obj("cardId",card.get("id"),"weight",numerator,"probability",numerator.divide(denominator,java.math.MathContext.DECIMAL128),"numerator",numerator,"denominator",denominator));
  }
  List<Object> levels=new ArrayList<>(),observed=new ArrayList<>();for(var level:source.path("levels")){levels.add(InactiveRarityPolicy.JSON.convertValue(level,Object.class));observed.add(obj("label",level.path("label").asText(),"cardCount",level.path("cardCount").asInt()));}
  var taxonomy=obj("status","READY","referenceStatus",source.path("referenceStatus").asText(),"levels",levels,"observed",observed,"unplaced",List.of(),"applicationPoolBound",true,"probabilityVersionId",binding.get("binding_id"));
  for(String key:List.of("referenceVersion","referenceHash","sourceSnapshotId","sourceUrls","referenceScope","referenceCaveat","sourcePage"))if(source.hasNonNull(key))taxonomy.put(key,InactiveRarityPolicy.JSON.convertValue(source.get(key),Object.class));
  view.putAll(obj("cards",resolved,"weights",weights,"weightTotal",denominator,"rarityTaxonomy",taxonomy));
  // Latest-reference draft previews are unrelated to this already frozen application version.
  view.remove("rarityProbabilityPreview");view.remove("rarityPolicyDraft");
 }
 boolean draw(Map<String,Object> opening,RandomGenerator random){
  var binding=opening(id(opening,"opening_id"));if(binding==null)return false;requireEnabled();pool(binding);
  var draft=drafts.load(id(binding,"source_policy_id"));var s=InactiveRarityPolicy.validate(draft);var frozen=InactiveRarityPolicy.parse(str(binding,"canonical_snapshot"));
  BigInteger ticket=InactiveRarityPolicy.ticket(new BigInteger(s.path("totalWeight").asText()),random);
  var chosen=InactiveRarityPolicy.selected(s,ticket);var card=java.util.stream.StreamSupport.stream(frozen.path("candidates").spliterator(),false).filter(c->c.path("sourceCardId").asText().equals(chosen.path("sourceCardId").asText())).findFirst().orElseThrow();
  UUID draw=UUID.randomUUID();db.write("drawInsert",obj("drawId",draw,"id",opening.get("opening_id"),"user",opening.get("user_id"),"version",opening.get("pack_version_id"),"card",UUID.fromString(card.path("cardId").asText()),"asset",UUID.fromString(card.path("assetId").asText()),"algorithm",ALGORITHM));
  db.write("applicationRarityEvidence",obj("draw",draw,"binding",binding.get("binding_id"),"ticket",ticket.toString(),"source",UUID.fromString(chosen.path("sourceCardId").asText()),"numerator",chosen.path("weight").asText(),"denominator",s.path("totalWeight").asText()));return true;
 }
 /** Trusted database anchor, not caller-supplied policy. Consistency replay does not prove entropy. */
 boolean verifyDraw(UUID draw){var e=db.one("applicationRarityReplay",obj("draw",draw));if(e==null)return false;try{var draft=drafts.load(id(e,"source_policy_id"));var s=InactiveRarityPolicy.validate(draft);var c=InactiveRarityPolicy.selected(s,new BigInteger(str(e,"ticket")));var b=InactiveRarityPolicy.parse(str(e,"canonical_snapshot"));return InactiveRarityPolicy.digest(str(e,"canonical_snapshot")).equals(str(e,"snapshot_hash"))&&c.path("sourceCardId").asText().equals(str(e,"source_card_id"))&&c.path("weight").asText().equals(str(e,"numerator"))&&s.path("totalWeight").asText().equals(str(e,"denominator"))&&java.util.stream.StreamSupport.stream(b.path("candidates").spliterator(),false).anyMatch(x->x.path("sourceCardId").asText().equals(str(e,"source_card_id"))&&x.path("cardId").asText().equals(str(e,"card_id")));}catch(RuntimeException ex){return false;}}
}
