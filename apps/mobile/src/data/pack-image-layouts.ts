import layouts from './pack-image-layouts.json'
export type PackImageRegion=[number,number,number,number]
export interface PackImageLayout {width:number;height:number;regions:PackImageRegion[];named?:Record<string,PackImageRegion[]>}
const registry=layouts as unknown as Record<string,PackImageLayout>
export function packImageLayout(url?:string,name?:string){
 const layout=url?registry[url]:undefined
 if(!layout)return undefined
 const regions=(name&&layout.named?.[name])||layout.regions
 const x=Math.min(...regions.map(r=>r[0])),y=Math.min(...regions.map(r=>r[1]))
 const right=Math.max(...regions.map(r=>r[2])),bottom=Math.max(...regions.map(r=>r[3]))
 return {...layout,regions,viewBox:`${x} ${y} ${right-x} ${bottom-y}`}
}
