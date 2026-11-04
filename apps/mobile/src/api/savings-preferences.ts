export interface SavingsPair {source:string;target:string}
export interface SavingsPreferences {mode:'mock'|'bank';mock:SavingsPair;bank:SavingsPair}
interface Storage {getItem(key:string):string|null;setItem(key:string,value:string):void}
const empty=():SavingsPreferences=>({mode:'mock',mock:{source:'',target:''},bank:{source:'',target:''}})
const id=(v:unknown)=>typeof v==='string'&&/^[a-zA-Z0-9-]{1,80}$/.test(v)?v:''
const pair=(v:any):SavingsPair=>({source:id(v?.source),target:id(v?.target)})
export const savingsPreferencesKey=(owner:string)=>`oripa.savings.preferences.v1.${owner}`
export function readSavingsPreferences(storage:Storage,owner:string|null):SavingsPreferences{
 if(!owner)return empty()
 try{const value=storage.getItem(savingsPreferencesKey(owner));if(value){const v=JSON.parse(value);return {mode:v?.mode==='bank'?'bank':'mock',mock:pair(v?.mock),bank:pair(v?.bank)}}
 const oldBank=JSON.parse(storage.getItem(`oripa.savings.bank-pair.${owner}`)??'null');return {mode:storage.getItem(`oripa.savings.mode.${owner}`)==='bank'?'bank':'mock',mock:{source:id(storage.getItem(`oripa.server.target.v2.${owner}.source`)),target:id(storage.getItem(`oripa.server.target.v2.${owner}`))},bank:pair(oldBank)}
 }catch{return empty()}
}
export function saveSavingsPreferences(storage:Storage,owner:string,value:SavingsPreferences){if(!owner)throw Error('Member required');storage.setItem(savingsPreferencesKey(owner),JSON.stringify({mode:value.mode==='bank'?'bank':'mock',mock:pair(value.mock),bank:pair(value.bank)}))}
