package local.oripa;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static local.oripa.Api.obj;
class InactiveRarityPolicyTest {
 static List<JsonNode> audited()throws Exception{try(var in=InactiveRarityPolicyTest.class.getResourceAsStream("/rarity/primary58-candidate-counts.jsonl")){byte[] bytes=in.readAllBytes();assertEquals("39a3a177a037860f08b9b05bd49bbfc9957005b6d3462a22e9652679e92d0416",PackRarityMetadata.hash(bytes));return new String(bytes,StandardCharsets.UTF_8).lines().map(InactiveRarityPolicy::parse).toList();}}
 static List<Map<String,Object>> cards(JsonNode audit){List<Map<String,Object>> rows=new ArrayList<>();audit.get(2).fields().forEachRemaining(e->{for(int i=0;i<e.getValue().asInt();i++){String key=audit.get(1).asText()+":"+e.getKey()+":"+i;rows.add(obj("id",UUID.nameUUIDFromBytes(key.getBytes(StandardCharsets.UTF_8)),"snapshot_id",UUID.fromString(PackRarityMetadata.INSTANCE.reference.path("sourceSnapshotId").asText()),"name","Synthetic aggregate fixture "+key,"card_number",audit.get(1).asText()+" "+String.format("%03d",i+1)+"/999","image_url","https://cards.image.pokemonkorea.co.kr/fixture/"+i+".png","original_rarity",e.getKey()));}});return rows;}
 static InactiveRarityPolicy.Snapshot snapshot(JsonNode row){return InactiveRarityPolicy.prepare(PackRarityMetadata.INSTANCE,row.get(0).asText(),PackRarityMetadata.INSTANCE.reference.path("sourceSnapshotId").asText(),cards(row));}
 @Test void audited58HaveExactCountDenominatorAndStrictPerCardMonotonicity()throws Exception{
  int total=0;Set<String> eligible=new HashSet<>();for(var row:audited()){var snap=snapshot(row);var data=InactiveRarityPolicy.validate(snap);eligible.add(row.get(0).asText());assertEquals(row.get(3).asInt(),data.path("candidateCount").asInt());assertEquals(row.get(4).asText(),data.path("totalWeight").asText());assertEquals(PackRarityMetadata.INSTANCE.referenceHash,data.path("referenceHash").asText());total+=row.get(3).asInt();
   Map<Integer,BigInteger> weights=new TreeMap<>();BigInteger sum=BigInteger.ZERO;for(var card:data.path("candidates")){BigInteger w=new BigInteger(card.path("weight").asText());weights.put(card.path("rank").asInt(),w);sum=sum.add(w);}assertEquals(sum.toString(),data.path("totalWeight").asText());BigInteger last=null;for(var w:weights.values()){if(last!=null)assertEquals(last,w.multiply(BigInteger.TWO));last=w;}
   var shuffled=cards(row);Collections.reverse(shuffled);assertEquals(snap,InactiveRarityPolicy.prepare(PackRarityMetadata.INSTANCE,row.get(0).asText(),data.path("sourceSnapshotId").asText(),shuffled));
  }assertEquals(58,eligible.size());assertEquals(4139,total);int blocked=0;for(var rule:PackRarityMetadata.INSTANCE.reference.path("packRules"))if(!eligible.contains(rule.path("catalogPackId").asText())){var sample=cards(audited().get(0));assertThrows(IllegalArgumentException.class,()->InactiveRarityPolicy.prepare(PackRarityMetadata.INSTANCE,rule.path("catalogPackId").asText(),PackRarityMetadata.INSTANCE.reference.path("sourceSnapshotId").asText(),sample));blocked++;}assertEquals(63,blocked);
 }
 @Test void sourceEligibilityRejectsDuplicatesIncompleteAndMixedSnapshots()throws Exception{
  var row=audited().get(0);var cards=cards(row);cards.add(cards.get(0));assertThrows(IllegalArgumentException.class,()->InactiveRarityPolicy.prepare(PackRarityMetadata.INSTANCE,row.get(0).asText(),PackRarityMetadata.INSTANCE.reference.path("sourceSnapshotId").asText(),cards));
  for(var change:Map.of("snapshot_id",UUID.randomUUID(),"original_rarity","UNKNOWN","image_url","https://evil.invalid/a","card_number","WRONG 001/001","name","").entrySet()){var altered=cards(row);altered.get(0).put(change.getKey(),change.getValue());assertThrows(IllegalArgumentException.class,()->InactiveRarityPolicy.prepare(PackRarityMetadata.INSTANCE,row.get(0).asText(),PackRarityMetadata.INSTANCE.reference.path("sourceSnapshotId").asText(),altered));}
 }
 @Test void exactIntervalsRejectionSamplerAndLargeBounds()throws Exception{
  var snap=snapshot(audited().get(0));var data=InactiveRarityPolicy.validate(snap);var sampler=new InactiveRarityPolicy.Sampler(snap);BigInteger start=BigInteger.ZERO;for(var card:data.path("candidates")){BigInteger weight=new BigInteger(card.path("weight").asText());assertEquals(card.path("sourceCardId").asText(),sampler.at(start).sourceCardId());assertEquals(card.path("sourceCardId").asText(),sampler.at(start.add(weight).subtract(BigInteger.ONE)).sourceCardId());start=start.add(weight);}assertThrows(IllegalArgumentException.class,()->sampler.at(BigInteger.valueOf(-1)));assertThrows(IllegalArgumentException.class,()->sampler.at(sampler.total));
  Random rejection=new Random(){int calls;@Override public void nextBytes(byte[] bytes){Arrays.fill(bytes,(byte)(calls++==0?255:3));}};assertEquals(BigInteger.valueOf(3),InactiveRarityPolicy.ticket(BigInteger.valueOf(5),rejection));assertEquals(BigInteger.ZERO,InactiveRarityPolicy.ticket(BigInteger.ONE,rejection));
  BigInteger huge=BigInteger.ONE.shiftLeft(300).add(BigInteger.valueOf(7));Random rng=new Random(42);for(int i=0;i<100;i++){BigInteger ticket=InactiveRarityPolicy.ticket(huge,rng);assertTrue(ticket.signum()>=0&&ticket.compareTo(huge)<0);}
 }
 @Test void replayRejectsModifiedSnapshotTicketCardOrHashAndUsesFrozenData()throws Exception{
  var snap=snapshot(audited().get(0));var evidence=InactiveRarityPolicy.evidence(snap,UUID.randomUUID(),BigInteger.ZERO);assertTrue(InactiveRarityPolicy.verify(snap,evidence));
  for(String key:List.of("ticket","sourceCardId","snapshotHash","numerator","denominator","simulationId")){ObjectNode changed=(ObjectNode)InactiveRarityPolicy.parse(evidence.canonicalJson());changed.put(key,"changed");assertFalse(InactiveRarityPolicy.verify(snap,new InactiveRarityPolicy.Evidence(evidence.simulationId(),evidence.evidenceHash(),changed.toString())));}
  assertFalse(InactiveRarityPolicy.verify(new InactiveRarityPolicy.Snapshot(snap.policyId(),snap.snapshotHash(),snap.canonicalJson()+" "),evidence));
  ObjectNode changed=(ObjectNode)InactiveRarityPolicy.parse(snap.canonicalJson());changed.put("referenceHash","0".repeat(64));String content=InactiveRarityPolicy.canonical(InactiveRarityPolicy.JSON.convertValue(changed,Object.class)),hash=InactiveRarityPolicy.digest(content);var different=new InactiveRarityPolicy.Snapshot(InactiveRarityPolicy.policyId(hash),hash,content);InactiveRarityPolicy.validate(different);assertFalse(InactiveRarityPolicy.verify(different,evidence));assertTrue(InactiveRarityPolicy.verify(snap,evidence));
 }
 @Test void seededSimulationSanityUsesCompiledIntervalsNotAnRngSecurityAudit()throws Exception{
  for(var row:audited()){var snap=snapshot(row);var data=InactiveRarityPolicy.validate(snap);var sampler=new InactiveRarityPolicy.Sampler(snap);int draws=Math.max(100000,sampler.total.intValueExact()*100);Map<String,Integer> seen=new HashMap<>();Random random=new Random(row.get(0).asText().hashCode());for(int i=0;i<draws;i++)seen.merge(sampler.choose(random).sourceCardId(),1,Integer::sum);
   for(var card:data.path("candidates")){double p=new BigInteger(card.path("weight").asText()).doubleValue()/sampler.total.doubleValue();double expected=draws*p,sd=Math.sqrt(draws*p*(1-p));assertTrue(expected>=100);assertTrue(Math.abs(seen.getOrDefault(card.path("sourceCardId").asText(),0)-expected)<8*sd+10,row.get(1).asText());}
  }
 }
 static InactiveRarityPolicy.Snapshot rehash(JsonNode node){String value=InactiveRarityPolicy.canonical(InactiveRarityPolicy.JSON.convertValue(node,Object.class));String hash=InactiveRarityPolicy.digest(value);return new InactiveRarityPolicy.Snapshot(InactiveRarityPolicy.policyId(hash),hash,value);}
 @Test void rehashedMalformedScalarTypesAndMissingHeadersStillReject()throws Exception {
  var good=snapshot(audited().get(0));for(String key:List.of("policyVersion","ratio","candidateCount","levelCount")){var node=(ObjectNode)InactiveRarityPolicy.parse(good.canonicalJson());node.put(key,node.path(key).asDouble()+0.5);assertThrows(IllegalArgumentException.class,()->InactiveRarityPolicy.validate(rehash(node)));}
  for(String key:List.of("referenceVersion","status","candidatePoolKind","sourceSnapshotId","catalogPackId","referenceHash","candidateCount")){var node=(ObjectNode)InactiveRarityPolicy.parse(good.canonicalJson());node.remove(key);assertThrows(IllegalArgumentException.class,()->InactiveRarityPolicy.validate(rehash(node)));}
  var node=(ObjectNode)InactiveRarityPolicy.parse(good.canonicalJson());node.put("provisional","true");assertThrows(IllegalArgumentException.class,()->InactiveRarityPolicy.validate(rehash(node)));
  var rank=(ObjectNode)InactiveRarityPolicy.parse(good.canonicalJson());((ObjectNode)rank.path("candidates").get(0)).put("rank",0.2);assertThrows(IllegalArgumentException.class,()->InactiveRarityPolicy.validate(rehash(rank)));
 }

