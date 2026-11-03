/** Reference catalog only; these types cannot be submitted as financial pack requests. */
export interface CatalogCard {
 id:string; name:string; sourceRecordId:number; sourceProvider:string; sourceId?:string;
 cardNumber?:string; language?:string; originalRarity:string; rarity:string;
 imageUrl?:string; rightsStatus:'PENDING'; previewOnly:true
}
export interface CatalogPack { rewardPackId?:string;amountKrw?:number;id:string;name:string;sourceRecordId:number;seriesName:string;boxName:string;cardCount:number;cardsPerPack?:number;imageUrl?:string;previewOnly:true}
export interface CatalogPage<T> {items:T[];total:number;snapshotId?:string;nextCursor?:string}
export function choosePreviewId(ids:readonly string[],random:()=>number=Math.random):string|undefined {
 if(!ids.length)return undefined
 const value=random();if(!Number.isFinite(value)||value<0||value>=1)throw new Error('Invalid preview random input')
 return ids[Math.floor(value*ids.length)]
}
