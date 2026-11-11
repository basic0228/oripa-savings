package local.oripa;

import com.fasterxml.jackson.databind.JsonNode;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import static local.oripa.Api.*;

/** Internal, deliberately not exposed by a controller or startup hook. No automatic activation. */
@Service
class ApplicationRarityActivationService {
 static final String KIND="APPLICATION_RARITY_ACTIVATION_MANIFEST_V1";
 record Manifest(UUID id,String hash,String canonical) {}
 record Planned(Map<String,Object> entry,InactiveRarityPolicy.Snapshot draft) {}
 record Plan(Manifest manifest,List<Planned> packs) {}
 final Db db;final InactiveRarityPolicyService drafts;final ApplicationRarityPolicyService application;
 final PackRarityMetadata metadata;final JsonNode scope;
 @Autowired ApplicationRarityActivationService(Db db,InactiveRarityPolicyService drafts,ApplicationRarityPolicyService application){this(db,drafts,application,PackRarityMetadata.INSTANCE,loadScope());}
 ApplicationRarityActivationService(Db db,InactiveRarityPolicyService drafts,ApplicationRarityPolicyService application,PackRarityMetadata metadata,JsonNode scope){this.db=db;this.drafts=drafts;this.application=application;this.metadata=metadata;this.scope=scope.deepCopy();}
 static JsonNode loadScope(){try(var in=ApplicationRarityActivationService.class.getResourceAsStream("/rarity/application-activation-58-v1.json")){if(in==null)throw new IllegalStateException("ACTIVATION_SCOPE_MISSING");return InactiveRarityPolicy.JSON.readTree(in);}catch(Exception e){throw new IllegalStateException("ACTIVATION_SCOPE_INVALID",e);}}
 static UUID stableId(String value){return UUID.nameUUIDFromBytes(value.getBytes(StandardCharsets.UTF_8));}
 static Manifest manifest(Object value){String text=InactiveRarityPolicy.canonical(value),hash=InactiveRarityPolicy.digest(text);return new Manifest(stableId(KIND+":"+hash),hash,text);}
 static JsonNode validate(Manifest m){if(m==null||!InactiveRarityPolicy.digest(m.canonical()).equals(m.hash())||!stableId(KIND+":"+m.hash()).equals(m.id()))throw new IllegalArgumentException("MANIFEST_HASH_MISMATCH");var n=InactiveRarityPolicy.parse(m.canonical());if(!KIND.equals(n.path("kind").asText())||!InactiveRarityPolicy.canonical(InactiveRarityPolicy.JSON.convertValue(n,Object.class)).equals(m.canonical()))throw new IllegalArgumentException("MANIFEST_NOT_CANONICAL");return n;}
 void validateScope(){
  if(!"APPLICATION_RARITY_PRIMARY58_SCOPE_V1".equals(scope.path("kind").asText())||scope.path("expectedPackCount").asInt()!=58||scope.path("expectedCandidateCount").asInt()!=4139||!"KOR".equals(scope.path("language").asText())||scope.path("targets").size()!=58||!metadata.referenceHash.equals(scope.path("referenceHash").asText())||!metadata.reference.path("sourceSnapshotId").asText().equals(scope.path("snapshotId").asText()))throw new IllegalArgumentException("ACTIVATION_SCOPE_MISMATCH");
  Set<String> expected=new HashSet<>(),actual=new HashSet<>(),packs=new HashSet<>();int candidates=0;
  for(var r:metadata.reference.path("packRules"))if("PRIMARY_SOURCE".equals(r.path("referenceStatus").asText()))expected.add(r.path("catalogPackId").asText());
  for(var t:scope.path("targets")){for(String key:List.of("catalogPackId","packId","oldVersionId"))UUID.fromString(t.path(key).asText());if(!actual.add(t.path("catalogPackId").asText())||!packs.add(t.path("packId").asText())||t.path("candidateCount").asInt()<1)throw new IllegalArgumentException("ACTIVATION_SCOPE_DUPLICATE");InactiveRarityPolicy.positive(t.path("totalWeight"));candidates+=t.path("candidateCount").asInt();}
  if(!actual.equals(expected)||candidates!=4139)throw new IllegalArgumentException("ACTIVATION_EXACT_58_REQUIRED");
 }
 List<JsonNode> orderedTargets(){List<JsonNode> targets=new ArrayList<>();scope.path("targets").forEach(targets::add);targets.sort(Comparator.comparing(t->t.path("packId").asText()));return targets;}
 Map<String,Object> lock(boolean exclusive){var catalog=db.one("rarityActivationCatalogLock",obj());if(catalog==null||!scope.path("snapshotId").asText().equals(Objects.toString(catalog.get("snapshot_id"))))throw new IllegalArgumentException("ACTIVATION_CATALOG_STALE");for(var t:orderedTargets())if(db.one(exclusive?"rarityActivationPackLock":"rarityActivationPackReadLock",obj("pack",UUID.fromString(t.path("packId").asText())))==null)throw new IllegalArgumentException("ACTIVATION_PACK_MISSING");return catalog;}
 /** Read only, including draft preparation. The returned bytes must be reviewed and retained unchanged. */
 Manifest dryRun(){validateScope();return db.tx(()->plan(lock(false)).manifest());}
 Plan plan(Map<String,Object> catalog){
  validateScope();List<Planned> plans=new ArrayList<>();List<Map<String,Object>> entries=new ArrayList<>();
  UUID snapshot=UUID.fromString(scope.path("snapshotId").asText());
  for(var target:orderedTargets()){
   UUID pack=UUID.fromString(target.path("packId").asText()),cp=UUID.fromString(target.path("catalogPackId").asText()),old=UUID.fromString(target.path("oldVersionId").asText());
   var current=db.one("rarityActivationCurrent",obj("pack",pack,"catalog",cp));
   if(current==null||!old.equals(current.get("pack_version_id"))||!snapshot.equals(current.get("snapshot_id"))||!"LIVE".equals(current.get("status"))||current.get("published_at")==null||Models.instant(current.get("starts_at")).isAfter(java.time.Instant.now())||(current.get("ends_at")!=null&&!Models.instant(current.get("ends_at")).isAfter(java.time.Instant.now()))||!Set.of("UNIFORM_CARD_WEIGHT_V1","RARITY_GROUP_V1").contains(current.get("policy")))throw new IllegalArgumentException("ACTIVATION_ACTIVE_STALE");
   var source=db.list("rarityActivationSource",obj("snapshot",snapshot,"catalog",cp));
   var draft=InactiveRarityPolicy.prepare(metadata,cp,snapshot,source);var frozen=InactiveRarityPolicy.validate(draft);
   if(source.size()!=target.path("candidateCount").asInt()||!frozen.path("totalWeight").asText().equals(target.path("totalWeight").asText()))throw new IllegalArgumentException("ACTIVATION_CANDIDATES_STALE");
   var pool=db.list("rarityActivationPool",obj("version",old));
   if(pool.size()!=source.size())throw new IllegalArgumentException("ACTIVATION_POOL_INCOMPLETE");
   Map<String,Map<String,Object>> bySource=new HashMap<>();for(var row:source){if(!scope.path("language").asText().equals(row.get("language"))||!"PENDING".equals(row.get("rights_status")))throw new IllegalArgumentException("ACTIVATION_SOURCE_SCOPE_MISMATCH");bySource.put(row.get("id").toString(),row);}
   for(var row:pool){var s=bySource.get(Objects.toString(row.get("source_card_id")));if(s==null||!Objects.equals(s.get("language"),row.get("language"))||!Objects.equals(row.get("asset_id_snapshot"),row.get("reference_asset_id"))||!Objects.equals(row.get("image_url"),row.get("reference_url"))||!Boolean.TRUE.equals(row.get("virtual_reference"))||!Boolean.TRUE.equals(row.get("allowed"))||!"ACTIVE".equals(row.get("status")))throw new IllegalArgumentException("ACTIVATION_ASSET_OR_LANGUAGE_MISMATCH");}
   String sourceHash=InactiveRarityPolicy.digest(InactiveRarityPolicy.canonical(source)),poolHash=InactiveRarityPolicy.digest(InactiveRarityPolicy.canonical(pool)),currentHash=InactiveRarityPolicy.digest(InactiveRarityPolicy.canonical(current));
   var anchor=obj("catalogPackId",cp,"packId",pack,"oldVersionId",old,"sourceSnapshotId",snapshot,"catalogHash",catalog.get("source_hash"),"referenceHash",metadata.referenceHash,"sourceHash",sourceHash,"poolHash",poolHash,"activeHash",currentHash,"sourcePolicyId",draft.policyId(),"sourcePolicyHash",draft.snapshotHash());
   UUID next=stableId("APPLICATION_RARITY_V1:"+InactiveRarityPolicy.digest(InactiveRarityPolicy.canonical(anchor)));
   var binding=ApplicationRarityPolicyService.prepareBinding(next,cp,draft,pool);
   var entry=new LinkedHashMap<String,Object>(anchor);entry.putAll(obj("newVersionId",next,"bindingId",binding.id(),"bindingHash",binding.hash(),"nextVersionNo",current.get("next_version_no"),"candidateCount",source.size(),"totalWeight",frozen.path("totalWeight").asText(),"language",scope.path("language").asText(),"amountKrw",current.get("amount_krw")));
   entries.add(entry);plans.add(new Planned(entry,draft));
  }
  var m=manifest(obj("kind",KIND,"policy","APPLICATION_RARITY_V1","mode",InactiveRarityPolicy.MODE,"scopeHash",InactiveRarityPolicy.digest(InactiveRarityPolicy.canonical(InactiveRarityPolicy.JSON.convertValue(scope,Object.class))),"snapshotId",snapshot,"catalogHash",catalog.get("source_hash"),"referenceHash",metadata.referenceHash,"packCount",58,"candidateCount",4139,"targets",entries));return new Plan(m,List.copyOf(plans));
 }
 Map<String,Object> params(Manifest manifest,Map<String,Object> e){return obj("id",manifest.id(),"catalog",e.get("catalogPackId"),"pack",e.get("packId"),"oldVersion",e.get("oldVersionId"),"newVersion",e.get("newVersionId"),"binding",e.get("bindingId"),"snapshot",e.get("sourceSnapshotId"),"nextVersionNo",e.get("nextVersionNo"));}
 /** One transaction. Existing members, payments, historical openings, and prices are never rewritten. */
 Map<String,Object> apply(Manifest reviewed){validate(reviewed);application.requireEnabled();drafts.enabled();return db.tx(()->{
  var oldAudit=db.one("rarityActivationAudit",obj("id",reviewed.id()));if(oldAudit!=null){replay(reviewed,oldAudit);lockManifestPacks(validate(reviewed));return replay(reviewed,db.one("rarityActivationAudit",obj("id",reviewed.id())));}
  validateScope();var catalog=lock(true);oldAudit=db.one("rarityActivationAudit",obj("id",reviewed.id()));if(oldAudit!=null)return replay(reviewed,oldAudit);
  var current=plan(catalog);if(!current.manifest().equals(reviewed))throw new IllegalArgumentException("ACTIVATION_MANIFEST_STALE");
  for(var planned:current.packs()){
   var e=planned.entry();var p=params(reviewed,e);var d=planned.draft();
   db.write("inactiveRarityPolicyInsert",obj("id",d.policyId(),"hash",d.snapshotHash(),"canonical",d.canonicalJson()));if(!d.equals(drafts.load(d.policyId())))throw new IllegalStateException("PERSISTED_SNAPSHOT_CONFLICT");
   if(db.write("rarityActivationCloneVersion",p)!=1)throw new IllegalStateException("ACTIVATION_CLONE_FAILED");db.write("rarityActivationRewardVersion",p);
   if(db.write("rarityActivationClonePool",p)!=((Number)e.get("candidateCount")).intValue())throw new IllegalStateException("ACTIVATION_POOL_CHANGED");db.write("rarityActivationFixed",p);
   UUID binding=application.bindDraft((UUID)e.get("newVersionId"),(UUID)e.get("catalogPackId"),d.policyId());if(!binding.equals(e.get("bindingId")))throw new IllegalStateException("ACTIVATION_BINDING_CHANGED");
   if(db.write("rarityActivationCas",obj("pack",e.get("packId"),"from",e.get("oldVersionId"),"to",e.get("newVersionId")))!=1||db.write("rarityActivationPublish",p)!=1)throw new IllegalStateException("ACTIVATION_CAS_FAILED");
  }
  db.write("rarityActivationAuditInsert",obj("id",reviewed.id(),"hash",reviewed.hash(),"canonical",reviewed.canonical()));for(var p:current.packs())db.write("rarityActivationItemInsert",params(reviewed,p.entry()));return result(reviewed,"APPLIED");
 });}
 void lockManifestPacks(JsonNode n){List<String> packs=new ArrayList<>();for(var t:n.path("targets"))packs.add(t.path("packId").asText());Collections.sort(packs);for(var p:packs)if(db.one("rarityActivationPackLock",obj("pack",UUID.fromString(p)))==null)throw new IllegalStateException("ACTIVATION_PACK_MISSING");}
 Map<String,Object> replay(Manifest m,Map<String,Object> audit){if(!m.hash().equals(audit.get("manifest_hash"))||!m.canonical().equals(audit.get("canonical_manifest")))throw new IllegalArgumentException("ACTIVATION_AUDIT_MISMATCH");return result(m,audit.get("state").toString());}
 Map<String,Object> result(Manifest m,String state){var result=obj("activationId",m.id(),"manifestHash",m.hash(),"state",state,"packCount",58);result.putAll(db.one("rarityActivationOutstanding",obj("id",m.id())));return result;}
 /** Restore pointers only. Keep the feature ON and drain every old bound opening/outbox before disabling it. */
 Map<String,Object> rollback(Manifest applied){var n=validate(applied);application.requireEnabled();return db.tx(()->{
  var targets=new ArrayList<JsonNode>();n.path("targets").forEach(targets::add);targets.sort(Comparator.comparing(t->t.path("packId").asText()));
  var audit=db.one("rarityActivationAudit",obj("id",applied.id()));if(audit==null)throw new IllegalArgumentException("ACTIVATION_NOT_APPLIED");if(!applied.canonical().equals(audit.get("canonical_manifest"))||!applied.hash().equals(audit.get("manifest_hash")))throw new IllegalArgumentException("ACTIVATION_AUDIT_MISMATCH");
  for(var t:targets)if(db.one("rarityActivationPackLock",obj("pack",UUID.fromString(t.path("packId").asText())))==null)throw new IllegalStateException("ACTIVATION_PACK_MISSING");
  // Re-read after the locks, including for a simultaneous apply or rollback retry.
  audit=db.one("rarityActivationAudit",obj("id",applied.id()));if("ROLLED_BACK".equals(audit.get("state")))return replay(applied,audit);
  for(var t:targets)if(db.write("rarityActivationCas",obj("pack",UUID.fromString(t.path("packId").asText()),"from",UUID.fromString(t.path("newVersionId").asText()),"to",UUID.fromString(t.path("oldVersionId").asText())))!=1)throw new IllegalStateException("ROLLBACK_ACTIVE_STALE");
  if(db.write("rarityActivationMarkRolledBack",obj("id",applied.id()))!=1)throw new IllegalStateException("ROLLBACK_AUDIT_STALE");return result(applied,"ROLLED_BACK");
 });}
 Map<String,Object> drainStatus(Manifest m){validate(m);return db.tx(()->{var audit=db.one("rarityActivationAudit",obj("id",m.id()));if(audit==null)throw new IllegalArgumentException("ACTIVATION_NOT_APPLIED");return replay(m,audit);});}
}