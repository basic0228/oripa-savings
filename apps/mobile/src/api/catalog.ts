import {apiRequest} from './http.js'
import {serverMode} from './mode.js'
import type {CatalogCard,CatalogPack,CatalogPage} from '../../../../packages/contracts/catalog.js'
export {choosePreviewId} from '../../../../packages/contracts/catalog.js'
export type PreviewPool={ids:string[];originalsOnly?:boolean}
export async function previewOptions():Promise<PreviewPool> {return serverMode?(await apiRequest<PreviewPool>('/catalog/preview-pool')).data:{ids:[]}}
export async function previewPool():Promise<string[]> {return (await previewOptions()).ids}
export async function catalogCard(id:string):Promise<CatalogCard> {return (await apiRequest<CatalogCard>(`/catalog/cards/${encodeURIComponent(id)}`)).data}
export async function catalogPack(id:string):Promise<CatalogPack> {return (await apiRequest<CatalogPack>(`/catalog/packs/${encodeURIComponent(id)}`)).data}
export async function catalogPage(kind:'cards'|'packs',filters:Record<string,string>):Promise<CatalogPage<CatalogCard|CatalogPack>> {
 if(!serverMode)return {items:[],total:0}
 const query=new URLSearchParams({...filters,limit:'24'});return (await apiRequest<CatalogPage<CatalogCard|CatalogPack>>(`/catalog/${kind}?${query}`)).data
}
export async function catalogFilters():Promise<{rarities:string[];languages:string[]}> {return serverMode?(await apiRequest<{rarities:string[];languages:string[]}>('/catalog/filters')).data:{rarities:[],languages:[]}}
