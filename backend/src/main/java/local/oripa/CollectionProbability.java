package local.oripa;

import java.util.*;
import java.util.random.RandomGenerator;
import java.math.*;
import static local.oripa.Api.*;

/** Pick an integer group mass, then an equally likely card in that frozen group. */
final class CollectionProbability {
 static Map<String,List<Map<String,Object>>> groups(List<Map<String,Object>> pool){Map<String,List<Map<String,Object>>> groups=new LinkedHashMap<>();for(var c:pool)groups.computeIfAbsent(str(c,"group_code"),k->new ArrayList<>()).add(c);return groups;}
 static int mass(List<Map<String,Object>> group){return ((Number)group.get(0).get("group_mass")).intValue();}
 static Map<String,Object> choose(List<Map<String,Object>> pool,RandomGenerator random){
  if(pool.isEmpty())throw new IllegalStateException("empty probability snapshot");
  if(pool.get(0).get("original_render")!=null)return pool.get(random.nextInt(pool.size()));
  if(pool.get(0).get("policy_id")!=null){var groups=groups(pool);int total=groups.values().stream().mapToInt(CollectionProbability::mass).sum(),pick=random.nextInt(total);for(var group:groups.values()){pick-=mass(group);if(pick<0)return group.get(random.nextInt(group.size()));}throw new IllegalStateException("invalid group snapshot");}
  double total=pool.stream().map(c->((Number)c.get("weight")).doubleValue()).mapToDouble(Double::doubleValue).sum(),pick=random.nextDouble()*total;
  for(var c:pool){pick-=((Number)c.get("weight")).doubleValue();if(pick<0)return c;}return pool.get(pool.size()-1);
 }
 static List<Map<String,Object>> probabilities(List<Map<String,Object>> pool){
  if(pool.isEmpty())return List.of();
  var groups=pool.get(0).get("policy_id")==null?null:groups(pool);
  BigDecimal total=groups==null?pool.stream().map(c->(BigDecimal)c.get("weight")).reduce(BigDecimal.ZERO,BigDecimal::add):BigDecimal.valueOf(groups.values().stream().mapToInt(CollectionProbability::mass).sum());
  return pool.stream().map(c->{BigDecimal numerator=groups==null?(BigDecimal)c.get("weight"):BigDecimal.valueOf(((Number)c.get("group_mass")).intValue());BigDecimal denominator=groups==null?total:total.multiply(BigDecimal.valueOf(groups.get(str(c,"group_code")).size()));return obj("cardId",c.get("id"),"weight",numerator.divide(groups==null?BigDecimal.ONE:BigDecimal.valueOf(groups.get(str(c,"group_code")).size()),16,RoundingMode.HALF_UP),"probability",numerator.divide(denominator,16,RoundingMode.HALF_UP),"numerator",numerator,"denominator",denominator,"group",c.get("group_code"));}).toList();
 }
}
