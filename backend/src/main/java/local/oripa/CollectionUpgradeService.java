package local.oripa;

import java.util.*;
import org.springframework.stereotype.Service;
import static local.oripa.Api.*;

@Service class CollectionUpgradeService {
 final Db db;CollectionUpgradeService(Db db){this.db=db;}
 Map<String,Object> p(UUID card){return obj("user",user(),"card",card);}
 List<Map<String,Object>> holdings(UUID card,boolean lock){return db.list(lock?"upgradeHoldingsLock":"upgradeHoldings",p(card));}
 List<Map<String,Object>> actions(UUID card){return db.list("upgradeActiveActions",p(card));}
 static int num(Map<String,Object> row,String key){return ((Number)row.get(key)).intValue();}
 Map<String,Object> state(UUID card){return state(card,holdings(card,false),actions(card));}
 Map<String,Object> state(UUID card,List<Map<String,Object>> grants,List<Map<String,Object>> actions){
  int total=(int)grants.stream().filter(g->"ACTIVE".equals(g.get("status"))).count(),used=(int)grants.stream().filter(g->"ACTIVE".equals(g.get("status"))&&Boolean.TRUE.equals(g.get("used"))).count();
  boolean supported=grants.stream().anyMatch(g->g.get("source_card_id")!=null),suspended=actions.stream().anyMatch(a->!Boolean.TRUE.equals(a.get("valid")));int level=actions.stream().mapToInt(a->num(a,"to_level")).max().orElse(0),cost=level==0?3:level==1?5:0;
  return obj("supported",supported,"level",suspended?0:level,"recordedLevel",level,"suspended",suspended,"totalAcquired",grants.size(),"activeQuantity",total,"usedQuantity",used,"availableQuantity",total-used,"nextCost",cost,"canUpgrade",supported&&!suspended&&level<2&&total-used>=cost+1,"latestActionId",actions.isEmpty()?null:actions.get(actions.size()-1).get("action_id"));
 }
 Map<String,Object> preview(UUID card){return db.tx(()->{var grants=holdings(card,false);if(grants.isEmpty())throw missing();return state(card,grants,actions(card));});}
 Map<String,Object> replay(UUID key,UUID card,String kind,Integer level,UUID target){var row=db.one("upgradeReplay",obj("user",user(),"key",key));if(row==null)return null;if(!card.equals(row.get("card_id"))||!kind.equals(row.get("kind"))||(level!=null&&num(row,"to_level")!=level)||!Objects.equals(target,row.get("target_action_id")))throw fault(409,"IDEMPOTENCY_CONFLICT","같은 요청 번호에 다른 강화 내용이 있어요. 원래 결과를 확인해 주세요.","USE_ORIGINAL_REQUEST");return result(row);}
 Map<String,Object> upgrade(UUID card,UUID key,int targetLevel){return db.tx(()->{
  db.one("lockUser",obj("user",user()));var replay=replay(key,card,"UPGRADE",targetLevel,null);if(replay!=null)return replay;
  var grants=holdings(card,true);if(grants.isEmpty())throw missing();var active=actions(card);var state=state(card,grants,active);int from=num(state,"recordedLevel"),cost=from==0?3:5;
  if(!Boolean.TRUE.equals(state.get("supported")))throw fault(422,"UPGRADE_UNAVAILABLE","이 카드는 중복 강화 대상이 아니에요.","BACK_TO_COLLECTION");
  if(Boolean.TRUE.equals(state.get("suspended")))throw fault(409,"UPGRADE_SUSPENDED","재료 기록이 변경돼 효과가 중지됐어요. 마지막 강화를 되돌려 확인해 주세요.","REFRESH_COLLECTION");
  if(targetLevel!=from+1||targetLevel>2)throw fault(409,"UPGRADE_LEVEL_CHANGED","강화 단계가 달라졌어요. 현재 보유 수량을 다시 확인해 주세요.","REFRESH_COLLECTION");
  if(!Boolean.TRUE.equals(state.get("canUpgrade")))throw fault(422,"INSUFFICIENT_DUPLICATES","기본 카드 1장을 남기고 사용할 중복 카드가 부족해요.","BACK_TO_COLLECTION");
  var available=grants.stream().filter(g->"ACTIVE".equals(g.get("status"))&&!Boolean.TRUE.equals(g.get("used"))).toList();UUID base=active.isEmpty()?id(available.get(0),"grant_id"):id(active.get(0),"base_grant_id"),event=UUID.randomUUID();
  db.write("upgradeActionInsert",obj("id",event,"user",user(),"card",card,"key",key,"kind","UPGRADE","target",null,"from",from,"to",targetLevel,"cost",cost,"after",num(state,"availableQuantity")-cost,"base",base));
  int consumed=0;for(var g:available){UUID gid=id(g,"grant_id");if(gid.equals(base))continue;db.write("upgradeMaterialInsert",obj("id",event,"user",user(),"card",card,"grant",gid));if(++consumed==cost)break;}
  if(consumed!=cost)throw new IllegalStateException("incomplete upgrade materials");return result(db.one("upgradeAction",obj("user",user(),"id",event)));
 });}
 Map<String,Object> undo(UUID card,UUID event,UUID key){return db.tx(()->{
  db.one("lockUser",obj("user",user()));var replay=replay(key,card,"UNDO",null,event);if(replay!=null)return replay;
  var grants=holdings(card,true);var active=actions(card);if(active.isEmpty()||!event.equals(active.get(active.size()-1).get("action_id")))throw fault(409,"UPGRADE_UNDO_CONFLICT","마지막 강화부터 되돌릴 수 있어요. 현재 기록을 다시 확인해 주세요.","REFRESH_COLLECTION");
  var original=active.get(active.size()-1);int returned=((Number)db.one("upgradeReturnCount",obj("id",event)).get("quantity")).intValue(),level=num(original,"to_level");UUID action=UUID.randomUUID();
  db.write("upgradeActionInsert",obj("id",action,"user",user(),"card",card,"key",key,"kind","UNDO","target",event,"from",level,"to",level-1,"cost",0,"after",num(state(card,grants,active),"availableQuantity")+returned,"base",original.get("base_grant_id")));return result(db.one("upgradeAction",obj("user",user(),"id",action)));
 });}
 Map<String,Object> result(Map<String,Object> row){return obj("id",row.get("action_id"),"cardId",row.get("card_id"),"kind",row.get("kind"),"fromLevel",row.get("from_level"),"toLevel",row.get("to_level"),"materialsUsed",row.get("material_count"),"availableAfter",row.get("available_after"),"createdAt",Models.timestamp(row,"created_at"));}
 static Fault missing(){return fault(404,"RESOURCE_NOT_FOUND","내 컬렉션에서 카드를 찾을 수 없어요.","BACK_TO_COLLECTION");}
}
