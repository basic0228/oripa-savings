package local.oripa;

import java.util.*;
import java.time.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import org.springframework.stereotype.Service;
import static local.oripa.Api.*;

@Service
class LedgerService {
  final ApplicationRarityPolicyService applicationRarity;final Db db;final CollectionUpgradeService upgrades;final OriginalRewards originals;final DailyRewardQuota rewardQuota;final boolean importedPacksEnabled;
  LedgerService(Db db,CollectionUpgradeService upgrades,OriginalRewards originals,DailyRewardQuota rewardQuota){this(db,upgrades,originals,rewardQuota,null);}
  LedgerService(Db db,CollectionUpgradeService upgrades,OriginalRewards originals,DailyRewardQuota rewardQuota,ApplicationRarityPolicyService applicationRarity){this(db,upgrades,originals,rewardQuota,applicationRarity,true);}
  @org.springframework.beans.factory.annotation.Autowired LedgerService(Db db,CollectionUpgradeService upgrades,OriginalRewards originals,DailyRewardQuota rewardQuota,ApplicationRarityPolicyService applicationRarity,RuntimePolicy policy){this(db,upgrades,originals,rewardQuota,applicationRarity,policy.importedPacksEnabled);}
  LedgerService(Db db,CollectionUpgradeService upgrades,OriginalRewards originals,DailyRewardQuota rewardQuota,ApplicationRarityPolicyService applicationRarity,boolean importedPacksEnabled){this.db=db;this.upgrades=upgrades;this.originals=originals;this.rewardQuota=rewardQuota;this.applicationRarity=applicationRarity;this.importedPacksEnabled=importedPacksEnabled;}
  Map<String,Object> params(Object... values){return obj(values);}
  // Check provenance, not names or amounts. Guard only new entries, never stored activity.
  boolean importedVersion(Map<String,Object> pack){return pack.get("fixed_catalog_pack_id")!=null||db.one("rewardVersion",obj("version",id(pack,"pack_version_id")))!=null;}
  List<Map<String,Object>> offeredPacks(){var rows=db.list("packs",Map.of());return importedPacksEnabled?rows:rows.stream().filter(p->!importedVersion(p)).toList();}
  List<Map<String,Object>> packs(){return packs(false);}
  List<Map<String,Object>> packs(boolean summary){return offeredPacks().stream().map(p->{
    var result=p.get("fixed_catalog_pack_id")==null?packView(p,null,!summary):fixedSummary(p);
    if(!summary)return result;
    var small=new LinkedHashMap<String,Object>();
    for(String field:List.of("id","versionId","name","description","amountKrw","color","cards","cardCount","originalSeriesId","imageUrl","catalogPackId","catalogPackName","virtualOnly"))
      if(result.containsKey(field))small.put(field,result.get(field));
    return small;
  }).toList();}
  Map<String,Object> fixedSummary(Map<String,Object> p){var result=obj("id",p.get("pack_id"),"versionId",p.get("pack_version_id"),"name",p.get("fixed_name"),"description",p.get("description"),"amountKrw",p.get("amount_krw"),"color",p.get("color"),"cards",List.of(),"cardCount",p.get("fixed_card_count"),"catalogPackId",p.get("fixed_catalog_pack_id"),"catalogPackName",p.get("fixed_name"),"imageUrl",CatalogController.imageUrl(p.get("fixed_image")),"probabilityPolicy",p.get("fixed_policy_mode"),"probabilityVersionId",p.get("fixed_policy_id"),"virtualOnly",true);if(applicationRarity!=null){var bound=applicationRarity.available(id(p,"pack_version_id"),id(p,"fixed_catalog_pack_id"));if(bound!=null){applicationRarity.decorate(result,bound);result.put("cardCount",InactiveRarityPolicy.parse(str(bound,"canonical_snapshot")).path("candidates").size());}}return result;}
  List<Map<String,Object>> sourcePacks(UUID version){var rows=db.list("sourcePacks",obj("version",version));var bound=applicationRarity==null?null:applicationRarity.available(version,null);return bound==null?rows:rows.stream().filter(p->Objects.equals(p.get("id"),bound.get("catalog_pack_id"))).toList();}
  Map<String,Object> sourcePack(UUID version,UUID requested){
    List<Map<String,Object>> rows=sourcePacks(version);
    if(rows.isEmpty()){if(requested!=null||db.one("rewardVersion",obj("version",version))!=null)throw fault(422,"PACK_UNAVAILABLE","구성이 확인된 팩을 다시 골라 주세요.","BACK_TO_PACK");return null;}
    return requested==null?rows.get(0):rows.stream().filter(p->requested.equals(p.get("id"))).findFirst().orElseThrow(()->fault(422,"PACK_UNAVAILABLE","구성이 확인된 팩을 다시 골라 주세요.","BACK_TO_PACK"));
  }
  Map<String,Object> poolParams(UUID version,UUID source){return obj("version",version,"catalogPack",source);}
  List<Map<String,Object>> pool(UUID version,UUID source){if(applicationRarity!=null){var bound=applicationRarity.available(version,source);if(bound!=null)return applicationRarity.pool(bound);}var own=db.one("originalVersion",obj("version",version));if(own!=null){if(source!=null)throw OriginalRewards.unavailable();var rows=db.list("pool",poolParams(version,null));originals.validate(own,rows);return rows;}var policy=db.one("probabilityPolicy",poolParams(version,source));if(policy==null){var rv=db.one("rewardVersion",obj("version",version));if(rv!=null&&Set.of("RARITY_GROUP_V1",ApplicationRarityPolicyService.POLICY).contains(rv.get("policy")))throw fault(422,"PACK_UNAVAILABLE","구성이 확인된 팩을 다시 골라 주세요.","BACK_TO_PACK");return db.list("pool",poolParams(version,source));}if(db.number("policyUnavailable",obj("policy",policy.get("policy_id")))>0)throw fault(422,"PACK_UNAVAILABLE","이 팩의 카드 구성을 확인하고 있어요.","BACK_TO_PACK");return db.list("policyPool",obj("policy",policy.get("policy_id")));}
  Map<String,Object> packView(Map<String,Object> p){return packView(p,null);}
  Map<String,Object> packView(Map<String,Object> p,UUID selected){return packView(p,selected,true);}
  private Map<String,Object> packView(Map<String,Object> p,UUID selected,boolean detail){
    UUID version=id(p,"pack_version_id");Map<String,Object> source=sourcePack(version,selected);
    List<Map<String,Object>> cards=pool(version,source==null?null:id(source,"id"));
    Map<String,Object> result=obj("id",p.get("pack_id"),"versionId",version,"name",p.get("title"),"description",p.get("description"),"amountKrw",p.get("amount_krw"),"color",p.get("color"),"cards",detail?cards.stream().map(this::card).toList():List.of(),"cardCount",cards.size());
    if(!detail){
      if(source!=null)result.putAll(obj("catalogPackId",source.get("id"),"catalogPackName",source.get("name"),"imageUrl",CatalogController.imageUrl(source.get("image_url")),"virtualOnly",true));
      var own=db.one("originalVersion",obj("version",version));
      if(own!=null)result.putAll(obj("description",str(p,"description").replace("금액에 따라 확률이 달라지지 않아요.",""),"originalSeriesId",own.get("series_id"),"imageUrl",own.get("cover_url"),"virtualOnly",true));
      return result;
    }
    if(source!=null){result.putAll(obj("catalogPackId",source.get("id"),"catalogPackName",source.get("name"),"imageUrl",CatalogController.imageUrl(source.get("image_url")),"probabilityPolicy","UNIFORM_CARD_WEIGHT_V1","virtualOnly",true,"sourcePacks",sourcePacks(version).stream().map(s->obj("id",s.get("id"),"name",s.get("name"))).toList()));}
    if(source!=null){var policy=db.one("probabilityPolicy",poolParams(version,id(source,"id")));if(policy!=null)result.putAll(obj("probabilityPolicy",policy.get("mode"),"probabilityVersionId",policy.get("policy_id")));}
    var own=db.one("originalVersion",obj("version",version));if(own!=null)result.put("description",str(p,"description").replace("금액에 따라 확률은 달라지지 않아요.",""));if(own!=null)result.putAll(obj("originalSeriesId",own.get("series_id"),"imageUrl",own.get("cover_url"),"probabilityPolicy",own.get("policy"),"probabilityVersionId",own.get("probability_version_id"),"virtualOnly",true));
    var weights=CollectionProbability.probabilities(cards);result.put("weights",weights);result.put("weightTotal",weights.stream().map(w->(BigDecimal)w.get("weight")).reduce(BigDecimal.ZERO,BigDecimal::add));
    if(applicationRarity!=null)applicationRarity.decorate(result,applicationRarity.available(version,source==null?null:id(source,"id")));
    return result;
  }
  Map<String,Object> card(Map<String,Object> c){Map<String,Object> result=obj("id",c.get("id"),"name",c.get("name"),"rarity",c.get("rarity"),"shape",c.get("shape"),"color",c.get("color"));
    if(c.get("original_render")!=null)result.putAll(obj("originalArt",originals.art(c.get("original_render")),"rendererVersion",1,"virtualOnly",true,"rightsStatus","OWN_ORIGINAL"));
    if(c.get("source_card_id")!=null)result.putAll(obj("sourceCardId",c.get("source_card_id"),"sourceSnapshotId",c.get("source_snapshot_id"),"imageUrl",CatalogController.imageUrl(c.get("image_url")),"originalRarity",c.get("original_rarity"),"language",c.get("language"),"cardNumber",c.get("card_number"),"virtualOnly",true,"rightsStatus","PENDING"));return result;}
  List<Map<String,Object>> accounts(){return db.list("accounts",obj("user",user())).stream().map(this::accountView).toList();}
  Map<String,Object> preparation(){return db.tx(()->{
    var active=db.one("pending",obj("user",user()));
    var snapshot=active==null?null:lockedView(id(active,"opening_id"));
    if(snapshot!=null&&!Set.of("CREATED","REQUESTED","PROCESSING","UNKNOWN").contains(snapshot.get("openingStatus")))snapshot=null;
    return obj("accounts",accounts(),"pending",snapshot);
  });}
  Map<String,Object> accountView(Map<String,Object> a){return obj("id",a.get("account_id"),"label",a.get("product_name"),"mask",a.get("account_mask"),"role","WITHDRAWAL".equals(a.get("account_role"))?"SOURCE":"TARGET","accountType",a.get("account_type"),"depositCapability",a.get("deposit_capability"),"sample",true,"ownerVerified",a.get("owner_verified"),"linkStatus",a.get("link_status"));}
  Map<String,Object> ownedAccount(UUID account){
    Map<String,Object> a=db.one("account",obj("user",user(),"account",account));
    if(a==null)throw fault(404,"RESOURCE_NOT_FOUND","가상 계좌를 찾을 수 없습니다.","BACK_TO_LIST");return a;
  }
  Map<String,Object> validPack(UUID pack,UUID version){
    // Separate statements are required: an active pointer read before a lock wait can be stale.
    db.one("lockPackForOpening",obj("pack",pack));
    Map<String,Object> p=db.one("pack",obj("pack",pack,"version",version));
    if(p==null||p.get("active_version_id")!=null&&!version.equals(p.get("active_version_id")))throw fault(409,"PACK_VERSION_CHANGED","팩 버전이 변경되었습니다. 다시 확인해 주세요.","REFRESH_PREVIEW");
    if(!"LIVE".equals(p.get("pack_status"))||(!importedPacksEnabled&&importedVersion(p))||p.get("published_at")==null||Models.instant(p.get("starts_at")).isAfter(Instant.now())||
        p.get("ends_at")!=null&&!Models.instant(p.get("ends_at")).isAfter(Instant.now())||
        db.number("invalidAssets",obj("version",version))>0||db.list("pool",poolParams(version,Optional.ofNullable(sourcePack(version,null)).map(s->id(s,"id")).orElse(null))).isEmpty())
      throw fault(422,"PACK_UNAVAILABLE","사용할 수 없는 모의 팩입니다.","BACK_TO_PACK");
    return p;
  }
  void eligible(Map<String,Object> a,String role){
    if(!role.equals(a.get("account_role"))||!Boolean.TRUE.equals(a.get("owner_verified"))||!"ELIGIBLE".equals(a.get("deposit_capability"))||!"PASS".equals(a.get("receive_eligibility")))
      throw fault(422,"ACCOUNT_NOT_ELIGIBLE","이 샘플 계좌는 모의 입금 가능성이 확인되지 않았습니다.","CHANGE_ACCOUNT");
    if(!"ACTIVE".equals(a.get("link_status"))||db.number("consents",obj("user",user(),"account",a.get("account_id")))!=2)
      throw fault(422,"CONSENT_EXPIRED","가상 계좌의 데모 동의가 만료되었습니다.","RECONNECT_ACCOUNT");
  }
  Map<String,Object> preview(UUID pack,UUID source,UUID target){return preview(pack,source,target,null);}
  Map<String,Object> preview(UUID pack,UUID source,UUID target,UUID catalogPack){
    return db.tx(()->{
      Map<String,Object> p=offeredPacks().stream().filter(x->pack.equals(x.get("pack_id"))).findFirst().orElseThrow(()->fault(422,"PACK_UNAVAILABLE","팩을 찾을 수 없습니다.","BACK_TO_PACK"));
      validPack(pack,id(p,"pack_version_id"));Map<String,Object> s=ownedAccount(source),t=ownedAccount(target);
      boolean allowed=true;String reason=null,reasonCode=null;
      try{eligible(s,"WITHDRAWAL");eligible(t,"SAVINGS");}catch(Fault f){allowed=false;reason=f.getMessage();reasonCode=f.code;}
      var quota=rewardQuota.inspect(user());
      if(allowed&&!quota.available()){allowed=false;reason=DailyRewardQuota.MESSAGE;reasonCode=DailyRewardQuota.CODE;}
      return obj("pack",packView(p,catalogPack),"source",accountView(s),"target",accountView(t),"allowed",allowed,"reason",reason,"reasonCode",reasonCode,"dailyRewardQuota",quota.view(),"eligibility",allowed?"ELIGIBLE":"BLOCKED");
    });
  }
  record Created(UUID id,boolean fresh){}
  record SandboxAccounts(UUID source,UUID target,String sourceDisplay,String targetDisplay){}
  Created create(Models.Create r){
    return create(r,null);
  }
  Created createQa(Models.Create r){return create(r,null,true);}
  Created create(Models.Create r,SandboxAccounts bank){return create(r,bank,false);}
  private Created create(Models.Create r,SandboxAccounts bank,boolean isolatedQa){
    return db.tx(()->{
      Map<String,Object> u=db.one("lockUser",obj("user",user()));
      if(u==null||!"ACTIVE".equals(u.get("status")))throw fault(401,"AUTH_REQUIRED","개발용 데모 사용자를 확인해 주세요.","SIGN_IN");
      if(isolatedQa){
        if(r.sourceAccountId().equals(r.targetAccountId())||
           db.number("qaOwnedPairCount",obj("user",user(),"source",r.sourceAccountId(),"target",r.targetAccountId()))!=2)
          throw fault(422,"QA_TEST_ACCOUNTS_REQUIRED","출금과 입금 모두 본인 명의의 서로 다른 등록 계좌여야 해요.","CHANGE_ACCOUNT");
        eligible(ownedAccount(r.sourceAccountId()),"WITHDRAWAL");eligible(ownedAccount(r.targetAccountId()),"SAVINGS");
      }
      Map<String,Object> replay=db.one("replay",obj("user",user(),"key",r.clientRequestId()));
      if(replay!=null){
        if(isolatedQa!=str(replay,"idempotency_key").startsWith("mock:qa:"))throw fault(409,"IDEMPOTENCY_CONFLICT","동일한 요청으로 다시 확인해 주세요.","USE_ORIGINAL_REQUEST");
        if(!Arrays.equals((byte[])replay.get("request_payload_hash"),r.hash()))throw fault(409,"IDEMPOTENCY_CONFLICT","같은 요청 번호에 다른 내용이 있습니다. 원래 요청을 확인해 주세요.","USE_ORIGINAL_REQUEST");
        return new Created(id(replay,"opening_id"),false);
      }
      Map<String,Object> pending=db.one("pending",obj("user",user()));
      if(pending!=null)throw new Fault(409,"OPENING_IN_PROGRESS","결과가 확정되지 않은 모의 송금이 있습니다.","VIEW_EXISTING_OPENING",str(pending,"opening_id"));
      Map<String,Object> p=validPack(r.packId(),r.packVersionId());
      Map<String,Object> source=ownedAccount(bank==null?r.sourceAccountId():bank.source()),target=ownedAccount(bank==null?r.targetAccountId():bank.target());
      if(bank==null){eligible(source,"WITHDRAWAL");eligible(target,"SAVINGS");}
      Map<String,Object> catalog=sourcePack(r.packVersionId(),r.catalogPackId());
      var probability=db.one("probabilityPolicy",poolParams(r.packVersionId(),catalog==null?null:id(catalog,"id")));
      var own=db.one("originalVersion",obj("version",r.packVersionId()));
      var bound=applicationRarity==null?null:applicationRarity.available(r.packVersionId(),catalog==null?null:id(catalog,"id"));
      if(!Objects.equals(r.probabilityVersionId(),bound!=null?bound.get("binding_id"):own!=null?own.get("probability_version_id"):probability==null?null:probability.get("policy_id")))throw fault(409,"PACK_VERSION_CHANGED","확률 구성이 변경됐어요. 다시 확인하고 진행해 주세요.","REFRESH_PREVIEW");
      pool(r.packVersionId(),catalog==null?null:id(catalog,"id")); // Revalidate this selected frozen pool before creating any transfer.
      // lockUser above serializes reservations across every pack/account for this member.
      var quota=rewardQuota.inspect(user());quota.requireAvailable();
      UUID oid=UUID.randomUUID(),tid=UUID.randomUUID();String key=(isolatedQa?"mock:qa:":bank==null?"mock:":"mock:sandbox:")+oid;
      String scenario=(bank==null&&!isolatedQa)?str(db.one("control",obj("user",user())),"fixture_event_code"):"SUCCESS";
      db.write("newOpening",obj("id",oid,"user",user(),"version",r.packVersionId(),"source",source.get("account_id"),"target",target.get("account_id"),
        "sourceDisplay",bank==null?str(source,"product_name")+" "+str(source,"account_mask"):bank.sourceDisplay(),"targetDisplay",bank==null?str(target,"product_name")+" "+str(target,"account_mask"):bank.targetDisplay(),
        "amount",p.get("amount_krw"),"key",r.clientRequestId(),"hash",r.hash(),"providerKey",key,"scenario",scenario,"acceptedAt",quota.acceptedAt().toString(),"catalogSnapshot",catalog==null?null:catalog.get("snapshot_id"),"catalogPack",catalog==null?null:catalog.get("id")));
      if(probability!=null)db.write("confirmOpeningPolicy",obj("id",oid,"policy",probability.get("policy_id")));
      if(applicationRarity!=null)applicationRarity.confirm(oid,bound);
      db.write("newTransfer",obj("transferId",tid,"id",oid,"providerKey",key));task(oid,tid,"SUBMIT",0);
      return new Created(oid,true);
    });
  }
  void task(UUID oid,UUID tid,String type,long delay){db.write("task",obj("taskId",UUID.randomUUID(),"id",oid,"transferId",tid,"type",type,"taskKey",oid+":"+type,"delay",delay));}
  Map<String,Object> view(UUID oid){return db.tx(()->lockedView(oid));}
  private Map<String,Object> lockedView(UUID oid){
    Map<String,Object> o=db.one("opening",obj("id",oid,"user",user()));
    if(o==null)throw fault(404,"RESOURCE_NOT_FOUND","모의 거래를 찾을 수 없습니다.","BACK_TO_LIST");
    Map<String,Object> t=db.one("transfer",obj("id",oid));Map<String,Object> g=db.one("grant",obj("id",oid));
    Map<String,Object> req=obj("packId",o.get("pack_id"),"packVersionId",o.get("pack_version_id"),"sourceAccountId",o.get("source_account_id"),"targetAccountId",o.get("target_account_id"),"clientRequestId",o.get("client_request_id"));
    if(o.get("catalog_pack_id")!=null)req.put("catalogPackId",o.get("catalog_pack_id"));
    if(o.get("probability_policy_id")!=null)req.put("probabilityVersionId",o.get("probability_policy_id"));
    var own=db.one("originalVersion",obj("version",o.get("pack_version_id")));if(own!=null)req.put("probabilityVersionId",own.get("probability_version_id"));
    var bound=applicationRarity==null?null:applicationRarity.opening(oid);if(bound!=null)req.put("probabilityVersionId",bound.get("binding_id"));
    String status=str(o,"status");
    Map<String,Object> opening=obj("id",oid,"userId",user(),"request",req,"packName",o.get("catalog_pack_name_snapshot")==null?o.get("title"):o.get("catalog_pack_name_snapshot"),"amountKrw",o.get("amount_krw"),"sourceSnapshot",o.get("source_display_snapshot"),"targetSnapshot",o.get("target_display_snapshot"),"status",status,
      "createdAt",Models.timestamp(o,"created_at"),"transferSucceededAt",Models.timestamp(o,"transfer_succeeded_at"),"revealedAt",Models.timestamp(o,"revealed_at"),"failureCode",t.get("failure_code"),"scenario",uiScenario(str(o,"mock_scenario")));
    if(o.get("catalog_pack_id")!=null){var policy=db.one("probabilityPolicy",poolParams(id(o,"pack_version_id"),id(o,"catalog_pack_id")));opening.put("probabilityPolicy",policy==null?"UNIFORM_CARD_WEIGHT_V1":policy.get("mode"));if(policy!=null)opening.put("probabilityVersionId",policy.get("policy_id"));}
    if(o.get("catalog_pack_id")!=null)opening.putAll(obj("catalogPackId",o.get("catalog_pack_id"),"catalogPackImageUrl",CatalogController.imageUrl(o.get("catalog_image_url"))));
    if(own!=null)opening.putAll(obj("originalSeriesId",own.get("series_id"),"originalPackImageUrl",own.get("cover_url")));
    if(applicationRarity!=null)applicationRarity.decorate(opening,bound);
    var sandbox=db.one("sandboxBank",obj("id",oid));
    if(sandbox!=null){req.put("sourceAccountId",sandbox.get("source_bank_id"));req.put("targetAccountId",sandbox.get("target_bank_id"));opening.put("executionMode","KFTC_SANDBOX");opening.put("bankTest",obj("withdrawalStatus",sandbox.get("withdrawal_status"),"depositStatus",sandbox.get("deposit_status"),"stopped",sandbox.get("stopped"),"canStop","UNKNOWN".equals(status)&&SandboxTransferSafety.canStop(sandbox),"recipientStatus",Boolean.TRUE.equals(sandbox.get("recipient_checked"))?"CONFIRMED":Boolean.TRUE.equals(sandbox.get("recipient_check_required"))?"WAITING":"NOT_REQUIRED"));}
    Map<String,Object> grant=null;
    if(g!=null){Map<String,Object> gc=new HashMap<>(g);gc.put("id",g.get("card_id"));gc.put("name",g.get("card_name_snapshot"));gc.put("rarity",g.get("rarity_label_snapshot"));grant=obj("id",g.get("grant_id"),"openingId",oid,"card",card(gc),"status",g.get("status"),"grantedAt",Models.timestamp(g,"granted_at"),"collectorPoints",g.get("collector_points"));}
    String next=Set.of("GRANTED","REVEALED").contains(status)?"VIEW_RESULT":Set.of("FAILED","REVERSED").contains(status)?"BACK_TO_PACK":"POLL_STATUS";
    return obj("opening",opening,"transfer",obj("id",t.get("transfer_id"),"openingId",oid,"status",t.get("status")),"grant",grant,
      "openingId",oid,"openingStatus",status,"transferStatus",t.get("status"),"amountKrw",o.get("amount_krw"),"receiptConfirmed","SUCCEEDED".equals(t.get("status")),"grantStatus",g==null?"NONE":g.get("status"),"nextAction",next,"failureCode",t.get("failure_code"));
  }
  String uiScenario(String s){return switch(s){case "INSUFFICIENT_FUNDS","RECIPIENT_REJECTED"->"FAILED";case "GRANT_WRITE_FAILURE"->"GRANT_DELAY";case "TIMEOUT_THEN_SUCCESS","UNKNOWN"->"UNKNOWN";default->s;};}
  Map<String,Object> detail(UUID pack){return detail(pack,null);}
  Map<String,Object> detail(UUID pack,UUID catalogPack){
    Map<String,Object> raw=offeredPacks().stream().filter(x->pack.equals(x.get("pack_id"))).findFirst().orElseThrow(()->fault(404,"RESOURCE_NOT_FOUND","모의 팩을 찾을 수 없습니다.","BACK_TO_LIST"));
    Map<String,Object> p=packView(raw,catalogPack);
    if(!Boolean.TRUE.equals(p.get("applicationPoolBound"))){List<Map<String,Object>> pool=pool((UUID)p.get("versionId"),(UUID)p.get("catalogPackId"));p.put("weights",CollectionProbability.probabilities(pool));}p.put("rightsStatus",p.get("catalogPackId")==null?"APPROVED_OWN_ORIGINAL_DEMO":"PENDING_EXTERNAL_VIRTUAL_REFERENCE");return p;
  }
  Map<String,Object> reveal(UUID oid){return db.tx(()->{
    // Acquire an exclusive ownership-scoped lock first; avoid competing shared-lock upgrades.
    if(db.one("lockOwnedOpening",obj("id",oid,"user",user()))==null)
      throw fault(404,"RESOURCE_NOT_FOUND","모의 거래를 찾을 수 없습니다.","BACK_TO_LIST");
    db.write("reveal",obj("id",oid));return view(oid);
  });}
  Map<String,Object> history(String month,String status,String cursor,int limit){
    if(limit<1||limit>100)throw new IllegalArgumentException("limit");
    if(status!=null&&!Set.of("CREATED","READY","REQUESTED","PROCESSING","UNKNOWN","DEBIT_ONLY","FAILED","SUCCEEDED","TRANSFER_SUCCEEDED","GRANTED","REVEALED","REVERSED").contains(status))throw new IllegalArgumentException("status");
    Map<String,Object> q=obj("user",user(),"limit",limit+1,"status",status);
    if(month!=null){String[] b=Models.monthBounds(month);q.put("start",b[0]);q.put("end",b[1]);}
    if(cursor!=null){String[] c=new String(Base64.getUrlDecoder().decode(cursor),StandardCharsets.UTF_8).split("\\|",2);q.put("before",Instant.parse(c[0]).toString());q.put("beforeId",UUID.fromString(c[1]));}
    List<Map<String,Object>> found=db.list("history",q);boolean more=found.size()>limit;
    List<Map<String,Object>> items=found.stream().limit(limit).map(x->view(id(x,"opening_id"))).toList();
    String next=null;
    if(more){Map<String,Object> last=(Map<String,Object>)items.get(items.size()-1).get("opening");next=Base64.getUrlEncoder().withoutPadding().encodeToString((last.get("createdAt")+"|"+last.get("id")).getBytes(StandardCharsets.UTF_8));}
    String[] b=Models.monthBounds(month);Map<String,Object> totals=db.one("totals",obj("user",user(),"start",b[0],"end",b[1]));
    return obj("items",items,"nextCursor",next,"mockTotalKrw",totals.get("total"),"mockMonthTotalKrw",totals.get("monthly"));
  }
  List<Map<String,Object>> collection(UUID pack,String rarity){
    if(rarity!=null&&(rarity.length()>80||rarity.chars().anyMatch(Character::isISOControl)))throw new IllegalArgumentException("rarity");
    return db.tx(()->db.list("collection",obj("user",user(),"pack",pack,"rarity",rarity)).stream().map(c->{var state=upgrades.state(id(c,"id"));return obj("card",card(c),"count",state.get("availableQuantity"),"quantity",state.get("availableQuantity"),"upgrade",state);}).toList());
  }
  void scenario(String code){
    if(!Set.of("SUCCESS","INSUFFICIENT_FUNDS","RECIPIENT_REJECTED","TIMEOUT_THEN_SUCCESS","DEBIT_ONLY","GRANT_WRITE_FAILURE","UNKNOWN").contains(code))throw new IllegalArgumentException("fixture");
    db.tx(()->{db.one("lockUser",obj("user",user()));db.write("scenario",obj("user",user(),"code",code));return null;});
  }
}
