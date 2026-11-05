package local.oripa;
import java.util.Map;

/** A UI cancellation is not evidence that a bank did not accept an earlier request. */
final class SandboxTransferSafety {
    private SandboxTransferSafety() {}
    static boolean canStop(Map<String,Object> row) {
        return row!=null&&!Boolean.TRUE.equals(row.get("stopped"))
            &&"NEW".equals(row.get("withdrawal_status"))&&"NEW".equals(row.get("deposit_status"));
    }
    static String interruptedStatus(Map<String,Object> row,boolean definiteFailureBeforeSubmission) {
        if(row==null)return "UNKNOWN";
        if("SUCCEEDED".equals(row.get("withdrawal_status")))return "DEBIT_ONLY";
        if(!"NEW".equals(row.get("withdrawal_status"))&&!"FAILED".equals(row.get("withdrawal_status")))return "UNKNOWN";
        if(!"NEW".equals(row.get("deposit_status")))return "UNKNOWN";
        return definiteFailureBeforeSubmission?"FAILED":"UNKNOWN";
    }
}
