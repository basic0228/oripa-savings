package local.oripa;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import static local.oripa.Api.obj;

/** Internal ranking computation; does not itself publish any participant identity. */
@Service
class CollectorRanking {
  private final Db db;
  CollectorRanking(Db db) { this.db=db; }

  List<Map<String,Object>> day(Instant now, boolean sandbox, Collection<UUID> eligibleParticipants) {
    if (eligibleParticipants.isEmpty()) return List.of();
    var day=now.atZone(DailyRewardQuota.ZONE).toLocalDate();
    return db.list("collectorDailyRanks",obj(
        "start",day.atStartOfDay(DailyRewardQuota.ZONE).toInstant().toString(),
        "end",day.plusDays(1).atStartOfDay(DailyRewardQuota.ZONE).toInstant().toString(),
        "sandbox",sandbox,"participants",List.copyOf(eligibleParticipants)));
  }
}
