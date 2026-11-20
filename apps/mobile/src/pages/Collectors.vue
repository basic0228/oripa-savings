<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { apiRequest } from '../api/http.js'
import { userMessage } from '../api/ux-copy.js'
type Row={rank:number;nickname:string;points:number}
type Board={available:boolean;items:Row[];nextCursor?:string}
type Profile={available:boolean;participating:boolean;nickname:string|null}
const board=ref<Board>(),profile=ref<Profile>(),nickname=ref(''),consent=ref(false)
const boardError=ref(''),profileError=ref(''),notice=ref('')
const boardBusy=ref(false),profileBusy=ref(false),saving=ref(false)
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
function install(data:Profile){profile.value=data;nickname.value=data.participating?data.nickname??'':'';consent.value=false}
async function loadProfile(){
 if(profileBusy.value||saving.value)return
 profileBusy.value=true;profileError.value=''
 try{const {data}=await apiRequest<Profile>('/me/collector-profile');if(!disposed)install(data)}
 catch(e){if(!disposed)profileError.value=userMessage(e)}
 finally{if(!disposed)profileBusy.value=false}
}
async function save(participating:boolean){
 if(saving.value||!profile.value?.available||(participating&&!profile.value.participating&&!consent.value))return
 const name=nickname.value.trim().normalize('NFC')
 profileError.value='';notice.value=''
 if(participating&&!/^(?=.*[가-힣A-Za-z])[가-힣A-Za-z0-9][가-힣A-Za-z0-9 _-]{1,15}$/.test(name)){
  profileError.value='공개 닉네임은 한글 또는 영문을 포함해 2~16자로 입력해 주세요.';return
 }
 saving.value=true; ++request; board.value=undefined
 try{
  const {data}=await apiRequest<Profile>('/me/collector-profile',{participating,nickname:participating?name:null})
  if(!disposed){install(data);notice.value=data.participating?'순위 공개 설정을 저장했어요.':'순위 공개를 껐어요.'}
 }catch(e){if(!disposed){profile.value=undefined;profileError.value=userMessage(e)}}
 finally{if(!disposed){saving.value=false;void loadBoard()}}
}
onMounted(()=>{void loadBoard();void loadProfile()})
onBeforeUnmount(()=>{disposed=true;++request})
</script>

