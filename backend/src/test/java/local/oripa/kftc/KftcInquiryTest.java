package local.oripa.kftc;

import java.time.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import com.fasterxml.jackson.databind.*;
import com.fasterxml.jackson.databind.node.ObjectNode;
import local.oripa.kftc.common.*;
import local.oripa.kftc.http.*;
import local.oripa.kftc.balance.*;
import local.oripa.kftc.transaction.*;
import static org.junit.jupiter.api.Assertions.*;

class KftcInquiryTest {
    final ObjectMapper json=new ObjectMapper();
    final SecretValue token=SecretValue.of("fixture-token"),reference=SecretValue.of("123456789012345678901234");
    final String id="F123456789U4BC34239Z",at="20261104120800";
    ObjectNode response() {
        var node=json.createObjectNode();node.put("rsp_code","A0000").put("bank_rsp_code","000").put("bank_tran_id",id)
            .put("fintech_use_num",reference.reveal()).put("balance_amt","-1000").put("available_amt","0").put("bank_name","검수 은행")
            .put("account_type","2").put("product_name","검수 적금");return node;
    }
    KftcTransactionApi.Search search(String previous) { return new KftcTransactionApi.Search(reference,id,at,KftcTransactionApi.Direction.A,
        LocalDate.of(2026,11,1),null,LocalDate.of(2026,11,4),null,KftcTransactionApi.Order.D,previous); }
    @Test void balanceUsesDocumentedFieldsAndExactIntegerAmounts() {
        var response=response();var requests=new ArrayList<KftcRequest>();var api=new KftcBalanceApi(r->{requests.add(r);return response;});
        var result=api.read(token,reference,id,at);assertEquals(-1000,result.balanceKrw());assertEquals(0,result.availableKrw());
        assertEquals(Set.of("bank_tran_id","fintech_use_num","tran_dtime"),requests.get(0).fields().keySet());
        assertEquals(KftcOperation.BALANCE,requests.get(0).operation());assertFalse(result.toString().contains("1000"));
    }
    @Test void mismatchAndBankFailureCannotBePresentedAsTheRequestedBalance() {
        var response=response();var api=new KftcBalanceApi(r->response);
        response.put("fintech_use_num","000000000000000000000000");assertThrows(KftcFailure.class,()->api.read(token,reference,id,at));
        response.put("fintech_use_num",reference.reveal()).put("bank_rsp_code","999");
        assertEquals(KftcFailure.Reason.BANK_REJECTED,assertThrows(KftcFailure.class,()->api.read(token,reference,id,at)).reason());
        response.put("bank_rsp_code","000").put("rsp_code","A0001").put("rsp_message","fixture-secret");
        assertFalse(assertThrows(KftcFailure.class,()->api.read(token,reference,id,at)).toString().contains("fixture-secret"));
    }
    @Test void failureCodesAreAllowlistedAndTheProviderMessageIsNeverRetained() {
        var response=response();
        var api=new KftcBalanceApi(r->response);
        response.put("rsp_code","A0001").put("bank_rsp_code","123").put("rsp_message","private-payload");
        var rejected=assertThrows(KftcFailure.class,()->api.read(token,reference,id,at));
        assertEquals(KftcFailure.Reason.API_REJECTED,rejected.reason());
        assertEquals("A0001",rejected.providerCode());
        assertEquals("123",rejected.bankCode());
        assertFalse(rejected.toString().contains("private-payload"));
        response.put("rsp_code","A00/1").put("bank_rsp_code","acc");
        rejected=assertThrows(KftcFailure.class,()->api.read(token,reference,id,at));
        assertNull(rejected.providerCode());
        assertNull(rejected.bankCode());
        response.put("rsp_code","A0000").put("bank_rsp_code","999");
        var bankRejected=assertThrows(KftcFailure.class,()->api.read(token,reference,id,at));
        assertEquals(KftcFailure.Reason.BANK_REJECTED,bankRejected.reason());
        assertEquals("A0000",bankRejected.providerCode());
        assertEquals("999",bankRejected.bankCode());
    }
    @Test void datesAndReferencesAreValidatedBeforeTransport() {
        var api=new KftcBalanceApi(r->{fail("invalid requests must not reach transport");return null;});
        assertThrows(KftcFailure.class,()->api.read(token,reference,id,"20260230000000"));
        assertThrows(KftcFailure.class,()->api.read(token,SecretValue.of("short"),id,at));
        assertThrows(KftcFailure.class,()->api.read(token,reference,"short",at));
    }
    @Test void transactionPagesKeepProviderTraceAndNeverFetchAnotherPageAutomatically() {
        var response=response();response.put("page_record_cnt","1").put("next_page_yn","Y").put("befor_inquiry_trace_info","TRACE1");
        response.putArray("res_list").addObject().put("tran_date","20261103").put("tran_time","120000").put("inout_type","입금")
            .put("tran_type","급여").put("print_content","검수").put("tran_amt","1000").put("after_balance_amt","-1000");
        var requests=new ArrayList<KftcRequest>();var api=new KftcTransactionApi(r->{requests.add(r);return response;});
        var page=api.read(token,search("TRACE0"));assertEquals(1,page.entries().size());assertTrue(page.hasNext());assertEquals("TRACE1",page.nextTrace());assertEquals(1,requests.size());
        var request=requests.get(0);assertEquals("D",request.fields().get("inquiry_base"));assertFalse(request.fields().containsKey("from_time"));
        assertEquals("TRACE0",request.fields().get("befor_inquiry_trace_info"));assertFalse(page.toString().contains("검수"));
    }
    @Test void malformedPagesAndMissingContinuationAreRejected() {
        var response=response();response.put("page_record_cnt","26").put("next_page_yn","N");response.putArray("res_list");
        var api=new KftcTransactionApi(r->response);assertThrows(KftcFailure.class,()->api.read(token,search(null)));
        response.put("page_record_cnt","0").put("next_page_yn","Y");assertThrows(KftcFailure.class,()->api.read(token,search(null)));
        response.put("next_page_yn","N");assertTrue(api.read(token,search(null)).entries().isEmpty());
        response.put("page_record_cnt","1");assertThrows(KftcFailure.class,()->api.read(token,search(null)));
    }
    @Test void reversedTimeRangesAreRejected() {
        assertThrows(KftcFailure.class,()->new KftcTransactionApi.Search(reference,id,at,KftcTransactionApi.Direction.A,
            LocalDate.of(2026,11,4),LocalTime.NOON,LocalDate.of(2026,11,4),LocalTime.MIDNIGHT,KftcTransactionApi.Order.A,null));
    }
}
