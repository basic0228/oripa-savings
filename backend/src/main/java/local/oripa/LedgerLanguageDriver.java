package local.oripa;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.Map;
import org.apache.ibatis.executor.parameter.ParameterHandler;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ParameterMode;
import org.apache.ibatis.scripting.xmltags.XMLLanguageDriver;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.type.JdbcType;
import org.apache.ibatis.type.ObjectTypeHandler;
import org.apache.ibatis.type.TypeHandler;

/** Bind our server-owned Map values without PostgreSQL Describe-before-bind.
 * MyBatis 3.6.0's metadata lookup can infer text for UUID values, and failed
 * Describe can abort a PostgreSQL transaction. Keep patched OGNL, the original
 * SQL and JDBC Java-value binding; scope this path to our two Map mappers.
 */
public final class LedgerLanguageDriver extends XMLLanguageDriver {
  @Override public ParameterHandler createParameterHandler(MappedStatement statement,Object parameters,BoundSql bound) {
    if(!(statement.getId().startsWith("Ledger.") || statement.getId().startsWith("Catalog.")) || !(parameters instanceof Map<?,?>))
      return super.createParameterHandler(statement,parameters,bound);
    Configuration configuration=statement.getConfiguration();
    return new ParameterHandler(){
      @Override public Object getParameterObject(){return parameters;}
      @Override @SuppressWarnings({"rawtypes","unchecked"})
      public void setParameters(PreparedStatement prepared)throws SQLException {
        var mappings=bound.getParameterMappings();
        if(mappings==null)return;
        for(int i=0;i<mappings.size();i++){
          var mapping=mappings.get(i);
          if(mapping.getMode()==ParameterMode.OUT)continue;
          String property=mapping.getProperty();
          Object value=mapping.hasValue()?mapping.getValue():bound.hasAdditionalParameter(property)
            ?bound.getAdditionalParameter(property):configuration.newMetaObject(parameters).getValue(property);
          JdbcType jdbc=mapping.getJdbcType();
          TypeHandler handler=mapping.getTypeHandler();
          if(handler==null && value!=null)handler=configuration.getTypeHandlerRegistry().getTypeHandler(value.getClass(),jdbc);
          if(handler==null)handler=ObjectTypeHandler.INSTANCE;
          if(value==null && jdbc==null)jdbc=configuration.getJdbcTypeForNull();
          handler.setParameter(prepared,i+1,value,jdbc);
        }
      }
    };
  }
}
