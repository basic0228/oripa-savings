package local.oripa;

import org.junit.jupiter.api.Test;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.io.Resources;
import static org.junit.jupiter.api.Assertions.*;

class MapperTest {
  @Test void mapperXmlParsesWithoutDatabase() throws Exception {
    Configuration config = new Configuration();
    try (var stream = Resources.getResourceAsStream("mapper/Ledger.xml")) {
      new XMLMapperBuilder(stream, config, "mapper/Ledger.xml", config.getSqlFragments()).parse();
    }
    assertTrue(config.hasStatement("Ledger.newOpening"));
    assertTrue(config.hasStatement("Ledger.claim"));
    assertTrue(config.hasStatement("Ledger.grantInsert"));
  }
}
