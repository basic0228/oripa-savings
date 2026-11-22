<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import OriginalSeriesShelf from '../components/OriginalSeriesShelf.vue'
import { apiRequest } from '../api/http.js'
import { userMessage } from '../api/ux-copy.js'
type Row={rank:number;nickname:string;points:number}
type Board={available:boolean;items:Row[];nextCursor?:string}
const board=ref<Board>(),boardError=ref(''),boardBusy=ref(false)
let request=0,disposed=false
async function loadBoard(cursor?:string){
 const before=++request
 board.value=undefined;boardError.value='';boardBusy.value=true
 try {
  const {data}=await apiRequest<Board>('/collectors/today'+(cursor?'?cursor='+encodeURIComponent(cursor):''))
  if(!disposed&&before===request)board.value={available:data.available,nextCursor:data.nextCursor,items:data.items.map(({rank,nickname,points})=>({rank,nickname,points}))}
 } catch(e){if(!disposed&&before===request)boardError.value=userMessage(e)}
 finally{if(!disposed&&before===request)boardBusy.value=false}
}
onMounted(()=>{void loadBoard()})
onBeforeUnmount(()=>{disposed=true;++request})
</script>

<template>
 <section class="collector-page">
  <header class="v16-menu-intro binder-page binding-top"><h1>오늘의 콜렉터</h1><p>오늘 받은 카드의 포인트를 합산해요.<br/>같은 점수는 공동 순위예요.</p></header>
  <section class="collector-panel binder-page" aria-labelledby="collector-board-title" :aria-busy="boardBusy">
   <h2 id="collector-board-title">오늘 순위</h2>
   <p v-if="boardBusy" role="status">순위를 확인하고 있어요.</p>
   <template v-else-if="boardError"><p role="alert">{{boardError}}</p><button class="secondary" type="button" @click="loadBoard()">다시 불러오기</button></template>
   <p v-else-if="board&&!board.available">아직 오늘의 콜렉터를 이용할 수 없어요.</p>
   <template v-else-if="board?.available">
    <div v-if="!board.items.length" class="collector-empty-board">
     <div class="collector-empty-mock" aria-hidden="true" inert>
      <div class="collector-empty-row collector-empty-head"><span>순위</span><span>프로필</span><span>닉네임</span><span>점수</span><span>도감 구경가기</span></div>
      <div v-for="n in 3" :key="n" class="collector-empty-row">
       <span><i class="mock-rank"/></span><span><i class="mock-avatar"/></span><span><i class="mock-nickname"/></span><span><i class="mock-points"/></span><span><i class="mock-binder"/></span>
      </div>
     </div>
     <p class="collector-empty" role="status">오늘은 아직 순위가 없어요</p>
    </div>
    <template v-else>
     <p v-if="board.items.length>5" id="collector-scroll-hint" class="collector-scroll-hint">아래로 스크롤하면 더 많은 순위를 볼 수 있어요.</p>
     <div class="collector-table-window" :class="{'is-scrollable':board.items.length>5}" :tabindex="board.items.length>5?0:undefined" :role="board.items.length>5?'region':undefined" :aria-labelledby="board.items.length>5?'collector-board-title':undefined" :aria-describedby="board.items.length>5?'collector-scroll-hint':undefined">
      <table aria-label="오늘의 콜렉터 순위">
       <thead><tr><th scope="col">순위</th><th scope="col">공개 닉네임</th><th scope="col">점수</th></tr></thead>
       <tbody><tr v-for="item in board.items" :key="item.nickname"><td><span>{{item.rank}}위</span></td><td><span class="collector-nickname" :title="item.nickname">{{item.nickname}}</span></td><td><span>{{item.points}}점</span></td></tr></tbody>
      </table>
     </div>
    </template>
    <div class="collector-actions"><button class="secondary" type="button" @click="loadBoard()">첫 페이지 / 새로고침</button><button v-if="board.nextCursor" class="secondary" type="button" @click="loadBoard(board.nextCursor)">다음 순위 더 보기</button></div>
   </template>
  </section>

  <section class="collector-panel collector-promotion binder-page" aria-labelledby="collector-promotion-title">
   <p class="eyebrow">티끌 모아 도감</p>
   <h2 id="collector-promotion-title">오리지널 팩 소개</h2>
   <OriginalSeriesShelf/>
  </section>
 </section>
