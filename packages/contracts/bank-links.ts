export interface LinkedBankAccount {
 id:string;bankCode:string;bankName:string;label:string;mask:string;
 status:'ACTIVE'|'REVOKING'|'EXPIRED';selected:boolean;depositCapability:'UNKNOWN';
 numberDisplayReady?:boolean;
 transferAgreed?:boolean;
}
export interface BankLinkState {
 available:boolean;queriesAvailable:boolean;provider:string;environment:'DISABLED'|'TEST'|'SANDBOX'|'READ_ONLY';
 transferSupported:false;selectedAccountId?:string;accounts:LinkedBankAccount[];
 refreshAvailable?:boolean;
 transferConsentEnabled?:boolean;
}
export interface BankBalance {accountId:string;balanceKrw:number;availableKrw:number;bankName:string;productName:string;accountType:string;checkedAt:string}
export interface BankTransaction {date:string;time:string;direction:'입금'|'출금';type:string;description:string;amountKrw:number;balanceAfterKrw:number}
export interface BankTransactionPage {accountId:string;items:BankTransaction[];nextCursor?:string;checkedAt:string}
export interface BankTransactionQuery {fromDate:string;toDate:string;direction:'A'|'I'|'O';cursor?:string}
