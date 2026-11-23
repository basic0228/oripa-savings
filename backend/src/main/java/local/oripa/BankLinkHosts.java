package local.oripa;

import java.net.URI;
import java.util.Arrays;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/** Same-host HTTPS testbed callbacks explicitly registered by the operator. */
@Component
final class BankLinkHosts {
 static final String PATH="/api/v1/bank-links/callback";
 private final RuntimePolicy policy;
 private final BankLinkGateway gateway;
 private final Set<String> registered;
 private final Set<UUID> members;

 BankLinkHosts(RuntimePolicy policy,BankLinkGateway gateway,Environment env){
  this.policy=policy;this.gateway=gateway;
  registered=csv(env.getProperty("ORIPA_KFTC_SANDBOX_REGISTERED_CALLBACK_URIS",""));
  Set<String> allowed=policy.publicOrigins.stream().map(origin->origin+PATH).collect(Collectors.toSet());
  if(!allowed.containsAll(registered))throw new IllegalStateException("Invalid configured KFTC testbed callback URI");
  try{members=csv(env.getProperty("ORIPA_KFTC_SANDBOX_MEMBER_IDS","")).stream().map(UUID::fromString).collect(Collectors.toUnmodifiableSet());}
  catch(IllegalArgumentException e){throw new IllegalStateException("Invalid configured KFTC testbed member identifier");}
 }
 private static Set<String> csv(String value){
  return Arrays.stream(value.split(",",-1)).map(String::strip).filter(s->!s.isEmpty()).collect(Collectors.toUnmodifiableSet());
 }
 private boolean publicTestbed(){return policy.publicMode&&"SANDBOX".equals(gateway.environment());}
 String callback(HttpServletRequest request){
  if(!policy.publicMode)return policy.origin+PATH;
  if(!publicTestbed())return null;
  if(gateway.transferConsentEnabled()||members.isEmpty()||!request.isSecure())return null;
  var host=request.getHeader("Host");var from=request.getHeader("Origin");
  if(!policy.allowsPublicHost(host)||("POST".equals(request.getMethod())&&from==null))return null;
  for(var origin:policy.publicOrigins){
   var approved=URI.create(origin).getHost();
   if((host.equalsIgnoreCase(approved)||host.equalsIgnoreCase(approved+":443"))
     &&(from==null||from.equals(origin))&&registered.contains(origin+PATH))return origin+PATH;
  }
  return null;
 }
 boolean allows(UUID member,HttpServletRequest request){
  return !publicTestbed()||(members.contains(member)&&callback(request)!=null);
 }
}
