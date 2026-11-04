package local.oripa.kftc.transfer;

import local.oripa.kftc.common.*;

public final class TransferFields {
    private TransferFields() {}
    public record ContractAccount(String type,SecretValue number) {
        public ContractAccount {
            KftcValues.pattern(type,"[NC]");KftcValues.pattern(number.reveal(),"[A-Za-z0-9]{1,16}");
        }
        @Override public String toString() { return "ContractAccount[REDACTED]"; }
    }
    public record Customer(String name,String memberNumber,String purpose,SecretValue fintech) {
        public Customer(String name,String memberNumber,String purpose){this(name,memberNumber,purpose,null);}
        public Customer { KftcValues.text(name,20);KftcValues.pattern(memberNumber,"[A-Za-z0-9]{1,20}");KftcValues.pattern(purpose,"[A-Z]{2}");if(fintech!=null)KftcValues.fintech(fintech.reveal()); }
        @Override public String toString() { return "TransferCustomer[REDACTED]"; }
    }
}
