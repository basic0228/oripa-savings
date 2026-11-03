package local.oripa.kftc.unlink;

import java.util.UUID;
import local.oripa.kftc.common.*;

/** A missing revocation contract must never be represented as successful revocation. */
public final class KftcUnlinkApi {
    public void unlink(SecretValue accessToken,SecretValue accountReference,UUID operationId) {
        KftcOperation.ACCOUNT_UNLINK.requireExecutableContract();throw KftcFailure.invalidResponse();
    }
}
