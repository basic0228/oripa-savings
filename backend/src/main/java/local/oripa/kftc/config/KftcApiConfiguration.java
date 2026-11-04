package local.oripa.kftc.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import local.oripa.kftc.http.*;
import local.oripa.kftc.auth.KftcAuthorizationApi;
import local.oripa.kftc.token.KftcTokenApi;
import local.oripa.kftc.account.KftcAccountApi;
import local.oripa.kftc.account.KftcRegistrationApi;
import local.oripa.kftc.receive.KftcRecipientApi;
import local.oripa.kftc.unlink.KftcUnlinkApi;
import local.oripa.kftc.balance.KftcBalanceApi;
import local.oripa.kftc.transaction.KftcTransactionApi;
import local.oripa.kftc.deposit.KftcDepositApi;
import local.oripa.kftc.withdraw.KftcWithdrawalApi;

/** Internal provider clients. Registration and inquiry activation are configured separately. */
@Configuration(proxyBeanMethods=false)
public class KftcApiConfiguration {
    @Bean KftcSettings kftcSettings(Environment env) { return new KftcSettings(env); }
    @Bean KftcTransport kftcTransport(KftcSettings settings,ObjectMapper json) { return new SandboxKftcTransport(settings,json); }
    @Bean KftcAuthorizationApi kftcAuthorizationApi(KftcSettings settings) { return new KftcAuthorizationApi(settings); }
    @Bean KftcTokenApi kftcTokenApi(KftcSettings settings,KftcTransport transport) { return new KftcTokenApi(settings,transport); }
    @Bean KftcAccountApi kftcAccountApi(KftcTransport transport) { return new KftcAccountApi(transport); }
    @Bean KftcRegistrationApi kftcRegistrationApi(KftcTransport transport){return new KftcRegistrationApi(transport);}
    @Bean KftcRecipientApi kftcRecipientApi(KftcTransport transport){return new KftcRecipientApi(transport);}
    @Bean KftcUnlinkApi kftcUnlinkApi(KftcTransport transport) { return new KftcUnlinkApi(transport); }
    @Bean KftcBalanceApi kftcBalanceApi(KftcTransport transport) { return new KftcBalanceApi(transport); }
    @Bean KftcTransactionApi kftcTransactionApi(KftcTransport transport) { return new KftcTransactionApi(transport); }
    @Bean KftcDepositApi kftcDepositApi(KftcTransport transport) { return new KftcDepositApi(transport); }
    @Bean KftcWithdrawalApi kftcWithdrawalApi(KftcTransport transport) { return new KftcWithdrawalApi(transport); }
}
