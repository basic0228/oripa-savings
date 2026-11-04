package local.oripa;

import java.util.UUID;
import jakarta.validation.Valid;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import static local.oripa.Api.*;

@RestController
class SandboxBankController {
 final SandboxBankService sandbox;final LedgerService ledger;
 SandboxBankController(SandboxBankService sandbox,LedgerService ledger){this.sandbox=sandbox;this.ledger=ledger;}
 record Empty(){}
 @GetMapping("/api/v1/me/bank-sandbox") Object state(){return ok(sandbox.state(user()));}
 @PostMapping("/api/v1/me/bank-sandbox/preview") Object preview(@Valid @RequestBody Models.Create request){return ok(sandbox.preview(user(),SecurityConfig.memberOrNull().credentialVersion(),request));}
 @PostMapping("/api/v1/me/bank-sandbox/recipient") Object recipient(@Valid @RequestBody Models.Create request){return ok(sandbox.recipient(user(),SecurityConfig.memberOrNull().credentialVersion(),request));}
 @PostMapping("/api/v1/me/bank-sandbox/openings") ResponseEntity<Object> create(@Valid @RequestBody Models.Create request){var result=sandbox.create(user(),SecurityConfig.memberOrNull().credentialVersion(),request);return ResponseEntity.status(result.fresh()?202:200).body(ok(ledger.view(result.id())));}
 @PostMapping("/api/v1/me/bank-sandbox/openings/{opening}/stop") Object stop(@PathVariable UUID opening,@RequestBody Empty request){sandbox.stop(user(),opening);return ok(ledger.view(opening));}
}
