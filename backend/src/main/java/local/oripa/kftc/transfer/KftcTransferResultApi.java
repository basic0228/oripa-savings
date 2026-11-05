package local.oripa.kftc.transfer;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import com.fasterxml.jackson.databind.JsonNode;
import local.oripa.kftc.common.*;
import local.oripa.kftc.http.*;

/** v3.3.6 original-transfer lookup. Preparing a lookup never creates another transfer ID. */
public final class KftcTransferResultApi {
    private final KftcTransport transport;
    public KftcTransferResultApi(KftcTransport transport) { this.transport=transport; }
    public enum Leg { WITHDRAWAL, DEPOSIT }
    public record Original(Leg leg,String transactionId,String transactionDate,long amountKrw,SecretValue account) {
        public Original {
            if(leg==null||account==null)throw KftcFailure.invalidRequest();
            KftcValues.transactionId(transactionId);KftcValues.fintech(account.reveal());
            KftcValues.positiveAmount(Long.toString(amountKrw));
            KftcValues.pattern(transactionDate,"[0-9]{8}");
            try { LocalDate.parse(transactionDate,DateTimeFormatter.BASIC_ISO_DATE); }
            catch(RuntimeException ignored) { throw KftcFailure.invalidRequest(); }
        }
        @Override public String toString() { return "KftcOriginalTransfer[REDACTED]"; }
    }
    public KftcRequest prepare(SecretValue token,Original original,String requestedAt) {
        KftcValues.dateTime(requestedAt);
        return KftcRequest.json(KftcOperation.TRANSFER_RESULT,Map.of("check_type",original.leg()==Leg.WITHDRAWAL?"1":"2",
            "tran_dtime",requestedAt,"req_cnt","1","req_list",List.of(Map.of("tran_no","1",
            "org_bank_tran_id",original.transactionId(),"org_bank_tran_date",original.transactionDate(),"org_tran_amt",Long.toString(original.amountKrw())))),token);
    }
    public String read(SecretValue token,Original original,String requestedAt) {
        return decode(transport.send(prepare(token,original,requestedAt)),original);
    }
    public static String decode(JsonNode body,Original original) {
        if(body==null||!body.isObject())throw KftcFailure.invalidResponse();
        if(!"A0000".equals(KftcResponses.text(body,"rsp_code",5)))return "UNKNOWN";
        // The official table uses res_list; the official example also documents req_list.
        if(body.has("res_list")==body.has("req_list"))throw KftcFailure.invalidResponse();
        boolean response=body.has("res_list");
        if(!"1".equals(KftcResponses.text(body,response?"res_cnt":"req_cnt",5)))throw KftcFailure.invalidResponse();
        var rows=body.path(response?"res_list":"req_list");
        if(!rows.isArray()||rows.size()!=1)throw KftcFailure.invalidResponse();
        var item=rows.get(0);KftcResponses.matches(item,"tran_no","1");
        KftcResponses.matches(item,"bank_tran_id",original.transactionId());
        KftcResponses.matches(item,"bank_tran_date",original.transactionDate());
        String reference=original.leg()==Leg.WITHDRAWAL?"wd_fintech_use_num":"dps_fintech_use_num";
        if(item.hasNonNull(reference))KftcResponses.matches(item,reference,original.account().reveal());
        if(KftcResponses.amount(item,"tran_amt")!=original.amountKrw())throw KftcFailure.invalidResponse();
        return bankStatus(item);
    }
    /** Correlate failures too: an unrelated rejection must never release an in-flight request. */
    public static String direct(JsonNode body,boolean deposit,String transactionId,String account,long amount) {
        if(body==null||!body.isObject())throw KftcFailure.invalidResponse();
        if(!"A0000".equals(KftcResponses.text(body,"rsp_code",5)))return "UNKNOWN";
        JsonNode item=body;
        if(deposit) {
            if(!"1".equals(KftcResponses.text(body,"res_cnt",5))||!body.path("res_list").isArray()||body.path("res_list").size()!=1)throw KftcFailure.invalidResponse();
            item=body.path("res_list").get(0);KftcResponses.matches(item,"tran_no","1");
        }
        KftcResponses.matches(item,"bank_tran_id",transactionId);
        KftcResponses.matches(item,"fintech_use_num",account);
        if(KftcResponses.amount(item,"tran_amt")!=amount)throw KftcFailure.invalidResponse();
        return bankStatus(item);
    }
    private static String bankStatus(JsonNode item) {
        String code=KftcResponses.text(item,"bank_rsp_code",3);
        if(!code.matches("[A-Z0-9]{3}"))throw KftcFailure.invalidResponse();
        return "000".equals(code)?"SUCCEEDED":Set.of("400","803","804","822").contains(code)?"UNKNOWN":"FAILED";
    }
}
