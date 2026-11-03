package local.oripa;

import java.time.*;
import java.util.UUID;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;

/** Unrelated reward/upgrade tests build multi-day histories without disabling the real limit. */
class RewardQuotaFixture extends DailyRewardQuota {
  @TestConfiguration static class Configuration {
    @Bean @Primary RewardQuotaFixture rewardQuotaFixture(Db db,JdbcTemplate jdbc){return new RewardQuotaFixture(db,jdbc);}
  }
  final JdbcTemplate jdbc;volatile Instant now=Instant.now();
  RewardQuotaFixture(Db db,JdbcTemplate jdbc){super(db);this.jdbc=jdbc;}
  @Override Usage inspect(UUID user){return at(user,now);}
  void newDay(UUID user){
    Instant latest=jdbc.queryForObject("select coalesce(max(created_at),now()) from opening where user_id=?",java.sql.Timestamp.class,user).toInstant();
    now=latest.atZone(ZONE).toLocalDate().plusDays(1).atStartOfDay(ZONE).toInstant();
  }
  void nextHistoryDayIfFull(UUID user){if(!inspect(user).available())now=now.atZone(ZONE).toLocalDate().plusDays(1).atStartOfDay(ZONE).toInstant();}
}
