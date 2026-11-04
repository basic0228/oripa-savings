package local.oripa;

import org.junit.jupiter.api.Test;
import local.oripa.kftc.common.KftcFailure;
import static org.junit.jupiter.api.Assertions.*;

class RecipientCheckFailureTest {
 @Test void institutionAuthenticationIsNotMisreportedAsABadCustomerAccount(){var f=RecipientCheckFailure.map(RecipientCheckFailure.Stage.INSTITUTION_AUTH,KftcFailure.invalidResponse());assertEquals("BANK_RECIPIENT_SERVICE_AUTH_FAILED",f.code);assertFalse(f.getMessage().contains("계좌를 다시"));}
 @Test void bankRejectionAndResponseMismatchRemainDistinct(){assertEquals("BANK_RECIPIENT_BANK_REJECTED",RecipientCheckFailure.map(RecipientCheckFailure.Stage.RECIPIENT_QUERY,new KftcFailure(KftcFailure.Reason.BANK_REJECTED,"A0000","902")).code);assertEquals("BANK_RECIPIENT_RESPONSE_INVALID",RecipientCheckFailure.map(RecipientCheckFailure.Stage.RECIPIENT_QUERY,KftcFailure.invalidResponse()).code);assertEquals("BANK_RECIPIENT_API_REJECTED",RecipientCheckFailure.map(RecipientCheckFailure.Stage.RECIPIENT_QUERY,new KftcFailure(KftcFailure.Reason.API_REJECTED,"A9999",null)).code);}
 @Test void accountLookupAndConnectionFailuresHaveSeparateGuidance(){assertEquals("BANK_RECIPIENT_ACCOUNT_LOOKUP_FAILED",RecipientCheckFailure.map(RecipientCheckFailure.Stage.ACCOUNT_INFORMATION,KftcFailure.invalidResponse()).code);assertEquals("BANK_RECIPIENT_CONNECTION_FAILED",RecipientCheckFailure.map(RecipientCheckFailure.Stage.RECIPIENT_QUERY,new KftcFailure(KftcFailure.Reason.TIMEOUT)).code);}
 @Test void arbitraryProviderTextAndPrivateExceptionMessagesAreNeverExposed(){var privateText="secret-token-private-account-9999999999999999";var e=new KftcFailure(KftcFailure.Reason.API_REJECTED,privateText,privateText);assertNull(e.providerCode());assertNull(e.bankCode());assertFalse(e.toString().contains(privateText));var fault=RecipientCheckFailure.map(RecipientCheckFailure.Stage.RECIPIENT_QUERY,new RuntimeException(privateText));assertFalse(fault.getMessage().contains(privateText));assertEquals("BANK_RECIPIENT_QUERY_FAILED",fault.code);}
}
