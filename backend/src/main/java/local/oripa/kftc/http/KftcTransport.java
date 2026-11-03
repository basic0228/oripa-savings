package local.oripa.kftc.http;

import com.fasterxml.jackson.databind.JsonNode;

@FunctionalInterface
public interface KftcTransport { JsonNode send(KftcRequest request); }
