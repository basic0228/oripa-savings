package local.oripa;

import org.mybatis.spring.boot.autoconfigure.ConfigurationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods=false)
class LedgerMyBatisConfiguration {
  @Bean ConfigurationCustomizer ledgerValueBinding(){
    return configuration->configuration.setDefaultScriptingLanguage(LedgerLanguageDriver.class);
  }
}
