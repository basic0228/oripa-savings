import type {CreateOpeningRequest,DailyRewardQuota,OpeningView} from '../../../../packages/contracts/index.js'
import type {LinkedBankAccount} from '../../../../packages/contracts/bank-links.js'
import {apiRequest} from './http.js'
export interface SandboxBankState {available:boolean;environment:'SANDBOX';realMoneyMoved:false;consentEnabled:boolean;setupRequired:boolean;accounts:LinkedBankAccount[];recipientAvailable?:boolean}
export interface BankRecipient {targetAccountId:string;bankName:string;mask:string;holderMasked:string;amountKrw:number;receivable:boolean;checkedAt:string;environment:'SANDBOX';realMoneyMoved:false}
export interface SandboxBankPreview {allowed:boolean;reason?:string;reasonCode?:string;dailyRewardQuota:DailyRewardQuota;amountKrw:number}
export const sandboxBanks=async()=>(await apiRequest<SandboxBankState>('/me/bank-sandbox')).data
export const previewSandboxBank=async(input:CreateOpeningRequest)=>(await apiRequest<SandboxBankPreview>('/me/bank-sandbox/preview',input)).data
export const readSandboxRecipient=async(input:CreateOpeningRequest)=>(await apiRequest<BankRecipient>('/me/bank-sandbox/recipient',input,{timeoutMs:35000})).data
export const submitSandboxBank=async(input:CreateOpeningRequest)=>(await apiRequest<OpeningView>('/me/bank-sandbox/openings',input)).data
export const stopSandboxBank=async(id:string)=>(await apiRequest<OpeningView>(`/me/bank-sandbox/openings/${encodeURIComponent(id)}/stop`,{})).data
