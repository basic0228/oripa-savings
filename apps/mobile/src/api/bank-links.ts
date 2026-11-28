import type {BankLinkState,BankBalance,BankTransactionPage,BankTransactionQuery,BankRegistration} from '../../../../packages/contracts/bank-links.js'
import {apiRequest} from './http.js'
import {serverMode} from './mode.js'
const disabled:BankLinkState={available:false,queriesAvailable:false,provider:'UNCONFIGURED',environment:'DISABLED',transferSupported:false,accounts:[]}
export async function bankLinks(){return serverMode?(await apiRequest<BankLinkState>('/me/bank-links')).data:disabled}
export async function refreshBankLinks(){return (await apiRequest<BankLinkState>('/me/bank-links/refresh',{},{timeoutMs:15000})).data}
export async function renewBankLink(){return (await apiRequest<BankLinkState>('/me/bank-links/renew',{},{timeoutMs:25000})).data}
export async function readBankRegistration(id:string){return (await apiRequest<BankRegistration>('/me/bank-links/'+encodeURIComponent(id)+'/registration',{},{timeoutMs:15000})).data}
export async function startBankLink(){return (await apiRequest<{authorizationUrl:string;expiresAt:string}>('/me/bank-links/start',{})).data}
export async function startBankConsent(id:string){return (await apiRequest<{authorizationUrl:string;expiresAt:string}>('/me/bank-links/'+encodeURIComponent(id)+'/consent',{})).data}
export async function completeBankLink(ticket:string){return (await apiRequest<BankLinkState>('/me/bank-links/complete',{ticket},{timeoutMs:25000})).data}
export async function selectBankAccount(accountId:string|null){return (await apiRequest<BankLinkState>('/me/bank-links/selection',{accountId})).data}
export async function unlinkBankAccount(id:string){return (await apiRequest<BankLinkState>('/me/bank-links/'+encodeURIComponent(id)+'/unlink',{},{timeoutMs:25000})).data}
export async function readBankBalance(id:string){return (await apiRequest<BankBalance>('/me/bank-links/'+encodeURIComponent(id)+'/balance',{}, {timeoutMs:15000})).data}
export async function readBankTransactions(id:string,query:BankTransactionQuery){return (await apiRequest<BankTransactionPage>('/me/bank-links/'+encodeURIComponent(id)+'/transactions',query,{timeoutMs:15000})).data}
