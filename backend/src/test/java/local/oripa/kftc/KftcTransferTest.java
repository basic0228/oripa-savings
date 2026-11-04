package local.oripa.kftc;

import java.util.*;
import org.junit.jupiter.api.Test;
import com.fasterxml.jackson.databind.*;
import local.oripa.kftc.common.*;
import local.oripa.kftc.http.*;
import local.oripa.kftc.transfer.TransferFields.*;
import local.oripa.kftc.deposit.*;
import local.oripa.kftc.withdraw.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class KftcTransferTest {
    final ObjectMapper json=new ObjectMapper();
    final String id="F123456789U4BC34239Z",at="20261104121600";
    final SecretValue token=SecretValue.of("fixture-token"),reference=SecretValue.of("123456789012345678901234");
    final ContractAccount contract=new ContractAccount("N",SecretValue.of("12345678901234"));
    final Customer customer=new Customer("검수 고객","TESTMEMBER1","TR");
    KftcDepositApi.Deposit deposit() { return new KftcDepositApi.Deposit(contract,SecretValue.of("a".repeat(128)),"검수 입금",true,id,reference,"검수 저축","1000",at,customer); }
    KftcWithdrawalApi.Withdrawal withdrawal() { return new KftcWithdrawalApi.Withdrawal(contract,"검수 저축",id,reference,"1000",at,customer); }
    @Test void depositSerializesOneItemAndPreservesTheCallersTransactionIdentity() {
        var api=new KftcDepositApi(mock(KftcTransport.class));var request=api.prepare(token,deposit());
        assertEquals("1",request.fields().get("req_cnt"));assertEquals("on",request.fields().get("name_check_option"));
        List<?> items=(List<?>)request.fields().get("req_list");assertEquals(1,items.size());assertEquals(id,((Map<?,?>)items.get(0)).get("bank_tran_id"));
        assertEquals(request.fields(),api.prepare(token,deposit()).fields());
        assertThrows(UnsupportedOperationException.class,()->((Map<Object,Object>)items.get(0)).put("tran_amt","9999"));
        assertFalse(request.toString().contains(contract.number().reveal()));assertFalse(deposit().toString().contains(customer.name()));
    }
    @Test void withdrawalUsesDocumentedRequiredFieldsWithoutCollectingCustomerAccountNumbers() {
        var request=new KftcWithdrawalApi(mock(KftcTransport.class)).prepare(token,withdrawal());
        assertEquals(KftcOperation.WITHDRAW,request.operation());assertEquals(reference.reveal(),request.fields().get("fintech_use_num"));
        assertEquals("1000",request.fields().get("tran_amt"));assertEquals("TR",request.fields().get("transfer_purpose"));
        assertFalse(request.fields().containsKey("req_client_account_num"));
    }
    @Test void transferExecutionIsRejectedByTheDisabledFixedSandboxTransport() {
        var transport=new SandboxKftcTransport(new local.oripa.kftc.config.KftcSettings(new org.springframework.mock.env.MockEnvironment()),json);
        assertEquals(KftcFailure.Reason.TRANSFER_DISABLED,assertThrows(KftcFailure.class,()->new KftcDepositApi(transport).execute(token,deposit())).reason());
        assertEquals(KftcFailure.Reason.TRANSFER_DISABLED,assertThrows(KftcFailure.class,()->new KftcWithdrawalApi(transport).execute(token,withdrawal())).reason());
    }
    @Test void wireReceiptsMustMatchAmountReferenceAndTransactionId()throws Exception {
        var body=json.createObjectNode().put("rsp_code","A0000").put("bank_rsp_code","000").put("bank_tran_id",id)
            .put("fintech_use_num",reference.reveal()).put("tran_amt","1000").put("account_num_masked","123-4567-****");
        var withdrawalApi=new KftcWithdrawalApi(mock(KftcTransport.class));assertEquals(1000,withdrawalApi.decode(body,withdrawal()).amountKrw());
        body.put("tran_amt","9999");assertThrows(KftcFailure.class,()->withdrawalApi.decode(body,withdrawal()));body.put("tran_amt","1000");
        var depositBody=json.createObjectNode().put("rsp_code","A0000").put("res_cnt","1");depositBody.putArray("res_list").add(body.deepCopy().put("tran_no","1"));
        var depositApi=new KftcDepositApi(mock(KftcTransport.class));assertEquals(1000,depositApi.decode(depositBody,deposit()).amountKrw());
        ((com.fasterxml.jackson.databind.node.ObjectNode)depositBody.path("res_list").get(0)).put("bank_rsp_code","999");
        assertEquals(KftcFailure.Reason.BANK_REJECTED,assertThrows(KftcFailure.class,()->depositApi.decode(depositBody,deposit())).reason());
    }
    @Test void simulatorDefaultPassPhraseAndLinkedWithdrawalAreRetained() {
        var customer=new Customer("검수고객","MEMBER1","TR",reference);
        var request=new KftcDepositApi(mock(KftcTransport.class)).prepare(token,new KftcDepositApi.Deposit(contract,SecretValue.of("NONE"),"ORIPA TEST",true,id,reference,"ORIPA TEST","1000",at,customer,id));
        assertEquals("NONE",request.fields().get("wd_pass_phrase"));var item=(Map<?,?>)((List<?>)request.fields().get("req_list")).get(0);assertEquals(id,item.get("withdraw_bank_tran_id"));assertEquals(reference.reveal(),item.get("req_client_fintech_use_num"));
    }
    @Test void invalidAmountsHashesAndContractAccountsAreRejected() {
        assertThrows(KftcFailure.class,()->KftcValues.positiveAmount("0"));assertThrows(KftcFailure.class,()->KftcValues.positiveAmount("-1"));
        assertThrows(KftcFailure.class,()->KftcValues.positiveAmount("1.5"));
        assertThrows(KftcFailure.class,()->new ContractAccount("N",SecretValue.of("1".repeat(17))));
        assertThrows(KftcFailure.class,()->new KftcDepositApi.Deposit(contract,SecretValue.of("not-a-hash"),"검수",true,id,reference,"검수","1000",at,customer));
    }
}
