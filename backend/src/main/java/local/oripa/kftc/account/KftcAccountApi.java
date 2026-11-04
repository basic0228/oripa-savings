package local.oripa.kftc.account;

import java.util.*;
import com.fasterxml.jackson.databind.JsonNode;
import local.oripa.kftc.common.*;
import local.oripa.kftc.http.*;

/** Official v3.3.6 section 2.2.1. Retains only inquiry-consented account display data. */
public final class KftcAccountApi {
    private final KftcTransport transport;
    public KftcAccountApi(KftcTransport transport){this.transport=transport;}
    public Profile profile(SecretValue accessToken,SecretValue subject) {
        KftcValues.pattern(subject.reveal(),"[A-Za-z0-9]{10}");
        JsonNode body=transport.send(KftcRequest.query(KftcOperation.ACCOUNT_LIST,Map.of("user_seq_no",subject.reveal()),accessToken));
        if(!"A0000".equals(KftcResponses.text(body,"rsp_code",5)))throw new KftcFailure(KftcFailure.Reason.API_REJECTED);
        KftcResponses.matches(body,"user_seq_no",subject.reveal());
        String count=body.path("res_cnt").asText();if(!count.matches("[0-9]{1,5}"))throw KftcFailure.invalidResponse();
        int expected=Integer.parseInt(count);JsonNode rows=body.get("res_list");
        if(expected>1000||rows==null&&expected!=0||rows!=null&&(!rows.isArray()||rows.size()!=expected))throw KftcFailure.invalidResponse();
        var accounts=new ArrayList<Account>();var references=new HashSet<String>();
        if(rows!=null)for(JsonNode row:rows){
            String reference=KftcResponses.text(row,"fintech_use_num",24);KftcValues.fintech(reference);
            if(!references.add(reference))throw KftcFailure.invalidResponse();
            String consent=KftcResponses.text(row,"inquiry_agree_yn",1);if(!Set.of("Y","N").contains(consent))throw KftcFailure.invalidResponse();
            if(!consent.equals("Y"))continue;
            String name=KftcResponses.text(row,"bank_name",80),alias=KftcResponses.optionalText(row,"account_alias",100);
            String transfer=KftcResponses.optionalText(row,"transfer_agree_yn",1);if(!transfer.isBlank()&&!Set.of("Y","N").contains(transfer))throw KftcFailure.invalidResponse();
            accounts.add(new Account(SecretValue.of(reference),KftcResponses.text(row,"bank_code_std",3),name,alias.isBlank()?name+" 계좌":alias,KftcResponses.text(row,"account_num_masked",40),"Y".equals(transfer)));
        }
        return new Profile(subject.reveal(),accounts,KftcResponses.optionalText(body,"user_name",20));
    }
    /** Internal normalized identity, not an assumed provider JSON schema. */
    public record Profile(String subject,List<Account> accounts,String customerName) {
        public Profile(String subject,List<Account> accounts){this(subject,accounts,"");}
        public Profile { KftcValues.text(subject,256);accounts=List.copyOf(accounts); }
        @Override public String toString() { return "KftcAccountProfile[REDACTED]"; }
    }
    public record Account(SecretValue reference,String bankCode,String bankName,String label,String mask,boolean transferAgreed) {
        public Account(SecretValue reference,String bankCode,String bankName,String label,String mask){this(reference,bankCode,bankName,label,mask,false);}
        public Account {
            KftcValues.fintech(reference.reveal());KftcValues.pattern(bankCode,"[0-9]{3}");
            KftcValues.text(bankName,80);KftcValues.text(label,100);mask=KftcValues.mask(mask);
        }
        @Override public String toString() { return "KftcAccount[REDACTED]"; }
    }
}
