package local.oripa;

import java.util.*;
import java.math.BigDecimal;
import java.security.MessageDigest;
import com.fasterxml.jackson.databind.*;
import org.springframework.stereotype.Component;
import static local.oripa.Api.*;

/** Versioned own artwork and equal pools, independent of external catalog policies. */
@Component
class OriginalRewards {
 final ObjectMapper json=new ObjectMapper();final String hash;
 final Map<UUID,JsonNode> versions=new HashMap<>(),cards=new HashMap<>();
 OriginalRewards()throws Exception{
  byte[] bytes;try(var in=getClass().getResourceAsStream("/original-rewards-v1.json")){if(in==null)throw new IllegalStateException("original manifest missing");bytes=in.readAllBytes();}
  hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
  for(var series:json.readTree(bytes).get("series")){
   for(var card:series.get("cards"))cards.put(UUID.fromString(card.get("id").asText()),card);
   for(var plan:series.get("plans"))versions.put(UUID.fromString(plan.get("versionId").asText()),series);
  }
 }
 void validate(Map<String,Object> version,List<Map<String,Object>> pool){
  UUID id=(UUID)version.get("pack_version_id");var expected=versions.get(id);
  if(expected==null||!hash.equals(version.get("manifest_sha256"))||pool.size()!=50)throw unavailable();
  Set<UUID> ids=new HashSet<>();for(var c:expected.get("cards"))ids.add(UUID.fromString(c.get("id").asText()));
  for(var c:pool){var original=cards.get(c.get("id"));if(!ids.remove(c.get("id"))||original==null||new BigDecimal(c.get("weight").toString()).compareTo(BigDecimal.ONE)!=0||!original.get("assetId").asText().equals(c.get("asset_id_snapshot").toString())||!original.get("render").equals(tree(c.get("original_render"))))throw unavailable();}
  if(!ids.isEmpty())throw unavailable();
 }
 JsonNode tree(Object value){try{return json.readTree(String.valueOf(value));}catch(Exception ex){throw new IllegalStateException("invalid frozen original artwork",ex);}}
 Map<String,Object> art(Object value){return json.convertValue(tree(value),Map.class);}
 static Fault unavailable(){return fault(422,"PACK_UNAVAILABLE","이 팩의 카드 구성을 확인하고 있어요.","BACK_TO_PACK");}
}
