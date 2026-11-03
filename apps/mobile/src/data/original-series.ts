import {springfireSeries,springfireCards,type SpringfireCard} from './springfire.js'
import {moonharborCards,snowfortCards} from './springfire-expansions.js'
export const originalSavingAmounts:Readonly<Record<string,number>>={springfire:1000,moonharbor:5000,snowfort:10000}

export interface OriginalSeries {
  id:string;code:string;number:string;name:string;title:string;description:string;cover:string
  theme:'spring'|'moon'|'snow';headline:[string,string];intro:string;label:string;cards:readonly SpringfireCard[]
}
export const originalSeries:readonly OriginalSeries[]=[
  {...springfireSeries,code:'SF01',theme:'spring',headline:['작은 불이 모여,','다시 봄이 됩니다.'],intro:'호담의 용기, 여울의 돌봄, 솔깃의 약속.\n함께 되찾은 봄을 한 장씩 만나 보세요.',label:'첫 번째 이야기',cards:springfireCards},
  {id:'moonharbor',code:'SF02',number:'02',name:'달빛나루',title:'물결에 띄운 약속',description:'여울과 친구들이 밝힌 밤의 강, 쉰 장의 약속으로 간직하세요.',cover:'/assets/originals/moonharbor/pack-front.png',theme:'moon',headline:['달빛을 따라,','약속이 흐릅니다.'],intro:'달빛 방패의 여울과 별을 낚는 솔깃.\n꺼진 나루에 다시 등불을 띄워요.',label:'두 번째 이야기',cards:moonharborCards},
  {id:'snowfort',code:'SF03',number:'03',name:'눈꽃산성',title:'꺼지지 않는 불씨',description:'눈길을 건넌 작은 원정대, 쉰 장의 온기로 간직하세요.',cover:'/assets/originals/snowfort/pack-front.png',theme:'snow',headline:['하얀 겨울에도,','작은 불은 이어집니다.'],intro:'겨울 망토의 호담과 솔깃, 불씨를 품은 묵운.\n눈에 갇힌 산성으로 마지막 온기를 전해요.',label:'세 번째 이야기',cards:snowfortCards},
]
