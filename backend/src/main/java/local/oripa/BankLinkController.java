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
 final BankLinkService links;final RuntimePolicy policy;final BankLinkInquiryService inquiries;final BankLinkRefreshService refresh;
 BankLinkController(BankLinkService links,RuntimePolicy policy,BankLinkInquiryService inquiries,BankLinkRefreshService refresh){this.links=links;this.policy=policy;this.inquiries=inquiries;this.refresh=refresh;}
 record Empty(){}
 record Completion(@NotBlank @Size(max=100) String ticket){}
 record Selection(UUID accountId){}
 record Transactions(@NotNull java.time.LocalDate fromDate,@NotNull java.time.LocalDate toDate,@Pattern(regexp="[AIO]") String direction,@Size(max=4096) String cursor){}
 String session(HttpServletRequest request){var s=request.getSession(false);if(s==null)throw fault(401,"AUTH_REQUIRED","다시 로그인해 주세요.","SIGN_IN");return s.getId();}
 @GetMapping("/api/v1/me/bank-links") Object list(){return ok(links.list(user()));}
 @PostMapping("/api/v1/me/bank-links/refresh") Object refresh(@RequestBody Empty body){var member=SecurityConfig.memberOrNull();return ok(refresh.refresh(user(),member.credentialVersion()));}
 @PostMapping("/api/v1/me/bank-links/renew") Object renew(@RequestBody Empty body){return ok(refresh.renew(user(),SecurityConfig.memberOrNull().credentialVersion()));}
 @PostMapping("/api/v1/me/bank-links/{account}/registration") Object registration(@PathVariable UUID account,@RequestBody Empty body){return ok(inquiries.registration(user(),SecurityConfig.memberOrNull().credentialVersion(),account));}
 @PostMapping("/api/v1/me/bank-links/start") Object start(@RequestBody Empty body,HttpServletRequest request){var member=SecurityConfig.memberOrNull();return ok(links.start(user(),member.credentialVersion(),session(request)));}
 @PostMapping("/api/v1/me/bank-links/complete") Object complete(@Valid @RequestBody Completion body,HttpServletRequest request){var member=SecurityConfig.memberOrNull();return ok(links.complete(user(),member.credentialVersion(),session(request),body.ticket()));}
 @PostMapping("/api/v1/me/bank-links/selection") Object select(@RequestBody Selection body){return ok(links.select(user(),body.accountId()));}
 @PostMapping("/api/v1/me/bank-links/{account}/unlink") Object unlink(@PathVariable UUID account,@RequestBody Empty body){return ok(links.unlink(user(),account));}
 @PostMapping("/api/v1/me/bank-links/{account}/balance") Object balance(@PathVariable UUID account,@RequestBody Empty body){var member=SecurityConfig.memberOrNull();return ok(inquiries.balance(user(),member.credentialVersion(),account));}
 @PostMapping("/api/v1/me/bank-links/{account}/transactions") Object transactions(@PathVariable UUID account,@Valid @RequestBody Transactions body){var member=SecurityConfig.memberOrNull();return ok(inquiries.transactions(user(),member.credentialVersion(),account,body.fromDate(),body.toDate(),body.direction()==null?"A":body.direction(),body.cursor()));}
 @GetMapping("/api/v1/bank-links/callback") ResponseEntity<Void> callback(@RequestParam(required=false)String state,@RequestParam(required=false)String code,@RequestParam(required=false)String error){
  String target=policy.origin+"/#/accounts/linked?link=failed";
  try{String ticket=links.returned(state,code,error!=null);target=policy.origin+"/#/accounts/linked?"+(ticket==null?"link=cancelled":"complete="+ticket);}catch(RuntimeException ignored){}
  return ResponseEntity.status(303).header("Location",target).header("Cache-Control","no-store").header("Referrer-Policy","no-referrer").build();
 }
}
