import type {BankLinkState} from '../../../../packages/contracts/bank-links.js'
import {apiRequest} from './http.js'
import {serverMode} from './mode.js'
const disabled:BankLinkState={available:false,provider:'UNCONFIGURED',environment:'DISABLED',transferSupported:false,accounts:[]}
export async function bankLinks(){return serverMode?(await apiRequest<BankLinkState>('/me/bank-links')).data:disabled}
export async function startBankLink(){return (await apiRequest<{authorizationUrl:string;expiresAt:string}>('/me/bank-links/start',{})).data}
export async function completeBankLink(ticket:string){return (await apiRequest<BankLinkState>('/me/bank-links/complete',{ticket})).data}
export async function selectBankAccount(accountId:string|null){return (await apiRequest<BankLinkState>('/me/bank-links/selection',{accountId})).data}
export async function unlinkBankAccount(id:string){return (await apiRequest<BankLinkState>('/me/bank-links/'+encodeURIComponent(id)+'/unlink',{})).data}
