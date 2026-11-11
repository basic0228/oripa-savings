package local.oripa;

import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class AuthAttemptsTest {
  @Test void simultaneousRequestsCannotPassTheSameBudget()throws Exception{
    var attempts=new AuthController.Attempts();var pool=Executors.newFixedThreadPool(20);var start=new CountDownLatch(1);
    try{List<Future<Boolean>> results=new ArrayList<>();for(int i=0;i<20;i++)results.add(pool.submit(()->{start.await();try{attempts.reserve("member",5,"ip",40);return true;}catch(Api.Fault e){assertEquals(429,e.status);return false;}}));
      start.countDown();int admitted=0;for(var result:results)if(result.get(10,TimeUnit.SECONDS))admitted++;assertEquals(5,admitted);
      assertEquals(5,attempts.entries.get("ip").count());
    }finally{pool.shutdownNow();}
  }
  @Test void successfulAccountDoesNotResetTheIpBudget(){
    var attempts=new AuthController.Attempts();for(int i=0;i<40;i++){attempts.reserve("member",5,"ip",40);attempts.clear("member");}
    assertThrows(Api.Fault.class,()->attempts.reserve("another",5,"ip",40));assertFalse(attempts.entries.containsKey("another"));
  }
  @Test void fullMapDoesNotEvictActiveProtection(){
    var attempts=new AuthController.Attempts();for(int i=0;i<1000;i++)attempts.use("k"+i,1);
    assertThrows(Api.Fault.class,()->attempts.use("new",1));assertEquals(1000,attempts.entries.size());
    assertThrows(Api.Fault.class,()->attempts.use("k0",1));
  }
  @Test void pairedReservationIsAllOrNothingAtCapacity(){
    var attempts=new AuthController.Attempts();for(int i=0;i<999;i++)attempts.use("k"+i,2);
    assertThrows(Api.Fault.class,()->attempts.reserve("member",5,"ip",40));assertEquals(999,attempts.entries.size());
    assertFalse(attempts.entries.containsKey("member"));assertFalse(attempts.entries.containsKey("ip"));
  }
  @Test void windowsExpireAtFifteenMinutes(){
    class MutableClock extends Clock {Instant now=Instant.parse("2026-11-11T00:00:00Z");public ZoneId getZone(){return ZoneOffset.UTC;}public Clock withZone(ZoneId zone){return this;}public Instant instant(){return now;}}
    var clock=new MutableClock();var attempts=new AuthController.Attempts(clock);attempts.use("key",1);
    clock.now=clock.now.plusSeconds(899);assertThrows(Api.Fault.class,()->attempts.use("key",1));
    clock.now=clock.now.plusSeconds(1);assertDoesNotThrow(()->attempts.use("key",1));assertEquals(1,attempts.entries.get("key").count());
  }
  @Test void concurrentDistinctAccountsRespectAggregateIpBudget()throws Exception{
    var attempts=new AuthController.Attempts();var pool=Executors.newFixedThreadPool(20);var start=new CountDownLatch(1);
    try{List<Future<Boolean>> results=new ArrayList<>();for(int i=0;i<80;i++){final String account="member"+i;results.add(pool.submit(()->{start.await();try{attempts.reserve(account,5,"ip",40);return true;}catch(Api.Fault e){assertEquals(429,e.status);return false;}}));}
      start.countDown();int admitted=0;for(var result:results)if(result.get(10,TimeUnit.SECONDS))admitted++;assertEquals(40,admitted);assertEquals(40,attempts.entries.get("ip").count());
    }finally{pool.shutdownNow();}
  }
}