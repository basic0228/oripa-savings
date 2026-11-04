package local.oripa.kftc.account;

import java.time.*;
import java.time.format.*;
import java.util.*;
import com.fasterxml.jackson.databind.JsonNode;
import local.oripa.kftc.common.*;
import local.oripa.kftc.http.*;

/** Official v3.3.6 section 2.2.3. Returns only the requested registered account. */
public final class KftcRegistrationApi {
 private final KftcTransport transport;
 public KftcRegistrationApi(KftcTransport transport){this.transport=transport;}
 public Registration read(SecretValue token,SecretValue subject,SecretValue reference){
  KftcValues.pattern(subject.reveal(),"[A-Za-z0-9]{10}");KftcValues.fintech(reference.reveal());
  var body=transport.send(KftcRequest.query(KftcOperation.REGISTERED_ACCOUNTS,Map.of("user_seq_no",subject.reveal(),"include_cancel_yn","Y","sort_order","D"),token));
  KftcResponses.matches(body,"rsp_code","A0000");String count=body.path("res_cnt").asText();if(!count.matches("[0-9]{1,4}")||Integer.parseInt(count)>1000)throw KftcFailure.invalidResponse();
  var rows=body.get("res_list");if(rows==null||!rows.isArray()||rows.size()!=Integer.parseInt(count))throw KftcFailure.invalidResponse();
  Registration found=null;Set<String> seen=new HashSet<>();
  for(var row:rows){String ref=KftcResponses.text(row,"fintech_use_num",24);KftcValues.fintech(ref);if(!seen.add(ref))throw KftcFailure.invalidResponse();if(!ref.equals(reference.reveal()))continue;
   String state=KftcResponses.text(row,"account_state",2);if(!Set.of("01","09").contains(state))throw KftcFailure.invalidResponse();
   String type=KftcResponses.optionalText(row,"account_type",1);if(!type.isBlank()&&!Set.of("1","2","6","T").contains(type))throw KftcFailure.invalidResponse();
   String bank=KftcResponses.text(row,"bank_code_std",3);if(!bank.matches("[0-9]{3}"))throw KftcFailure.invalidResponse();
   found=new Registration(bank,KftcResponses.text(row,"bank_name",80),KftcValues.mask(KftcResponses.text(row,"account_num_masked",40)),KftcValues.maskName(KftcResponses.text(row,"account_holder_name",40)),type,"01".equals(state),agreed(row,"inquiry_agree_yn"),agreed(row,"transfer_agree_yn"),time(row,"inquiry_agree_dtime"),time(row,"transfer_agree_dtime"));
  }
  return found;
 }
 private boolean agreed(JsonNode row,String key){String value=KftcResponses.text(row,key,1);if(!Set.of("Y","N").contains(value))throw KftcFailure.invalidResponse();return value.equals("Y");}
 private String time(JsonNode row,String key){String value=KftcResponses.optionalText(row,key,14);if(value.isBlank())return null;try{return LocalDateTime.parse(value,DateTimeFormatter.ofPattern("uuuuMMddHHmmss").withResolverStyle(ResolverStyle.STRICT)).atZone(ZoneId.of("Asia/Seoul")).toInstant().toString();}catch(DateTimeException ignored){throw KftcFailure.invalidResponse();}}
 public record Registration(String bankCode,String bankName,String mask,String holderMasked,String accountType,boolean active,boolean inquiryAgreed,boolean transferAgreed,String inquiryAgreedAt,String transferAgreedAt){@Override public String toString(){return "BankRegistration[REDACTED]";}}
}