<template>
 <section class="collector-page">
  <header class="v16-menu-intro binder-page binding-top"><h1>오늘의 콜렉터</h1><p>한국 시간으로 오늘 받은 카드의 포인트를 합산해요. 같은 점수는 공동 순위예요.</p></header>
  <section class="collector-panel binder-page" aria-labelledby="collector-board-title" :aria-busy="boardBusy||saving">
   <h2 id="collector-board-title">오늘 순위</h2>
   <p v-if="boardBusy||saving" role="status">순위를 확인하고 있어요.</p>
   <template v-else-if="boardError"><p role="alert">{{boardError}}</p><button class="secondary" type="button" @click="loadBoard()">다시 불러오기</button></template>
   <p v-else-if="board&&!board.available">아직 오늘의 콜렉터를 이용할 수 없어요.</p>
   <template v-else-if="board?.available">
    <p v-if="!board.items.length" class="collector-empty" role="status">오늘은 아직 순위가 없어요.</p>
    <table v-else aria-label="오늘의 콜렉터 순위"><thead><tr><th scope="col">순위</th><th scope="col">공개 닉네임</th><th scope="col">점수</th></tr></thead>
    <tbody><tr v-for="item in board.items" :key="item.nickname"><td>{{item.rank}}위</td><td>{{item.nickname}}</td><td>{{item.points}}점</td></tr></tbody></table>
    <div class="collector-actions"><button class="secondary" type="button" @click="loadBoard()">첫 페이지 / 새로고침</button><button v-if="board.nextCursor" class="secondary" type="button" @click="loadBoard(board.nextCursor)">다음 순위</button></div>
   </template>
  </section>
  <section class="collector-panel binder-page" aria-labelledby="collector-profile-title">
   <h2 id="collector-profile-title">내 순위 공개 설정</h2>
   <p id="collector-public-fields">동의한 이용자는 로그인한 다른 이용자에게 공개 닉네임, 오늘 순위, 점수만 보여요. 이메일, 계좌, 이체 내역, 저축액은 공개하지 않아요.</p>
   <p v-if="profileBusy" role="status">공개 설정을 확인하고 있어요.</p>
   <p v-else-if="profile&&!profile.available">아직 순위 공개를 사용할 수 없어요.</p>
   <form v-else-if="profile?.available" @submit.prevent="save(true)">
    <p class="collector-profile-state">{{profile.participating?'순위 공개 중':'순위 비공개'}}</p>
    <label for="collector-nickname">공개 닉네임</label>
    <input id="collector-nickname" v-model="nickname" type="text" maxlength="16" autocomplete="off" :disabled="saving" aria-describedby="collector-public-fields collector-nickname-help">
    <p id="collector-nickname-help" class="small-note">2~16자. 연락처나 이메일 대신 한글 또는 영문이 포함된 별명을 넣어 주세요.</p>
    <label v-if="!profile.participating" class="collector-consent"><input v-model="consent" type="checkbox" :disabled="saving"> 위 항목을 다른 로그인 이용자에게 공개하는 데 동의해요.</label>
    <div class="collector-actions"><button class="primary" :disabled="saving||(!profile.participating&&!consent)">{{profile.participating?'닉네임 저장':'순위 공개하기'}}</button>
     <button v-if="profile.participating" type="button" class="secondary" :disabled="saving" @click="save(false)">공개 끄기</button></div>
   </form>
   <p v-if="profileError" role="alert">{{profileError}}</p>
   <button v-if="!profile&&!profileBusy&&profileError" class="secondary" type="button" @click="loadProfile">설정 다시 확인하기</button>
   <p v-if="notice" role="status">{{notice}}</p>
  </section>
 </section>
</template>
<style scoped>
.collector-page{display:grid;gap:14px;min-width:0;padding-block-end:20px}
.collector-page .v16-menu-intro{margin-block-end:0}
.collector-panel{min-width:0;margin-inline:8px 0;padding:clamp(15px,4.7vw,26px);overflow-wrap:anywhere;color:var(--ui-ink)}
.collector-panel h2{margin-block:0 8px;font:400 clamp(22px,5.8vw,30px)/1.2 var(--display-face)}
.collector-panel p{margin-block:7px;color:var(--ui-muted);line-height:1.55;font-size:14px}
.collector-panel .collector-empty{padding:12px;border-radius:12px;border:1px solid var(--ui-border);background:#eaf2f8;color:var(--ui-ink)}
.collector-panel table{width:100%;table-layout:fixed;border-collapse:collapse}
.collector-panel th,.collector-panel td{text-align:left;padding:10px 5px;border-bottom:1px solid var(--ui-border)}
.collector-panel th:nth-child(2){width:46%}
.collector-panel :is(th,td):last-child{text-align:right;font-variant-numeric:tabular-nums}
.collector-panel .collector-profile-state{display:table;margin-block:10px;padding:4px 9px;border-radius:13px;background:#e9eff6;color:var(--ui-ink);font-size:13px;font-weight:650}
.collector-panel label{color:var(--ui-ink)}
.collector-actions{display:flex;flex-wrap:wrap;gap:8px;margin-top:12px}
.collector-panel input[type=text]{display:block;width:min(100%,320px);min-height:44px;margin-block:5px 0;padding:8px 10px;border:1px solid #bdcfe0;border-radius:9px;background:#fffdf7;color:var(--ui-ink)}
.collector-actions button,.collector-panel>button{width:auto;margin:0;min-height:44px}
.collector-consent{display:flex;align-items:flex-start;gap:7px;max-width:50ch;padding-block:10px}
.collector-consent input{margin-top:4px;flex:none;accent-color:#436886}
.collector-panel :is(input,button):focus-visible{outline:2px solid #3c5e80;outline-offset:2px}
</style>
