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
 final BankLinkService links;final BankLinkHosts hosts;final BankLinkInquiryService inquiries;final BankLinkRefreshService refresh;
 BankLinkController(BankLinkService links,BankLinkHosts hosts,BankLinkInquiryService inquiries,BankLinkRefreshService refresh){this.links=links;this.hosts=hosts;this.inquiries=inquiries;this.refresh=refresh;}
 record Empty(){}
 record Completion(@NotBlank @Size(max=100) String ticket){}
 record Selection(UUID accountId){}
 record Transactions(@NotNull java.time.LocalDate fromDate,@NotNull java.time.LocalDate toDate,@Pattern(regexp="[AIO]") String direction,@Size(max=4096) String cursor){}
 String session(HttpServletRequest request){var s=request.getSession(false);if(s==null)throw fault(401,"AUTH_REQUIRED","다시 로그인해 주세요.","SIGN_IN");return s.getId();}
 UUID owner(HttpServletRequest request){var id=user();if(!hosts.allows(id,request))throw UnconfiguredBankLinkGateway.unavailable();return id;}
 @GetMapping("/api/v1/me/bank-links") Object list(HttpServletRequest request){var id=user();return ok(hosts.allows(id,request)?links.list(id):links.unavailable());}
 @PostMapping("/api/v1/me/bank-links/refresh") Object refresh(@RequestBody Empty body,HttpServletRequest request){var member=SecurityConfig.memberOrNull();return ok(refresh.refresh(owner(request),member.credentialVersion()));}
 @PostMapping("/api/v1/me/bank-links/renew") Object renew(@RequestBody Empty body,HttpServletRequest request){return ok(refresh.renew(owner(request),SecurityConfig.memberOrNull().credentialVersion()));}
 @PostMapping("/api/v1/me/bank-links/{account}/registration") Object registration(@PathVariable UUID account,@RequestBody Empty body,HttpServletRequest request){return ok(inquiries.registration(owner(request),SecurityConfig.memberOrNull().credentialVersion(),account));}
 @PostMapping("/api/v1/me/bank-links/start") Object start(@RequestBody Empty body,HttpServletRequest request){var member=SecurityConfig.memberOrNull();return ok(links.start(owner(request),member.credentialVersion(),session(request),hosts.callback(request)));}
 @PostMapping("/api/v1/me/bank-links/{account}/consent") Object consent(@PathVariable UUID account,@RequestBody Empty body,HttpServletRequest request){var member=SecurityConfig.memberOrNull();return ok(links.startConsent(owner(request),member.credentialVersion(),session(request),hosts.callback(request),account));}
 @PostMapping("/api/v1/me/bank-links/complete") Object complete(@Valid @RequestBody Completion body,HttpServletRequest request){var member=SecurityConfig.memberOrNull();return ok(links.complete(owner(request),member.credentialVersion(),session(request),body.ticket(),hosts.callback(request)));}
 @PostMapping("/api/v1/me/bank-links/selection") Object select(@RequestBody Selection body,HttpServletRequest request){return ok(links.select(owner(request),body.accountId()));}
 @PostMapping("/api/v1/me/bank-links/{account}/unlink") Object unlink(@PathVariable UUID account,@RequestBody Empty body,HttpServletRequest request){return ok(links.unlink(owner(request),account));}
 @PostMapping("/api/v1/me/bank-links/{account}/balance") Object balance(@PathVariable UUID account,@RequestBody Empty body,HttpServletRequest request){var member=SecurityConfig.memberOrNull();return ok(inquiries.balance(owner(request),member.credentialVersion(),account));}
 @PostMapping("/api/v1/me/bank-links/{account}/transactions") Object transactions(@PathVariable UUID account,@Valid @RequestBody Transactions body,HttpServletRequest request){var member=SecurityConfig.memberOrNull();return ok(inquiries.transactions(owner(request),member.credentialVersion(),account,body.fromDate(),body.toDate(),body.direction()==null?"A":body.direction(),body.cursor()));}
 @GetMapping("/api/v1/bank-links/callback") ResponseEntity<Void> callback(@RequestParam(required=false)String state,@RequestParam(required=false)String code,@RequestParam(required=false)String error,HttpServletRequest request){
  String uri=hosts.callback(request);
  String target="/#/accounts/linked?link=failed";
  if(uri!=null){
   String returnPage=uri.substring(0,uri.length()-BankLinkHosts.PATH.length())+"/#/accounts/linked?";
   target=returnPage+"link=failed";
   try{String ticket=links.returned(state,code,error!=null,uri);target=returnPage+(ticket==null?"link=cancelled":"complete="+ticket);}catch(RuntimeException ignored){}
  }
  return ResponseEntity.status(303).header("Location",target).header("Cache-Control","no-store").header("Referrer-Policy","no-referrer").build();
 }
}
