package local.oripa;

import java.time.*;
import java.util.*;
import org.springframework.stereotype.Service;
import static local.oripa.Api.*;

/** Reserve reward opportunities before submitting a transfer, by its immutable KST start date. */
@Service
class DailyRewardQuota {
  static final int LIMIT=100;
  static final ZoneId ZONE=ZoneId.of("Asia/Seoul");
  static final String CODE="DAILY_REWARD_LIMIT_REACHED";
  static final String MESSAGE="오늘의 카드 보상 100회를 모두 이용했어요. 한국 시간 자정 이후 다시 이용해 주세요.";
  final Db db;
  DailyRewardQuota(Db db){this.db=db;}
  Usage inspect(UUID user){return at(user,Instant.now());}
  Usage at(UUID user,Instant acceptedAt){
    LocalDate day=acceptedAt.atZone(ZONE).toLocalDate();
    Instant start=day.atStartOfDay(ZONE).toInstant(),end=day.plusDays(1).atStartOfDay(ZONE).toInstant();
    long used=db.number("dailyRewardUsage",obj("user",user,"start",start.toString(),"end",end.toString()));
    return new Usage(used,day,acceptedAt,end);
  }
  record Usage(long used,LocalDate day,Instant acceptedAt,Instant resetsAt){
    boolean available(){return used<LIMIT;}
    void requireAvailable(){if(!available())throw fault(422,CODE,MESSAGE,"WAIT_UNTIL_NEXT_DAY");}
    Map<String,Object> view(){return obj("limit",LIMIT,"used",used,"remaining",Math.max(0,LIMIT-used),"day",day.toString(),"timeZone",ZONE.getId(),"resetsAt",resetsAt.toString(),"basis","OPENING_CREATED_DATE");}
  }
}