</template>
<style scoped>
.collector-page{display:grid;gap:14px;min-width:0;padding-block-end:20px}
.collector-page .v16-menu-intro{margin-block-end:0}
.collector-panel{min-width:0;margin-inline:8px 0;padding:clamp(15px,4.7vw,26px);overflow-wrap:anywhere;color:var(--ui-ink)}
.collector-panel h2{margin-block:0 8px;font:400 clamp(22px,5.8vw,30px)/1.2 var(--display-face)}
.collector-panel p{margin-block:7px;color:var(--ui-muted);line-height:1.55;font-size:14px}
/* Decorative preview only: no ranking data, visible identities or link targets. */
.collector-empty-board{display:grid;place-items:center;min-inline-size:0;isolation:isolate;overflow:hidden;border:1px solid var(--ui-border);border-radius:14px;background:#f2f5f6}
.collector-empty-mock,.collector-panel .collector-empty{grid-area:1/1}
.collector-empty-mock{justify-self:stretch;min-inline-size:0;padding:5px 8px 8px;filter:blur(2px);opacity:.62;pointer-events:none;user-select:none}
.collector-empty-row{display:grid;grid-template-columns:minmax(0,.57fr) minmax(0,.72fr) minmax(0,1.14fr) minmax(0,.55fr) minmax(0,1.3fr);align-items:center;gap:3px;min-block-size:30px;border-top:1px solid var(--ui-border)}
.collector-empty-row>span{display:grid;place-items:center;min-inline-size:0}
.collector-empty-head{border-top:0;color:#39556b;font-size:clamp(8px,2.6vw,12px);line-height:1.2;text-align:center;word-break:keep-all}
.collector-empty-row i{display:block;inline-size:min(72%,45px);block-size:8px;border-radius:999px;background:#8fa9be}
.collector-empty-row .mock-avatar{inline-size:16px;block-size:16px;background:#a1b8ca}
.collector-empty-row .mock-binder{inline-size:min(80%,58px);block-size:12px;background:#b3c9d9}
.collector-panel .collector-empty{z-index:1;margin:0;padding:7px 13px;border-radius:999px;background:#fffdf7;border:1px solid #e7d9bb;color:var(--ui-ink);font-weight:700;text-align:center}
@media(forced-colors:active){.collector-empty-mock{visibility:hidden}}
.collector-panel table{width:100%;table-layout:fixed;border-collapse:collapse}
.collector-table-window{--rank-head:38px;--rank-row:48px;min-width:0}
.collector-table-window.is-scrollable{max-block-size:calc(var(--rank-head) + 5 * var(--rank-row));overflow:auto}
.collector-table-window:focus-visible{outline:2px solid #3c5e80;outline-offset:3px;border-radius:5px}
.collector-panel th,.collector-panel td{box-sizing:border-box;text-align:left;padding:0 5px;box-shadow:inset 0 -1px var(--ui-border);font-size:clamp(11px,3.4vw,14px)}
.collector-panel th{block-size:var(--rank-head);background:var(--ui-surface)}
.collector-panel td{block-size:var(--rank-row)}
.collector-table-window.is-scrollable th{position:sticky;inset-block-start:0;z-index:1}
.collector-panel td>span{display:-webkit-box;overflow:hidden;overflow-wrap:anywhere;-webkit-line-clamp:2;-webkit-box-orient:vertical;line-height:1.25}
.collector-panel .collector-scroll-hint{font-size:12px}
.collector-promotion :deep(.original-series-shelf){margin-block-end:0}
.collector-promotion :deep(.original-series-link){padding:clamp(9px,2.8vw,16px);gap:clamp(7px,2.2vw,14px)}
.collector-panel th:nth-child(2){width:46%}
.collector-panel :is(th,td):last-child{text-align:right;font-variant-numeric:tabular-nums}
.collector-actions{display:flex;flex-wrap:wrap;gap:8px;margin-top:12px}
.collector-actions button,.collector-panel>button{width:auto;margin:0;min-height:44px}
.collector-panel :is(input,button):focus-visible{outline:2px solid #3c5e80;outline-offset:2px}
</style>
