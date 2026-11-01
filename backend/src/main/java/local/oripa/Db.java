package local.oripa;

import java.util.*;
import java.util.function.Supplier;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.TransactionDefinition;

@Repository
class Db {
  private final SqlSessionTemplate sql; private final TransactionTemplate tx,newTx;
  Db(SqlSessionTemplate sql,PlatformTransactionManager manager){this.sql=sql;tx=new TransactionTemplate(manager);newTx=new TransactionTemplate(manager);newTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);}
  <T>T tx(Supplier<T> work){return tx.execute(s->work.get());}
  <T>T independent(Supplier<T> work){return newTx.execute(s->work.get());}
  long number(String name,Object p){Number value=sql.selectOne("Ledger."+name,p);return value.longValue();}
  Map<String,Object> one(String name,Object p){return sql.selectOne("Ledger."+name,p);}
  List<Map<String,Object>> list(String name,Object p){return sql.selectList("Ledger."+name,p);}
  int write(String name,Object p){return sql.update("Ledger."+name,p);}
}
