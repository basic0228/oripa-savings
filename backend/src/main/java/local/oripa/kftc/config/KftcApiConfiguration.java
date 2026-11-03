package local.oripa.kftc.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import local.oripa.kftc.http.*;
import local.oripa.kftc.auth.KftcAuthorizationApi;
import local.oripa.kftc.token.KftcTokenApi;
import local.oripa.kftc.account.KftcAccountApi;
import local.oripa.kftc.unlink.KftcUnlinkApi;
import local.oripa.kftc.balance.KftcBalanceApi;
import local.oripa.kftc.transaction.KftcTransactionApi;
import local.oripa.kftc.deposit.KftcDepositApi;
import local.oripa.kftc.withdraw.KftcWithdrawalApi;

/** Internal clients only: no new public controller, bank-link activation, migration or ledger wiring. */
@Configuration(proxyBeanMethods=false)
public class KftcApiConfiguration {
    @Bean KftcSettings kftcSettings(Environment env) { return new KftcSettings(env); }
    @Bean KftcTransport kftcTransport(KftcSettings settings,ObjectMapper json) { return new SandboxKftcTransport(settings,json); }
    @Bean KftcAuthorizationApi kftcAuthorizationApi(KftcSettings settings) { return new KftcAuthorizationApi(settings); }
    @Bean KftcTokenApi kftcTokenApi(KftcSettings settings,KftcTransport transport) { return new KftcTokenApi(settings,transport); }
    @Bean KftcAccountApi kftcAccountApi() { return new KftcAccountApi(); }
    @Bean KftcUnlinkApi kftcUnlinkApi() { return new KftcUnlinkApi(); }
    @Bean KftcBalanceApi kftcBalanceApi(KftcTransport transport) { return new KftcBalanceApi(transport); }
    @Bean KftcTransactionApi kftcTransactionApi(KftcTransport transport) { return new KftcTransactionApi(transport); }
    @Bean KftcDepositApi kftcDepositApi(KftcTransport transport) { return new KftcDepositApi(transport); }
    @Bean KftcWithdrawalApi kftcWithdrawalApi(KftcTransport transport) { return new KftcWithdrawalApi(transport); }
}