 @Test void genericManyLevelSnapshotExceedsLegacyIntegerTotalsWithoutOverflow()throws Exception {
  var root=(ObjectNode)PackRarityMetadata.INSTANCE.reference.deepCopy();var rule=(ObjectNode)root.path("packRules").get(0);rule.put("referenceStatus","PRIMARY_SOURCE");var labels=rule.putArray("orderedLabels");rule.putArray("unplacedLabels");for(int i=0;i<70;i++)labels.add("L"+i);
  var metadata=new PackRarityMetadata(root);List<Map<String,Object>> rows=new ArrayList<>();for(int i=0;i<70;i++)rows.add(obj("id",UUID.nameUUIDFromBytes(("level"+i).getBytes(StandardCharsets.UTF_8)),"snapshot_id",root.path("sourceSnapshotId").asText(),"name","Synthetic wide level "+i,"card_number",rule.path("numberPrefix").asText()+" 001/999","image_url","https://cards.image.pokemonkorea.co.kr/fixture.png","original_rarity","L"+i));
  var frozen=InactiveRarityPolicy.prepare(metadata,rule.path("catalogPackId").asText(),root.path("sourceSnapshotId").asText(),rows);assertEquals(BigInteger.ONE.shiftLeft(70).subtract(BigInteger.ONE).toString(),InactiveRarityPolicy.validate(frozen).path("totalWeight").asText());
 }

}
