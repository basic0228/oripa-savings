package local.oripa;

import java.util.*;
import org.springframework.core.env.Environment;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.Valid;
import static local.oripa.Api.*;

@RestController
@RequestMapping("/api/v1/me/qa-transfer")
final class QaTransferController {
  private final LedgerService ledger;
  private final boolean available;
  QaTransferController(LedgerService ledger,RuntimePolicy policy,Environment env){
    this.ledger=ledger;
    String testUrl=env.getProperty("ORIPA_TEST_DB_URL","");
    this.available=!policy.publicMode && env.getProperty("oripa.owned-test-transfer-enabled",Boolean.class,false)
       && testUrl.equals(env.getProperty("spring.datasource.url",""))
       && testUrl.matches("jdbc:postgresql://127[.]0[.]0[.]1:[0-9]+/oripa_mock_test_run_[a-f0-9]{32}");
  }
  @GetMapping Map<String,Object> accounts(){
    UUID member=user();
    return ok(obj("available",available,"accountIds",available?ledger.db.list("qaOwnedAccounts",obj("user",member)).stream().map(row->id(row,"account_id")).filter(account->{
      try{var row=ledger.ownedAccount(account);ledger.eligible(row,str(row,"account_role"));return true;}
      catch(Fault unavailable){return false;}
    }).toList():List.of()));
  }
  @PostMapping("/opening") ResponseEntity<?> opening(@Valid @RequestBody Models.Create body){
    if(!available)throw fault(503,"QA_TRANSFER_UNAVAILABLE","이 환경에서는 이체를 진행할 수 없어요.","NONE");
    var c=ledger.createQa(body);
    return ResponseEntity.status(c.fresh()?202:200).body(ok(ledger.view(c.id())));
  }
}
