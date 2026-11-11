package local.oripa;

import com.fasterxml.jackson.databind.*;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.random.RandomGenerator;
import static local.oripa.Api.obj;

/** Isolated, inactive proposals and simulation evidence. Never used by the live draw worker. */
final class InactiveRarityPolicy {
 static final String MODE="PER_CARD_RARITY_RATIO_2_V1", ALGORITHM="UNBIASED_INTEGER_INTERVAL_V1";
 static final ObjectMapper JSON=new ObjectMapper().configure(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS,true);
 record Snapshot(UUID policyId,String snapshotHash,String canonicalJson) {}
 record Evidence(UUID simulationId,String evidenceHash,String canonicalJson) {}
 static String canonical(Object value){try{return JSON.writeValueAsString(value);}catch(Exception e){throw new IllegalArgumentException("policy serialization",e);}}
 static String digest(String value){return PackRarityMetadata.hash(value.getBytes(StandardCharsets.UTF_8));}
 static UUID policyId(String hash){return UUID.nameUUIDFromBytes((MODE+":"+hash).getBytes(StandardCharsets.UTF_8));}
 static JsonNode parse(String value){try{return JSON.readTree(value);}catch(Exception e){throw new IllegalArgumentException("policy JSON",e);}}
 static Map<String,Object> blocked(String reason){return obj("eligible",false,"status","BLOCKED","provisional",true,"mode",MODE,"policyVersion",1,"ratio",2,"reason",reason);}
 static Snapshot prepare(PackRarityMetadata metadata,Object packId,Object snapshotId,List<Map<String,Object>> cards){
  var taxonomy=metadata.pack(packId,snapshotId,cards);var preview=(Map<?,?>)taxonomy.get("rarityProbabilityPreview");
  if(!Boolean.TRUE.equals(preview.get("eligible")))throw new IllegalArgumentException("INCOMPLETE_PACK_RARITY_REFERENCE");
  String prefix="";for(var rule:metadata.reference.path("packRules"))if(rule.path("catalogPackId").asText().equals(packId.toString()))prefix=rule.path("numberPrefix").asText();if(prefix.isBlank())throw new IllegalArgumentException("PACK_PREFIX_UNAVAILABLE");
  var tax=(Map<?,?>)taxonomy.get("rarityTaxonomy");var levels=(List<?>)tax.get("levels");Map<String,Integer> ranks=new HashMap<>();List<Map<String,Object>> frozenLevels=new ArrayList<>();
  for(var entry:levels){var level=(Map<?,?>)entry;String label=level.get("label").toString();int rank=((Number)level.get("rank")).intValue();ranks.put(label,rank);frozenLevels.add(obj("label",label,"rank",rank,"cardCount",level.get("cardCount")));}
  Set<String> seen=new HashSet<>();List<Map<String,Object>> candidates=new ArrayList<>();BigInteger total=BigInteger.ZERO;
  for(var card:cards){String sourceId=PackRarityMetadata.field(card,"source_card_id","id");UUID.fromString(sourceId);if(!seen.add(sourceId))throw new IllegalArgumentException("DUPLICATE_SOURCE_CARD");
   if(!Objects.toString(snapshotId,"").equals(PackRarityMetadata.field(card,"source_snapshot_id","snapshot_id")))throw new IllegalArgumentException("SOURCE_SNAPSHOT_MISMATCH");
   String name=Objects.toString(card.get("name"),""),number=Objects.toString(card.get("card_number"),""),image=CatalogController.imageUrl(card.get("image_url"));
   if(name.isBlank()||!number.startsWith(prefix+" ")||image==null||!(card.get("original_rarity") instanceof String))throw new IllegalArgumentException("INCOMPLETE_SOURCE_IDENTITY");
   var resolution=metadata.resolve(card);String label=resolution.get("resolvedRarity").toString();Integer rank=ranks.get(label);if(rank==null)throw new IllegalArgumentException("UNRANKED_SOURCE_CARD");
   BigInteger weight=BigInteger.ONE.shiftLeft(levels.size()-1-rank);total=total.add(weight);
   candidates.add(obj("sourceCardId",sourceId,"catalogCardId",sourceId,"sourceName",name,"sourceCardNumber",number,"sourceImageUrl",image,"sourceRarityRaw",card.get("original_rarity"),"rarity",label,"rank",rank,"weight",weight.toString()));
  }
  candidates.sort(Comparator.comparing(c->c.get("sourceCardId").toString()));
  var snapshot=obj("mode",MODE,"policyVersion",1,"status","INACTIVE","provisional",true,"purpose","DRAFT_SIMULATION_ONLY","candidatePoolKind","CATALOG_SOURCE_ONLY","applicationPoolBound",false,"ratio",2,"catalogPackId",packId.toString(),"sourceSnapshotId",snapshotId.toString(),"referenceVersion",metadata.reference.path("version").asText(),"referenceHash",metadata.referenceHash,"referenceStatus",tax.get("referenceStatus"),"sourceUrls",tax.get("sourceUrls"),"referenceScope",tax.get("referenceScope"),"referenceCaveat",tax.get("referenceCaveat"),"sourcePage",tax.get("sourcePage"),"candidateCount",candidates.size(),"levelCount",levels.size(),"levels",frozenLevels,"candidates",candidates,"totalWeight",total.toString(),"sampler",ALGORITHM);
  String value=canonical(snapshot),hash=digest(value);Snapshot result=new Snapshot(policyId(hash),hash,value);validate(result);return result;
 }
 static Map<String,Object> summary(Snapshot snapshot){JsonNode s=validate(snapshot);return obj("eligible",true,"candidatePoolKind","CATALOG_SOURCE_ONLY","applicationPoolBound",false,"status","INACTIVE","provisional",true,"mode",MODE,"policyVersion",1,"policyId",snapshot.policyId(),"snapshotHash",snapshot.snapshotHash(),"referenceVersion",s.path("referenceVersion").asText(),"referenceHash",s.path("referenceHash").asText(),"sourceSnapshotId",s.path("sourceSnapshotId").asText(),"candidateCount",s.path("candidateCount").asInt(),"levelCount",s.path("levelCount").asInt(),"ratio",2,"totalWeight",s.path("totalWeight").asText());}
 static Map<String,Object> summary(PackRarityMetadata metadata,Object packId,Object snapshotId,List<Map<String,Object>> cards){try{return summary(prepare(metadata,packId,snapshotId,cards));}catch(IllegalArgumentException e){return blocked(e.getMessage());}}
 static BigInteger positive(JsonNode n){String value=n.asText();if(!value.matches("[1-9][0-9]*"))throw new IllegalArgumentException("INVALID_INTEGER_WEIGHT");return new BigInteger(value);}
 static JsonNode validate(Snapshot snapshot){
  if(snapshot==null||!digest(snapshot.canonicalJson()).equals(snapshot.snapshotHash())||!policyId(snapshot.snapshotHash()).equals(snapshot.policyId()))throw new IllegalArgumentException("SNAPSHOT_HASH_MISMATCH");
  JsonNode s=parse(snapshot.canonicalJson());
  if(!s.isObject()||!canonical(JSON.convertValue(s,Object.class)).equals(snapshot.canonicalJson()))throw new IllegalArgumentException("NON_CANONICAL_SNAPSHOT");
  for(String key:List.of("mode","status","purpose","candidatePoolKind","sourceSnapshotId","catalogPackId","referenceVersion","referenceHash","referenceStatus","sampler","totalWeight"))if(!s.path(key).isTextual()||s.path(key).asText().isBlank())throw new IllegalArgumentException("INVALID_HEADER_TYPE");
  for(String key:List.of("policyVersion","ratio","candidateCount","levelCount"))if(!s.path(key).isIntegralNumber()||!s.path(key).canConvertToInt())throw new IllegalArgumentException("INVALID_COUNT_TYPE");
  if(!s.path("provisional").isBoolean()||!s.path("applicationPoolBound").isBoolean()||!s.path("levels").isArray()||!s.path("candidates").isArray())throw new IllegalArgumentException("INVALID_HEADER_TYPE");
  for(var level:s.path("levels")){if(!level.isObject()||!level.path("label").isTextual()||!level.path("rank").isIntegralNumber()||!level.path("rank").canConvertToInt()||!level.path("cardCount").isIntegralNumber()||!level.path("cardCount").canConvertToInt())throw new IllegalArgumentException("INVALID_LEVEL_TYPE");}
  for(var card:s.path("candidates")){if(!card.isObject()||!card.path("rank").isIntegralNumber()||!card.path("rank").canConvertToInt())throw new IllegalArgumentException("INVALID_CANDIDATE_TYPE");for(String key:List.of("sourceCardId","catalogCardId","sourceName","sourceCardNumber","sourceImageUrl","sourceRarityRaw","rarity","weight"))if(!card.path(key).isTextual())throw new IllegalArgumentException("INVALID_CANDIDATE_TYPE");}

  if(!MODE.equals(s.path("mode").asText())||s.path("policyVersion").asInt()!=1||!"INACTIVE".equals(s.path("status").asText())||!s.path("provisional").asBoolean()||!"DRAFT_SIMULATION_ONLY".equals(s.path("purpose").asText())||!"CATALOG_SOURCE_ONLY".equals(s.path("candidatePoolKind").asText())||!s.path("applicationPoolBound").isBoolean()||s.path("applicationPoolBound").asBoolean()||s.path("ratio").asInt()!=2||!ALGORITHM.equals(s.path("sampler").asText())||!"PRIMARY_SOURCE".equals(s.path("referenceStatus").asText())||!"PACK_RARITY_REFERENCE_V1".equals(s.path("referenceVersion").asText())||!s.path("referenceHash").asText().matches("[a-f0-9]{64}"))throw new IllegalArgumentException("INVALID_INACTIVE_POLICY_HEADER");
  UUID.fromString(s.path("sourceSnapshotId").asText());UUID.fromString(s.path("catalogPackId").asText());
  int count=s.path("candidateCount").asInt(),levelCount=s.path("levelCount").asInt();if(count<1||levelCount<1||levelCount>1024||s.path("candidates").size()!=count||s.path("levels").size()!=levelCount)throw new IllegalArgumentException("INCOMPLETE_SNAPSHOT");
  Map<String,Integer> ranks=new HashMap<>();int[] counts=new int[levelCount];for(int i=0;i<levelCount;i++){var level=s.path("levels").get(i);String label=level.path("label").asText();if(label.isBlank()||ranks.put(label,i)!=null||level.path("rank").asInt(-1)!=i||level.path("cardCount").asInt()<1)throw new IllegalArgumentException("INVALID_FROZEN_LEVELS");}
  BigInteger total=BigInteger.ZERO;String previous="";for(var card:s.path("candidates")){String id=card.path("sourceCardId").asText();UUID.fromString(id);if(!id.equals(card.path("catalogCardId").asText()))throw new IllegalArgumentException("CATALOG_POOL_ID_MISMATCH");if(id.compareTo(previous)<=0)throw new IllegalArgumentException("UNSORTED_OR_DUPLICATE_CANDIDATE");previous=id;
   Integer rank=ranks.get(card.path("rarity").asText());if(rank==null||rank!=card.path("rank").asInt(-1)||card.path("sourceName").asText().isBlank()||card.path("sourceCardNumber").asText().isBlank()||CatalogController.imageUrl(card.path("sourceImageUrl").asText())==null||!card.path("sourceRarityRaw").isTextual())throw new IllegalArgumentException("INVALID_FROZEN_CANDIDATE");
   BigInteger weight=positive(card.path("weight"));if(!weight.equals(BigInteger.ONE.shiftLeft(levelCount-1-rank)))throw new IllegalArgumentException("NON_MONOTONIC_WEIGHT");total=total.add(weight);counts[rank]++;
  }
  for(int i=0;i<levelCount;i++)if(counts[i]!=s.path("levels").get(i).path("cardCount").asInt())throw new IllegalArgumentException("LEVEL_COUNT_MISMATCH");
  if(!total.equals(positive(s.path("totalWeight"))))throw new IllegalArgumentException("DENOMINATOR_MISMATCH");return s;
 }
 record Candidate(String sourceCardId,String rarity,int rank,BigInteger weight) {}
 /** Validates once. Immutable cumulative intervals support repeated simulation without rehashing. */
 static final class Sampler {
  private final List<Candidate> candidates;private final List<BigInteger> ends;final BigInteger total;
  Sampler(Snapshot snapshot){var s=validate(snapshot);List<Candidate> cs=new ArrayList<>();List<BigInteger> es=new ArrayList<>();BigInteger end=BigInteger.ZERO;for(var c:s.path("candidates")){BigInteger weight=positive(c.path("weight"));cs.add(new Candidate(c.path("sourceCardId").asText(),c.path("rarity").asText(),c.path("rank").asInt(),weight));end=end.add(weight);es.add(end);}candidates=List.copyOf(cs);ends=List.copyOf(es);total=end;}
  Candidate choose(RandomGenerator random){return at(ticket(total,random));}
  Candidate at(BigInteger ticket){if(ticket.signum()<0||ticket.compareTo(total)>=0)throw new IllegalArgumentException("TICKET_OUT_OF_RANGE");int lo=0,hi=ends.size()-1;while(lo<hi){int mid=(lo+hi)>>>1;if(ticket.compareTo(ends.get(mid))<0)hi=mid;else lo=mid+1;}return candidates.get(lo);}
 }
 /** Rejection sampling, not modulo; every ticket in [0,bound) has equal probability. */
 static BigInteger ticket(BigInteger bound,RandomGenerator random){if(bound.signum()<=0)throw new IllegalArgumentException("bound");int bits=bound.subtract(BigInteger.ONE).bitLength();if(bits==0)return BigInteger.ZERO;byte[] bytes=new byte[(bits+7)/8];BigInteger value;do{random.nextBytes(bytes);bytes[0]&=(byte)(0xff >>> (bytes.length*8-bits));value=new BigInteger(1,bytes);}while(value.compareTo(bound)>=0);return value;}
 static JsonNode selected(JsonNode snapshot,BigInteger ticket){BigInteger total=positive(snapshot.path("totalWeight"));if(ticket.signum()<0||ticket.compareTo(total)>=0)throw new IllegalArgumentException("TICKET_OUT_OF_RANGE");BigInteger end=BigInteger.ZERO;for(var candidate:snapshot.path("candidates")){end=end.add(positive(candidate.path("weight")));if(ticket.compareTo(end)<0)return candidate;}throw new IllegalArgumentException("INVALID_INTERVALS");}
 static Evidence simulate(Snapshot snapshot,RandomGenerator random){JsonNode s=validate(snapshot);return evidence(snapshot,UUID.randomUUID(),ticket(positive(s.path("totalWeight")),random));}
 static Evidence evidence(Snapshot snapshot,UUID simulationId,BigInteger ticket){JsonNode s=validate(snapshot),card=selected(s,ticket);String value=canonical(obj("simulationId",simulationId,"policyId",snapshot.policyId(),"snapshotHash",snapshot.snapshotHash(),"purpose","SIMULATION_ONLY","status","INACTIVE","provisional",true,"algorithm",ALGORITHM,"ticket",ticket.toString(),"sourceCardId",card.path("sourceCardId").asText(),"rarity",card.path("rarity").asText(),"rank",card.path("rank").asInt(),"numerator",card.path("weight").asText(),"denominator",s.path("totalWeight").asText()));return new Evidence(simulationId,digest(value),value);}
 static boolean verify(Snapshot snapshot,Evidence evidence){try{validate(snapshot);if(!digest(evidence.canonicalJson()).equals(evidence.evidenceHash()))return false;JsonNode data=parse(evidence.canonicalJson());if(!data.path("ticket").asText().matches("0|[1-9][0-9]*"))return false;return evidence(snapshot,evidence.simulationId(),new BigInteger(data.path("ticket").asText())).equals(evidence);}catch(RuntimeException e){return false;}}
 private InactiveRarityPolicy(){}
}
