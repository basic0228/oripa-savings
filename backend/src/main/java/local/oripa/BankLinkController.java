package local.oripa;

import java.util.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import static local.oripa.Api.*;

@RestController
class BankLinkController {
 final BankLinkService links;final RuntimePolicy policy;
 BankLinkController(BankLinkService links,RuntimePolicy policy){this.links=links;this.policy=policy;}
 record Empty(){}
 record Completion(@NotBlank @Size(max=100) String ticket){}
 record Selection(UUID accountId){}
 String session(HttpServletRequest request){var s=request.getSession(false);if(s==null)throw fault(401,"AUTH_REQUIRED","다시 로그인해 주세요.","SIGN_IN");return s.getId();}
 @GetMapping("/api/v1/me/bank-links") Object list(){return ok(links.list(user()));}
 @PostMapping("/api/v1/me/bank-links/start") Object start(@RequestBody Empty body,HttpServletRequest request){var member=SecurityConfig.memberOrNull();return ok(links.start(user(),member.credentialVersion(),session(request)));}
 @PostMapping("/api/v1/me/bank-links/complete") Object complete(@Valid @RequestBody Completion body,HttpServletRequest request){var member=SecurityConfig.memberOrNull();return ok(links.complete(user(),member.credentialVersion(),session(request),body.ticket()));}
 @PostMapping("/api/v1/me/bank-links/selection") Object select(@RequestBody Selection body){return ok(links.select(user(),body.accountId()));}
 @PostMapping("/api/v1/me/bank-links/{account}/unlink") Object unlink(@PathVariable UUID account,@RequestBody Empty body){return ok(links.unlink(user(),account));}
 @GetMapping("/api/v1/bank-links/callback") ResponseEntity<Void> callback(@RequestParam(required=false)String state,@RequestParam(required=false)String code,@RequestParam(required=false)String error){
  String target=policy.origin+"/#/accounts/linked?link=failed";
  try{String ticket=links.returned(state,code,error!=null);target=policy.origin+"/#/accounts/linked?"+(ticket==null?"link=cancelled":"complete="+ticket);}catch(RuntimeException ignored){}
  return ResponseEntity.status(303).header("Location",target).header("Cache-Control","no-store").header("Referrer-Policy","no-referrer").build();
 }
}
