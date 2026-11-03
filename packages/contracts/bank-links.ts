export interface LinkedBankAccount {
 id:string;bankCode:string;bankName:string;label:string;mask:string;
 status:'ACTIVE'|'REVOKING'|'EXPIRED';selected:boolean;depositCapability:'UNKNOWN';
}
export interface BankLinkState {
 available:boolean;provider:string;environment:'DISABLED'|'TEST'|'SANDBOX'|'READ_ONLY';
 transferSupported:false;selectedAccountId?:string;accounts:LinkedBankAccount[];
}
