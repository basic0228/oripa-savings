package local.oripa;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.*;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;
import static local.oripa.Api.*;

/** Explicitly published, read-only imported reference data. Never creates a financial pack or card grant. */
@RestController
@RequestMapping("/api/v1/catalog")
class CatalogController {
 final SqlSessionTemplate sql; final ObjectMapper json; final RuntimePolicy policy; final boolean enabled;
 CatalogController(SqlSessionTemplate sql,ObjectMapper json,RuntimePolicy policy,@Value("${oripa.catalog-enabled:true}") boolean enabled){this.sql=sql;this.json=json;this.policy=policy;this.enabled=enabled;}
 UUID snapshot(){if(!enabled||(policy.publicMode&&!policy.catalogPublished))throw missing();Map<String,Object> row=sql.selectOne("Catalog.snapshot");return row==null?null:(UUID)row.get("snapshot_id");}
 static Api.Fault missingPack(){return fault(404,"RESOURCE_NOT_FOUND","해당 팩을 찾지 못했어요.","BACK_TO_LIST");}
 static Api.Fault missing(){return fault(404,"RESOURCE_NOT_FOUND","해당 카드를 찾지 못했어요.","BACK_TO_LIST");}
 Map<String,Object> parameters(UUID s,String q,String rarity,String language,UUID pack){
  for(String v:List.of(q==null?"":q,rarity==null?"":rarity,language==null?"":language))if(v.length()>80||v.chars().anyMatch(Character::isISOControl))throw new IllegalArgumentException();
  Map<String,Object> p=new HashMap<>();p.put("snapshot",s);p.put("q",q);p.put("rarity",rarity);p.put("language",language);p.put("pack",pack);return p;
 }
 long after(String cursor,UUID s){if(cursor==null)return 0;try{if(cursor.length()>120)throw new IllegalArgumentException();String[] v=new String(Base64.getUrlDecoder().decode(cursor),StandardCharsets.UTF_8).split(":");if(v.length!=2)throw new IllegalArgumentException();UUID old=UUID.fromString(v[0]);long id=Long.parseLong(v[1]);if(id<0)throw new IllegalArgumentException();if(!old.equals(s))throw fault(409,"CATALOG_CHANGED","도감이 새로 바뀌었어요. 처음부터 다시 둘러봐 주세요.","BACK_TO_LIST");return id;}catch(Api.Fault e){throw e;}catch(Exception e){throw new IllegalArgumentException("cursor");}}
 String cursor(UUID s,Object id){return Base64.getUrlEncoder().withoutPadding().encodeToString((s+":"+id).getBytes(StandardCharsets.UTF_8));}
 Map<String,Object> payload(Map<String,Object> r){try{return json.readValue(r.get("payload").toString(),new TypeReference<Map<String,Object>>(){});}catch(Exception e){throw new IllegalStateException("catalog payload");}}
 static String imageUrl(Object value){
  if(!(value instanceof String v)||v.isBlank())return null;
  try{URI u=URI.create(v);if(!Set.of("http","https").contains(u.getScheme())||u.getUserInfo()!=null||u.getPort()!=-1||!Set.of("cards.image.pokemonkorea.co.kr","data1.pokemonkorea.co.kr","pokemonkorea.co.kr","www.pokemonkorea.co.kr").contains(u.getHost()))return null;
   // Browser loads directly without query parameters. UI removes referrer. Never proxy URLs.
   return new URI("https",null,u.getHost(),-1,u.getPath(),null,null).toASCIIString();
  }catch(Exception e){return null;}
 }
 Map<String,Object> card(Map<String,Object> r){Map<String,Object>d=payload(r);String rarity=Objects.toString(r.get("original_rarity"),"");return obj("id",r.get("id"),"name",r.get("name"),"sourceRecordId",r.get("source_record_id"),"sourceProvider",r.get("source_provider"),"sourceId",r.get("source_external_id"),"cardNumber",r.get("card_number"),"language",r.get("language"),"originalRarity",rarity,"rarity",rarity.isBlank()?"미분류":rarity,"imageUrl",imageUrl(d.get("imageUrl")),"rightsStatus","PENDING","previewOnly",true);}
 Map<String,Object> pack(Map<String,Object> r){Map<String,Object>d=payload(r);return obj("id",r.get("id"),"name",r.get("name"),"sourceRecordId",r.get("source_record_id"),"seriesName",r.get("series_name"),"boxName",r.get("box_name"),"cardCount",r.get("card_count"),"cardsPerPack",d.get("cardsPerPack"),"rewardPackId",r.get("reward_pack_id"),"amountKrw",r.get("reward_amount"),"imageUrl",imageUrl(d.get("imageUrl")),"previewOnly",true);}
 @GetMapping("/cards") Map<String,Object> cards(@RequestParam(defaultValue="24")int limit,@RequestParam(required=false)String cursor,@RequestParam(required=false)String q,@RequestParam(required=false)String rarity,@RequestParam(required=false)String language,@RequestParam(required=false)UUID packId){return browse(false,limit,cursor,q,rarity,language,packId);}
 @GetMapping("/packs") Map<String,Object> packs(@RequestParam(defaultValue="24")int limit,@RequestParam(required=false)String cursor,@RequestParam(required=false)String q){return browse(true,limit,cursor,q,null,null,null);}
 Map<String,Object> browse(boolean packs,int limit,String token,String q,String rarity,String language,UUID packId){Controller.bounds(limit);UUID s=snapshot();Map<String,Object> p=parameters(s,q,rarity,language,packId);p.put("after",after(token,s));p.put("limit",limit+1);if(packId!=null&&!policy.importedPacksEnabled)throw missingPack();if(packs?!policy.importedPacksEnabled:!policy.importedCardsEnabled)return ok(obj("items",List.of(),"total",0,"snapshotId",s));if(s==null)return ok(obj("items",List.of(),"total",0));if(packId!=null&&sql.selectOne("Catalog.pack",obj("snapshot",s,"id",packId))==null)throw missing();List<Map<String,Object>> rows=sql.selectList(packs?"Catalog.packs":"Catalog.cards",p);List<Map<String,Object>> items=rows.stream().limit(limit).map(packs?this::pack:this::card).toList();Number count=sql.selectOne(packs?"Catalog.packCount":"Catalog.cardCount",p);return ok(obj("items",items,"total",count,"snapshotId",s,"nextCursor",rows.size()>limit?cursor(s,rows.get(limit-1).get("source_record_id")):null));}
 @GetMapping("/cards/{id}") Map<String,Object> card(@PathVariable UUID id){UUID s=snapshot();if(!policy.importedCardsEnabled)throw missing();Map<String,Object> row=sql.selectOne("Catalog.card",obj("snapshot",s,"id",id));if(row==null)throw missing();return ok(card(row));}
 @GetMapping("/packs/{id}") Map<String,Object> pack(@PathVariable UUID id){UUID s=snapshot();if(!policy.importedPacksEnabled)throw missingPack();Map<String,Object> row=sql.selectOne("Catalog.pack",obj("snapshot",s,"id",id));if(row==null)throw missing();return ok(pack(row));}
 @GetMapping("/preview-pool") Map<String,Object> pool(){UUID s=snapshot();if(!policy.importedCardsEnabled)return ok(obj("ids",List.of(),"snapshotId",s,"originalsOnly",true,"selection","CLIENT_UNIFORM_PREVIEW_ONLY","saved",false));List<Map<String,Object>> rows=s==null?List.of():sql.selectList("Catalog.pool",obj("snapshot",s));return ok(obj("ids",rows.stream().map(r->r.get("id")).toList(),"snapshotId",s,"selection","CLIENT_UNIFORM_PREVIEW_ONLY","saved",false));}
 @GetMapping("/filters") Map<String,Object> filters(){UUID s=snapshot();List<Map<String,Object>>rows=s==null||!policy.importedCardsEnabled?List.of():sql.selectList("Catalog.filters",obj("snapshot",s));return ok(obj("rarities",rows.stream().map(r->r.get("rarity")).distinct().toList(),"languages",rows.stream().map(r->r.get("language")).filter(Objects::nonNull).distinct().toList()));}
}
