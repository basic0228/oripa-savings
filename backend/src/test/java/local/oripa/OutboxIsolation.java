package local.oripa;

import java.sql.*;
import java.util.*;
import javax.sql.DataSource;
import org.junit.jupiter.api.extension.*;
import org.springframework.test.context.junit.jupiter.SpringExtension;

/** Temporarily park older synthetic work so finite-step worker tests are repeatable.
 * No rows are removed, and prior scheduling is restored after each test. Never dev. */
class OutboxIsolation implements BeforeEachCallback,AfterEachCallback {
 record Paused(UUID id,String status,Timestamp next,Timestamp until){}
 static final ExtensionContext.Namespace NS=ExtensionContext.Namespace.create(OutboxIsolation.class);
 DataSource source(ExtensionContext c){return SpringExtension.getApplicationContext(c).getBean(DataSource.class);}
 @Override public void beforeEach(ExtensionContext context)throws Exception{
  List<Paused> rows=new ArrayList<>();
  try(Connection c=source(context).getConnection()){
   if(!"oripa_mock_test".equals(c.getCatalog()))throw new IllegalStateException("Dedicated test DB required");
   c.setAutoCommit(false);
   try(var s=c.prepareStatement("SELECT outbox_id,status,next_attempt_at,claimed_until FROM oripa_mock.provider_outbox WHERE status IN('PENDING','CLAIMED') FOR UPDATE");var r=s.executeQuery()){
    while(r.next())rows.add(new Paused((UUID)r.getObject(1),r.getString(2),r.getTimestamp(3),r.getTimestamp(4)));
   }
   try(var s=c.prepareStatement("UPDATE oripa_mock.provider_outbox SET next_attempt_at=now()+interval '1 day',claimed_until=CASE WHEN status='CLAIMED' THEN now()+interval '1 day' ELSE claimed_until END WHERE outbox_id=?")){
    for(Paused row:rows){s.setObject(1,row.id);s.addBatch();}s.executeBatch();
   }
   c.commit();
  }
  context.getStore(NS).put("paused",rows);
 }
 @Override @SuppressWarnings("unchecked") public void afterEach(ExtensionContext context)throws Exception{
  List<Paused> rows=(List<Paused>)context.getStore(NS).remove("paused");if(rows==null)return;
  try(Connection c=source(context).getConnection()){
   if(!"oripa_mock_test".equals(c.getCatalog()))throw new IllegalStateException("Dedicated test DB required");
   try(var s=c.prepareStatement("UPDATE oripa_mock.provider_outbox SET next_attempt_at=?,claimed_until=? WHERE outbox_id=? AND status=?")){
    for(Paused row:rows){s.setTimestamp(1,row.next);s.setTimestamp(2,row.until);s.setObject(3,row.id);s.setString(4,row.status);s.addBatch();}s.executeBatch();
   }
  }
 }
}
