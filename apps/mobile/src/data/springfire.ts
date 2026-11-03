export interface SpringfireCard {
  id: string
  name: string
  role: string
  rarity: 'N' | 'R' | 'SR' | 'UR'
  color: string
  scene: string
  image?: string
  viewBox?: string
  sheetWidth?: number
  sheetHeight?: number
  team?: boolean
  symbol?: 'seed'
  category?: string
  theme?: 'spring' | 'moon' | 'snow'
  seriesName?: string
  seriesTitle?: string
  seriesNumber?: string
  scenePosition?: string
  sceneSize?: string
  quote: string
  story: string
}
const root = '/assets/originals/springfire/'
export const springfireSeries = {
  id: 'springfire', name: '봄불 원정대', title: '다시 나누는 봄', number: '01',
  description: '작은 장수들이 되찾은 봄, 쉰 장의 이야기로 간직하세요.',
  cover: root + 'pack-front.png',
}
const firstCards: SpringfireCard[] = [
  {id:'SF01-001',name:'호담',role:'앞장서는 작은 용기',rarity:'N',color:'#a3492f',scene:'forest.webp',image:'characters.webp',viewBox:'0 0 308 360',quote:'이제 혼자 무섭지는 않아.',story:'붉은 목도리를 두른 호담. 친구들과 나란히 서는 법을 배웠어요.'},
  {id:'SF01-002',name:'여울',role:'함께 여는 물길',rarity:'N',color:'#356b65',scene:'river.webp',image:'characters.webp',viewBox:'0 370 312 280',quote:'길을 함께 열 수 있구나.',story:'둥근 방패로 친구를 지키는 여울. 돌봄의 불을 다시 나눠요.'},
  {id:'SF01-003',name:'솔깃',role:'약속을 잇는 별빛',rarity:'N',color:'#565480',scene:'garden.webp',image:'characters.webp',viewBox:'0 665 318 260',quote:'다음 길을 걷는 친구에게.',story:'작은 활과 커다란 약속을 지닌 솔깃. 돌아갈 길의 불빛이 되어 줘요.'},
  {id:'SF01-004',name:'돌아온 본불',role:'모두에게 닿는 온기',rarity:'R',color:'#9d712d',scene:'forest.webp',image:'characters.webp',viewBox:'974 935 280 319',quote:'작은 불을 다시 나누자.',story:'작은 등불 하나가 세 나라의 길을 이어 줘요. 함께 지켜 낸 봄의 시작.'},
  {id:'SF01-005',name:'금빛 가지 파수꾼',role:'기억을 지키는 친구',rarity:'SR',color:'#697348',scene:'garden.webp',image:'guardian.webp',quote:'기억은 길이 되어 남아요.',story:'그을음의 매듭을 풀고 다시 만난 파수꾼. 잎새마다 약속이 반짝여요.'},
  {id:'SF01-006',name:'묵운',role:'다시 믿는 마음',rarity:'SR',color:'#565569',scene:'garden.webp',image:'mukwoon.webp',quote:'이제 불이 갈 곳을 함께 지키겠다.',story:'작은 호롱을 품은 연기 정령. 혼자 가두었던 봄을 세상에 돌려줘요.'},
]
type Art=Pick<SpringfireCard,'image'|'viewBox'|'sheetWidth'|'sheetHeight'|'team'|'symbol'>
const hero=(row:number,pose=0):Art=>{
  const rows=[[0,360],[370,280],[665,260]],cols=[[0,308,620,960],[0,312,628,975],[0,318,628,975]]
  const x=cols[row]![pose]!,next=cols[row]![pose+1]??1254
  return {image:'characters.webp',viewBox:`${x} ${rows[row]![0]} ${next-x} ${rows[row]![1]}`}
}
const tile=(image:string,col:number,row:number):Art=>({image,viewBox:`${col*443.5} ${row*443.5} 443.5 443.5`,sheetWidth:1774,sheetHeight:887})
const lantern:Art={image:'characters.webp',viewBox:'974 935 280 319'},stone:Art={image:'characters.webp',viewBox:'625 935 349 319'}
const turtle=tile('river-props.webp',1,0),turtleLit=tile('river-props.webp',2,0),star=tile('royal-props.webp',0,0),bowl=tile('royal-props.webp',3,1),lotus=tile('river-props.webp',3,1)
type Design=[string,SpringfireCard['rarity'],string,Art,string,string]
function group(category:string,color:string,designs:Design[]):Omit<SpringfireCard,'id'>[]{return designs.map(([name,rarity,scene,art,quote,story])=>({name,rarity,scene,color,category,role:category,quote,story,...art}))}
// Existing game art is composed into individually named scenes and poses.
// This is a 50-design collection, not 50 independently generated illustrations.
const more:Omit<SpringfireCard,'id'>[]=[
 ...group('작은 장수들','#a3492f',[
  ['첫걸음의 호담','N','trail.webp',hero(0,1),'친구들도 바로 뒤에 있지?','안개 낀 산길의 첫걸음. 창끝보다 마음이 먼저 길을 열어요.'],
  ['봉화 앞의 호담','R','background.webp',hero(0,2),'봉화가 모두를 불러 줄 거야.','다시 켜진 불빛을 바라보며 혼자 앞서던 걸음을 잠시 멈춰요.'],
  ['봄을 맞는 호담','SR','village.webp',hero(0),'오늘은 같이 쉬어 가자.','갑옷에 꽃잎이 내려앉아요. 평화로운 마을에도 작은 용기가 자라요.'],
  ['나루를 지키는 여울','N','river.webp',hero(1,1),'가장 가까운 위험부터 막자.','멈춘 나룻배와 기다리는 사람들. 방패 너머로 물길을 살펴요.'],
  ['물길을 여는 여울','R','sluice.webp',hero(1,2),'내가 전부 지키지 않아도.','혼자 지키려던 마음에 친구들이 들어와요. 굳게 닫힌 수문이 열려요.'],
  ['쉼터의 여울','SR','mountain.webp',hero(1),'여기에는 네 자리도 있어.','세 길이 만나는 쉼터. 늦게 도착한 친구를 위해 자리를 비워 두어요.'],
  ['솔숲의 솔깃','N','pine.webp',hero(2,1),'같이 돌아오면 되지.','솔잎 사이로 길을 살피는 눈. 길을 잘못 들어도 함께라면 괜찮아요.'],
  ['약속을 잇는 솔깃','R','garden.webp',hero(2,2),'고향의 불빛을 기억해.','기록 정원의 오래된 약속을 따라 한 발의 빛을 보내요.'],
  ['별등 아래 솔깃','SR','pine.webp',hero(2),'약속은 불빛으로 남아.','저녁 솔숲에 별등이 켜져요. 작은 새의 약속은 멀리까지 닿아요.'],
 ]),
 ...group('동료와 수호자','#5e7050',[
  ['작은 그을음','N','forest.webp',{image:'characters.webp',viewBox:'0 935 312 319'},'아직 꺼지지 않은 마음.','숲의 그림자에 숨어 있던 작은 그을음. 따뜻한 빛을 바라봐요.'],
  ['이끼 돌친구','N','trail.webp',{image:'characters.webp',viewBox:'312 935 313 319'},'돌 틈에도 봄은 와요.','꽃 한 송이를 머리에 얹고 산길을 지키는 조그만 돌친구예요.'],
  ['문지기 돌장군','R','background.webp',stone,'이 문 너머에도 친구가 있어.','묵직한 갑옷 안에는 오래된 마음. 그을음의 매듭을 풀어 주세요.'],
  ['나루의 청동거북','N','river.webp',turtle,'천천히 흐르는 물처럼.','청동 등껍질을 이고 쉬는 수호자. 멈춘 물길의 소리를 듣고 있어요.'],
  ['불을 되찾은 거북','R','sluice.webp',turtleLit,'물길에도 온기가 돌아와.','매듭이 풀리고 등불이 켜져요. 무거운 수문을 다시 움직일 시간이에요.'],
  ['마을에 온 작은 묵운','R','village.webp',{image:'mukwoon.webp'},'다시 나눌 수 있어서.','세 나라의 불빛을 바라보는 작은 정령. 이제 돌아갈 마을이 생겼어요.'],
 ]),
 ...group('탐험의 길','#5d7657',[
  ['잠든 숲','N','forest.webp',{},'마지막 잔불이 기다리는 곳.','원정대의 첫 번째 길. 나뭇잎 사이로 작은 불빛이 새어 나와요.'],
  ['봉화 아래 샛길','N','trail.webp',{},'돌아가는 길도 길이니까.','무너진 길 옆의 작은 샛길. 멀리서 봉화가 길손을 불러요.'],
  ['안개 성문','N','background.webp',{},'닫힌 문 앞에서 함께 서다.','오래된 성벽 위로 아침 안개가 흘러요. 문 너머의 마을을 떠올려요.'],
  ['연꽃 나루','N','river.webp',{},'건너편에도 불을 전해요.','연꽃과 갈대가 쉬어 가는 강가. 배 한 척이 두 마을을 이어요.'],
  ['물길의 수문','N','sluice.webp',{},'머물렀던 물이 다시 흐른다.','청동과 돌로 쌓은 수문. 작은 손들이 함께 오래된 물길을 열어요.'],
  ['별솔 숲','N','pine.webp',{},'솔잎 사이에 남겨 둔 약속.','황금빛 저녁이 내리는 솔숲. 바람이 지나간 자리에 별빛이 머물러요.'],
  ['기록 정원','N','garden.webp',{},'잊지 않으려 적어 둔 마음.','기와지붕과 은행나무 아래에서 세 나라의 기억을 다시 읽어요.'],
  ['세 길의 쉼터','N','mountain.webp',{},'어느 길로 와도 만날 수 있어.','서로 다른 세 길이 만나는 산마루. 새로 온 친구도 잠시 쉬어 가요.'],
  ['봄그릇 성소','R','bowl.webp',{},'불을 가두던 그릇을 넘어.','산꼭대기의 큰 돌그릇. 이제 봄불이 세상으로 돌아갈 차례예요.'],
  ['등불이 돌아온 마을','R','village.webp',{},'집집마다 다른 빛, 같은 봄.','세 나라의 작은 집과 꽃길. 함께 지켜 낸 평범한 저녁이에요.'],
 ]),
 ...group('불빛과 유물','#9d712d',[
  ['별등','N','pine.webp',star,'별 하나를 길 위에 두고.','나뭇가지 끝의 작은 별. 어두운 길에서 다음 걸음을 알려 줘요.'],
  ['산북 기록석','N','mountain.webp',tile('royal-props.webp',1,0),'산은 발걸음을 기억해.','산과 북이 새겨진 오래된 돌. 작은 장수들의 용기를 기록해요.'],
  ['물방울 기록석','N','river.webp',tile('royal-props.webp',2,0),'물은 손길을 기억해.','작은 물방울이 머무는 돌그릇. 건너편을 돌보는 마음이 고여요.'],
  ['별종 기록석','N','garden.webp',tile('royal-props.webp',3,0),'약속은 소리가 되어.','별무늬와 작은 종이 달린 기록석. 다시 만날 날을 기다려요.'],
  ['씨앗 매듭','N','garden.webp',{symbol:'seed'},'작은 씨앗에 내일을 묶어.','단단한 매듭 안에서 빛나는 씨앗. 나누어 심을 봄을 품고 있어요.'],
  ['본불 그릇','R','bowl.webp',bowl,'담아 두기보다 나누기.','꺼지지 않는 봄을 품은 그릇. 불은 나눌 때 더 멀리 닿아요.'],
  ['연꽃 길등','N','river.webp',lotus,'물 위에도 길은 생겨요.','연꽃 모양으로 피어난 작은 불. 나룻배가 돌아올 길을 밝혀요.'],
  ['강가의 짐 꾸러미','N','river.webp',tile('river-props.webp',1,1),'누군가의 하루를 건져 올리다.','강가에서 되찾은 작은 짐. 기다리던 주인에게 돌려주어요.'],
  ['나루의 작은 배','N','river.webp',tile('river-props.webp',0,0),'다음 친구도 함께 타요.','물길이 열리면 떠날 나룻배. 등불 하나와 빈자리를 싣고 있어요.'],
 ]),
 ...group('함께한 순간','#655b76',[
  ['숲 끝의 길등','N','forest.webp',lantern,'세 번째 불빛이 길을 열다.','숲의 마지막 길등을 밝혔어요. 잔불은 이제 산성 쪽을 가리켜요.'],
  ['성문 앞 등불 수비','N','background.webp',hero(0,2),'우리 뒤에는 불빛이 있어.','세 장수가 같은 등불을 지켜요. 작은 불 주변으로 용기가 모여요.'],
  ['열린 수문','N','sluice.webp',tile('river-props.webp',0,1),'기다리던 흐름이 돌아와.','멈추었던 손잡이가 움직여요. 마른 물길에 다시 봄이 흘러요.'],
  ['되찾은 돌장군','R','background.webp',stone,'작은 불을 지키는 이들이여.','그을음이 걷힌 성문 앞. 오래된 문지기가 원정대에게 길을 내줘요.'],
  ['물길에 남긴 온기','R','river.webp',turtleLit,'다음 배가 길을 잃지 않도록.','거북의 등불과 연꽃 길등이 강 위에 나란히 비쳐요.'],
  ['기록을 잇는 밤','R','pine.webp',star,'잊힌 약속에 다시 불을 켜다.','별등 아래서 세 나라의 기록을 맞추어요. 어제의 마음이 내일로 이어져요.'],
  ['두려움의 매듭','R','bowl.webp',{image:'mukwoon.webp'},'무서운 마음도 함께 나눠.','혼자 지키려던 두려움이 매듭이 되었어요. 친구들과 하나씩 풀어 가요.'],
  ['봄불을 놓아 주다','R','bowl.webp',bowl,'불이 가야 할 곳으로.','붙잡던 봄불을 세상에 놓아주어요. 세 나라의 밤이 천천히 밝아져요.'],
  ['세 나라의 불빛','R','village.webp',lotus,'서로 다른 창문에 같은 온기.','산마루와 물여울, 별솔의 집마다 등불이 켜져요. 봄은 함께 돌아와요.'],
  ['다시 나누는 봄','UR','village.webp',{team:true},'작은 불이 모여, 다시 봄이 됩니다.','호담과 여울, 솔깃이 함께 지켜 낸 봄. 다음 원정대에게 이 불빛을 전해요.'],
 ]),
]
export const springfireCards:readonly SpringfireCard[]=[...firstCards.map(card=>({...card,category:card.id.endsWith('004')?'불빛과 유물':card.id.endsWith('005')||card.id.endsWith('006')?'동료와 수호자':'작은 장수들'})),...more].map((card,index)=>({...card,id:`SF01-${String(index+1).padStart(3,'0')}`}))
export const springfireCategories=[...new Set(springfireCards.map(card=>card.category!))]
