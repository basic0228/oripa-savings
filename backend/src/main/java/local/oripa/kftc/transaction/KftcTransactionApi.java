package local.oripa.kftc.transaction;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.ResolverStyle;
import java.util.*;
import com.fasterxml.jackson.databind.JsonNode;
import local.oripa.kftc.common.*;
import local.oripa.kftc.http.*;

public final class KftcTransactionApi {
    public enum Direction { A, I, O }
    public enum Order { A, D }
    private final KftcTransport transport;
    public KftcTransactionApi(KftcTransport transport) { this.transport=transport; }
    public record Search(SecretValue reference,String transactionId,String requestedAt,Direction direction,
        LocalDate fromDate,LocalTime fromTime,LocalDate toDate,LocalTime toTime,Order order,String previousTrace) {
        public Search {
            if(reference==null||fromDate==null||toDate==null||direction==null||order==null||fromDate.isAfter(toDate)
                ||(fromTime==null)!=(toTime==null)||fromDate.equals(toDate)&&fromTime!=null&&fromTime.isAfter(toTime))throw KftcFailure.invalidRequest();
            KftcValues.fintech(reference.reveal());KftcValues.transactionId(transactionId);KftcValues.dateTime(requestedAt);
            if(previousTrace!=null)KftcValues.pattern(previousTrace,"[A-Za-z0-9]{1,20}");
        }
        @Override public String toString() { return "KftcTransactionSearch[REDACTED]"; }
    }
    public KftcRequest prepare(SecretValue token,Search search) {
        var fields=new LinkedHashMap<String,Object>();fields.put("bank_tran_id",search.transactionId());
        fields.put("fintech_use_num",search.reference().reveal());fields.put("inquiry_type",search.direction().name());
        fields.put("inquiry_base",search.fromTime()==null?"D":"T");fields.put("from_date",KftcValues.date(search.fromDate()));
        fields.put("to_date",KftcValues.date(search.toDate()));fields.put("sort_order",search.order().name());fields.put("tran_dtime",search.requestedAt());
        if(search.fromTime()!=null){fields.put("from_time",KftcValues.time(search.fromTime()));fields.put("to_time",KftcValues.time(search.toTime()));}
        if(search.previousTrace()!=null)fields.put("befor_inquiry_trace_info",search.previousTrace());
        return KftcRequest.query(KftcOperation.TRANSACTIONS,fields,token);
    }
    public Page read(SecretValue token,Search search) {
        JsonNode body=transport.send(prepare(token,search));KftcResponses.bankSuccess(body);
        KftcResponses.matches(body,"bank_tran_id",search.transactionId());KftcResponses.matches(body,"fintech_use_num",search.reference().reveal());
        String count=KftcResponses.text(body,"page_record_cnt",2),next=KftcResponses.text(body,"next_page_yn",1);
        if(!count.matches("[0-9]{1,2}")||!Set.of("Y","N").contains(next))throw KftcFailure.invalidResponse();
        JsonNode rows=body.get("res_list");int size=Integer.parseInt(count);
        if(size>25||rows==null||!rows.isArray()||rows.size()!=size)throw KftcFailure.invalidResponse();
        var entries=new ArrayList<Entry>();
        try {
            for(JsonNode row:rows) {
                String direction=KftcResponses.text(row,"inout_type",8);
                if(!Set.of("입금","출금").contains(direction))throw KftcFailure.invalidResponse();
                long amount=KftcResponses.amount(row,"tran_amt");if(amount<0)throw KftcFailure.invalidResponse();
                entries.add(new Entry(LocalDate.parse(KftcResponses.text(row,"tran_date",8),DateTimeFormatter.BASIC_ISO_DATE),
                    LocalTime.parse(KftcResponses.text(row,"tran_time",6),DateTimeFormatter.ofPattern("HHmmss").withResolverStyle(ResolverStyle.STRICT)),direction,
                    KftcResponses.text(row,"tran_type",40),KftcResponses.text(row,"print_content",100),amount,KftcResponses.amount(row,"after_balance_amt")));
            }
        } catch(DateTimeException e) { throw KftcFailure.invalidResponse(); }
        String trace=KftcResponses.optionalText(body,"befor_inquiry_trace_info",20);
        if(next.equals("Y")&&trace.isBlank())throw KftcFailure.invalidResponse();
        return new Page(List.copyOf(entries),next.equals("Y"),trace,KftcResponses.amount(body,"balance_amt"));
    }
    public record Entry(LocalDate date,LocalTime time,String direction,String type,String description,long amountKrw,long balanceAfterKrw) {
        @Override public String toString() { return "KftcTransaction[REDACTED]"; }
    }
    public record Page(List<Entry> entries,boolean hasNext,String nextTrace,long balanceKrw) {
        @Override public String toString() { return "KftcTransactionPage[count="+entries.size()+", hasNext="+hasNext+"]"; }
    }
}
