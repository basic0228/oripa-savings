package local.oripa;

import java.util.*;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.ResponseEntity;
import static local.oripa.Api.*;

@RestController
@RequestMapping("/api/v1")
class Controller {
  final LedgerService ledger;final OutboxWorker worker;final RuntimePolicy policy;
  Controller(LedgerService ledger,OutboxWorker worker,RuntimePolicy policy){this.ledger=ledger;this.worker=worker;this.policy=policy;}
  @GetMapping("/mock/health") Map<String,Object> health(){Map<String,Object> database=ledger.db.one("database",Map.of());if(policy.publicMode)return ok(obj("status","UP","authentication","MEMBER_SESSION"));return ok(obj("status","UP","persistence","POSTGRESQL","database",database.get("database"),"databaseRole",database.get("role"),"authentication","LOCAL_MEMBER_SESSION"));}
  @PostMapping("/mock/session") Map<String,Object> legacySession(){throw fault(410,"LEGACY_DEMO_DISABLED","고정 데모 로그인은 종료되었습니다. 회원가입 후 로그인해 주세요.","SIGN_IN");}
  @GetMapping("/packs") Map<String,Object> packs(@RequestParam(required=false)Long amountMin,@RequestParam(required=false)Long amountMax,@RequestParam(defaultValue="20")int limit,@RequestParam(required=false)String cursor,@RequestParam(defaultValue="false")boolean summary){
    bounds(limit);UUID after=cursor==null?null:cursorId(cursor);
    List<Map<String,Object>> found=(summary?ledger.packs(true):ledger.packs()).stream().filter(p->(amountMin==null||((Number)p.get("amountKrw")).longValue()>=amountMin)&&(amountMax==null||((Number)p.get("amountKrw")).longValue()<=amountMax)&&(after==null||p.get("id").toString().compareTo(after.toString())>0)).toList();
    return ok(page(found.stream().sorted(Comparator.comparing(p->p.get("id").toString())).toList(),limit,"id"));
  }
  @GetMapping("/packs/{id}") Map<String,Object> pack(@PathVariable UUID id,@RequestParam(required=false)UUID catalogPackId){return ok(ledger.detail(id,catalogPackId));}
  @GetMapping("/me/accounts") Map<String,Object> accounts(){return ok(ledger.accounts());}
  @GetMapping("/me/savings-preparation") Map<String,Object> preparation(){return ok(ledger.preparation());}
  @PostMapping("/me/accounts") Map<String,Object> link(@Valid @RequestBody Models.Link body){
    return ok(ledger.db.tx(()->{
      ledger.db.one("lockUser",obj("user",user()));Map<String,Object> a=ledger.ownedAccount(body.fixtureAccountId());
      String expected="WITHDRAWAL".equals(a.get("account_role"))?"SOURCE":"TARGET";
      if(!Set.of("SOURCE","TARGET","WITHDRAWAL","SAVINGS").contains(body.role())||!(body.role().equals(expected)||body.role().equals(a.get("account_role"))))throw new IllegalArgumentException("role");
      if(!"ELIGIBLE".equals(a.get("deposit_capability")))throw fault(422,"ACCOUNT_NOT_ELIGIBLE","납입 가능성이 확인되지 않은 샘플입니다.","CHANGE_ACCOUNT");
      ledger.db.write("reconnectAccount",obj("user",user(),"account",body.fixtureAccountId()));ledger.db.write("reconnectConsent",obj("user",user(),"account",body.fixtureAccountId()));return ledger.accountView(ledger.ownedAccount(body.fixtureAccountId()));
    }));
  }
  @GetMapping("/packs/{id}/transfer-preview") Map<String,Object> preview(@PathVariable UUID id,@RequestParam UUID sourceAccountId,@RequestParam UUID targetAccountId,@RequestParam(required=false)UUID catalogPackId){return ok(ledger.preview(id,sourceAccountId,targetAccountId,catalogPackId));}
  @PostMapping("/openings") ResponseEntity<?> create(@Valid @RequestBody Models.Create body){LedgerService.Created c=ledger.create(body);return ResponseEntity.status(c.fresh()?202:200).body(ok(ledger.view(c.id())));}
  @GetMapping("/openings/{id}") Map<String,Object> opening(@PathVariable UUID id){return ok(ledger.view(id));}
  @GetMapping("/openings/{id}/result") ResponseEntity<?> result(@PathVariable UUID id){Map<String,Object> v=ledger.view(id);Object grant=v.get("grant");return ResponseEntity.status(grant==null?202:200).body(ok(grant==null?obj("openingId",id,"openingStatus",v.get("openingStatus"),"nextAction",v.get("nextAction")):grant));}
  @PostMapping("/openings/{id}/revealed") Map<String,Object> revealed(@PathVariable UUID id,@RequestBody Map<String,Object> body){empty(body);return ok(ledger.reveal(id));}
  @GetMapping("/me/savings-summary") Map<String,Object> savingsSummary(@RequestParam(required=false)String month,@RequestParam(defaultValue="false")boolean historyPresence){
    UUID owner=user();
    String selected=month==null?java.time.YearMonth.now(java.time.ZoneId.of("Asia/Seoul")).toString():month;
    String[] bounds=Models.monthBounds(selected);
    if(policy.publicMode)return ok(obj("state","UNAVAILABLE","month",selected,
        "hasConfirmedHistory",historyPresence?ledger.db.number("confirmedHistoryPresence",obj("user",owner,"start",bounds[0],"end",bounds[1]))>0:null));
    var totals=ledger.db.one("totals",obj("user",owner,"start",bounds[0],"end",bounds[1]));
    return ok(obj("state","READY","month",selected,"totalKrw",totals.get("total"),"monthlyKrw",totals.get("monthly")));
  }
  @GetMapping("/me/transfers") Map<String,Object> transfers(@RequestParam(required=false)String month,@RequestParam(required=false)String status,@RequestParam(required=false)String cursor,@RequestParam(defaultValue="20")int limit){return ok(ledger.history(month,status,cursor,limit));}
  @GetMapping("/me/collection") Map<String,Object> collection(@RequestParam(required=false)UUID packId,@RequestParam(required=false)String rarity,@RequestParam(required=false)String cursor,@RequestParam(defaultValue="20")int limit){
    bounds(limit);UUID after=cursor==null?null:cursorId(cursor);
    List<Map<String,Object>> rows=ledger.collection(packId,rarity).stream().filter(c->after==null||((Map<?,?>)c.get("card")).get("id").toString().compareTo(after.toString())>0).toList();
    List<Map<String,Object>> items=rows.stream().limit(limit).toList();String next=rows.size()>limit?encode(((Map<?,?>)items.get(items.size()-1).get("card")).get("id").toString()):null;
    return ok(obj("items",items,"nextCursor",next));
  }
  @PostMapping("/mock/scenario") Map<String,Object> scenario(@Valid @RequestBody Models.Fixture body){ledger.scenario(body.fixtureEventCode());return ok(obj("fixtureEventCode",body.fixtureEventCode()));}
  @PostMapping("/mock/openings/{id}/events") Map<String,Object> event(@PathVariable UUID id,@Valid @RequestBody Models.Fixture body){worker.fixture(id,body.fixtureEventCode());return ok(ledger.view(id));}
  @GetMapping("/mock/openings/{id}/diagnostics") Map<String,Object> diagnostics(@PathVariable UUID id){ledger.view(id);return ok(ledger.db.one("diagnostics",obj("id",id)));}
  static void empty(Map<String,Object> b){if(!b.isEmpty())throw new IllegalArgumentException("empty body required");}
  static void bounds(int n){if(n<1||n>100)throw new IllegalArgumentException("limit");}
  static String encode(String s){return Base64.getUrlEncoder().withoutPadding().encodeToString(s.getBytes(java.nio.charset.StandardCharsets.UTF_8));}
  static UUID cursorId(String s){return UUID.fromString(new String(Base64.getUrlDecoder().decode(s),java.nio.charset.StandardCharsets.UTF_8));}
  static Map<String,Object> page(List<Map<String,Object>> rows,int limit,String key){List<Map<String,Object>> items=rows.stream().limit(limit).toList();return obj("items",items,"nextCursor",rows.size()>limit?encode(items.get(items.size()-1).get(key).toString()):null);}
}
