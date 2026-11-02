package local.oripa;
import java.util.*;import jakarta.servlet.http.*;import jakarta.validation.Valid;import jakarta.validation.constraints.*;import org.springframework.web.bind.annotation.*;import org.springframework.security.core.context.SecurityContextHolder;import static local.oripa.Api.*;
@RestController @RequestMapping("/api/v1/auth") class MemberMailController {
 record EmailRequest(@NotBlank @Size(max=254)String email){} record TokenRequest(@NotBlank @Size(max=100)String token){} record ResetRequest(@NotBlank @Size(max=100)String token,@NotNull @Size(max=72)String newPassword){}
 final MemberMailService mail;MemberMailController(MemberMailService mail){this.mail=mail;}
 @PostMapping("/password-reset/request") Map<String,Object> request(@Valid @RequestBody EmailRequest body,HttpServletRequest req){return ok(mail.requestReset(body.email(),req.getRemoteAddr()));}
 @PostMapping("/password-reset/confirm") Map<String,Object> reset(@Valid @RequestBody ResetRequest body,HttpServletRequest req){mail.confirmLimit(req.getRemoteAddr());Map<String,Object> result=mail.reset(body.token(),body.newPassword());HttpSession session=req.getSession(false);if(session!=null)session.invalidate();SecurityContextHolder.clearContext();return ok(result);}
 @PostMapping("/email-verification/request") Map<String,Object> resend(@RequestBody Map<String,Object> body,HttpServletRequest req){Controller.empty(body);return ok(mail.requestVerification(req.getRemoteAddr()));}
 @PostMapping("/email-verification/confirm") Map<String,Object> confirm(@Valid @RequestBody TokenRequest body,HttpServletRequest req){mail.confirmLimit(req.getRemoteAddr());return ok(mail.verify(body.token()));}
}
