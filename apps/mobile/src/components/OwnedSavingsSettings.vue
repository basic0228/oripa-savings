<script setup lang="ts">
import {computed,onBeforeUnmount,onMounted,ref,watch} from 'vue'
import type {BankLinkState} from '../../../../packages/contracts/bank-links.js'
import {useRoute,useRouter} from 'vue-router'
import {api,useDemo} from '../stores/demo.js'
import {ServerSavingsApi} from '../api/server.js'
import {currentMemberId} from '../api/http.js'
import {readSavingsPreferences,saveSavingsPreferences} from '../api/savings-preferences.js'
import {safeContextReturnTo} from '../api/navigation.js'
const props=defineProps<{bankState?:BankLinkState;bankBusy?:boolean;connecting?:boolean;embedded?:boolean}>()
const emit=defineEmits<{connect:[]}>()
const route=useRoute(),router=useRouter(),store=useDemo(),owner=currentMemberId()
const ids=ref<string[]>([]),ready=ref(false),loadFailed=ref(false),error=ref(''),notice=ref('')
const sourceId=ref(''),targetId=ref(''),bankSource=ref(''),bankTarget=ref('')
let disposed=false
const qaAccounts=computed(()=>store.accounts.filter(a=>ids.value.includes(a.id)))
const sources=computed(()=>qaAccounts.value.filter(a=>a.role==='SOURCE'))
const targets=computed(()=>qaAccounts.value.filter(a=>a.role==='TARGET'&&a.depositCapability==='ELIGIBLE'))
const usingBank=computed(()=>props.bankState?.available===true&&props.bankState.environment==='READ_ONLY')
const linked=computed(()=>usingBank.value?(props.bankState?.accounts??[]).filter(a=>a.status==='ACTIVE'&&a.numberDisplayReady!==false&&/[•●*Xx]/.test(a.mask)):[])
const linkedSources=computed(()=>linked.value)
const linkedTargets=computed(()=>linked.value)
const sourceChoices=computed(()=>usingBank.value?linkedSources.value.map(a=>({id:a.id,label:a.bankName+' · '+a.mask})):sources.value.map(a=>({id:a.id,label:a.label+' · '+a.mask})))
const targetChoices=computed(()=>usingBank.value?linkedTargets.value.map(a=>({id:a.id,label:a.bankName+' · '+a.mask})):targets.value.map(a=>({id:a.id,label:a.label+' · '+a.mask})))
const selectedSource=computed({get:()=>usingBank.value?bankSource.value:sourceId.value,set:id=>{if(usingBank.value)bankSource.value=id;else sourceId.value=id}})
const selectedTarget=computed({get:()=>usingBank.value?bankTarget.value:targetId.value,set:id=>{if(usingBank.value)bankTarget.value=id;else targetId.value=id}})
const hasPair=computed(()=>usingBank.value?new Set(linked.value.map(a=>a.id)).size>1:sourceChoices.value.length>0&&targetChoices.value.length>0)
const allowed=computed(()=>!!owner&&owner===currentMemberId()&&!props.bankBusy&&hasPair.value&&sourceChoices.value.some(a=>a.id===selectedSource.value)&&targetChoices.value.some(a=>a.id===selectedTarget.value)&&selectedSource.value!==selectedTarget.value)
const back=computed(()=>{if(props.embedded)return null;const safe=safeContextReturnTo(route.query.returnTo);return safe.startsWith('/packs/')?safe:null})
let bankPreferencesLoaded=false
watch(linked, accounts=>{
 if(!owner||owner!==currentMemberId()||!usingBank.value)return
 if(!bankPreferencesLoaded&&accounts.length){
  const prior=readSavingsPreferences(localStorage,owner).bank
  bankSource.value=prior.source;bankTarget.value=prior.target;bankPreferencesLoaded=true
 }
 if(!accounts.some(a=>a.id===bankSource.value))bankSource.value=''
 if(!accounts.some(a=>a.id===bankTarget.value)||bankTarget.value===bankSource.value)bankTarget.value=''
},{immediate:true})
watch(bankSource,id=>{if(usingBank.value&&id===bankTarget.value)bankTarget.value=''})
async function load(){
 ready.value=false;loadFailed.value=false
 if(!owner||!(api instanceof ServerSavingsApi)){ready.value=true;return}
 try{
  const [result]=await Promise.all([api.qaAccounts(),store.prepare()])
  if(disposed||owner!==currentMemberId())return
  ids.value=result.data.available?result.data.accountIds:[]
  const saved=readSavingsPreferences(localStorage,owner).mock
  sourceId.value=sources.value.some(a=>a.id===saved.source)?saved.source:sources.value[0]?.id??''
  targetId.value=targets.value.some(a=>a.id===saved.target)?saved.target:targets.value[0]?.id??''
 }catch{if(!disposed){ids.value=[];loadFailed.value=true}}
 finally{if(!disposed)ready.value=true}
}
onMounted(load)
onBeforeUnmount(()=>{disposed=true})
async function save(){
 if(!allowed.value||!owner||owner!==currentMemberId())return
 try{
  const saved=readSavingsPreferences(localStorage,owner)
  const kind=usingBank.value?'bank':'mock'
  saveSavingsPreferences(localStorage,owner,{...saved,[kind]:{source:selectedSource.value,target:selectedTarget.value}})
  if(back.value)await router.push(back.value)
  else notice.value='저축 계좌를 저장했어요.'
 }catch{error.value='계좌 선택을 저장하지 못했어요. 다시 시도해 주세요.'}
}
</script>
<template>
 <section class="savings-setup" aria-labelledby="savings-availability-title">
  <header class="savings-setup__header">
   <h2 id="savings-availability-title">어느 계좌에 저축할까요?</h2>
   <p>보낼 계좌와 받을 계좌를 정해요. 설정만으로 돈이 이동하지는 않아요.</p>
  </header>
  <p v-if="(!ready&&!usingBank)||(bankBusy&&!connecting)" role="status">선택할 수 있는 계좌를 확인하고 있어요.</p>
  <form v-else-if="hasPair" @submit.prevent="save">
   <div class="savings-setup__roles">
    <label><span><b aria-hidden="true">1</b> 돈을 보낼 계좌</span><small>저축할 돈이 빠져나가는 내 통장</small><select v-model="selectedSource" :disabled="bankBusy"><option disabled value="">보낼 계좌 선택</option><option v-for="a in sourceChoices" :key="a.id" :value="a.id" :disabled="a.id===selectedTarget">{{a.label}}</option></select></label>
    <label><span><b aria-hidden="true">2</b> 돈을 모을 계좌</span><small>보낸 돈을 모아둘 내 통장</small><select v-model="selectedTarget" :disabled="bankBusy"><option disabled value="">모을 계좌 선택</option><option v-for="a in targetChoices" :key="a.id" :value="a.id" :disabled="a.id===selectedSource">{{a.label}}</option></select></label>
   </div>
   <p v-if="usingBank" class="savings-setup__note">선택은 이 브라우저에 저장돼요. 지금은 실제 송금에 사용할 수 없어요.</p>
   <button type="submit" class="primary" :disabled="!allowed">{{back?'저장하고 팩으로 돌아가기':'저축 계좌 저장'}}</button>
  </form>
  <template v-else>
   <ol class="savings-setup__roles">
    <li><span><b aria-hidden="true">1</b> 돈을 보낼 계좌</span><small>저축할 돈이 빠져나가는 내 통장</small></li>
    <li><span><b aria-hidden="true">2</b> 돈을 모을 계좌</span><small>보낸 돈을 모아둘 내 통장</small></li>
   </ol>
   <p v-if="loadFailed&&!usingBank" role="alert">계좌 정보를 확인하지 못했어요.</p>
   <button v-if="loadFailed&&!usingBank" type="button" class="secondary" @click="load">다시 확인</button>
   <template v-else-if="usingBank">
    <p>내 이름으로 된 서로 다른 계좌 두 개를 먼저 연결해 주세요.</p>
    <button class="primary" type="button" :disabled="bankBusy||connecting" :aria-busy="connecting" @click="emit('connect')">{{connecting?'인증 화면 여는 중…':'계좌 연결하기'}}</button>
   </template>
   <p v-else>아직 저축에 사용할 계좌를 선택할 수 없어요.</p>
  </template>
  <p v-if="notice" role="status">{{notice}}</p>
  <p v-if="error" role="alert">{{error}}</p>
  <footer v-if="!embedded" class="savings-setup__footer">
   <RouterLink to="/accounts/linked" class="text-link">계좌 조회·연결 관리</RouterLink>
   <RouterLink v-if="back" :to="back" class="text-link">팩 상세로 돌아가기</RouterLink>
  </footer>
 </section>
</template>

<style scoped>
.savings-setup{margin:0 auto 24px;padding:clamp(16px,4vw,28px);background:#fafbf5;border:1px solid #dce3d6;border-radius:16px;color:#314f3d;width:100%}
.savings-setup__header h2{margin:0;font-size:clamp(20px,4vw,25px);line-height:1.4}
.savings-setup p{margin:12px 0;font-size:14px;line-height:1.65;word-break:keep-all}
.savings-setup__roles{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:12px;margin:20px 0;padding:0;list-style:none}
.savings-setup__roles>li,.savings-setup__roles>label{display:grid;gap:8px;min-width:0;padding:14px;background:#edf2e5;border-radius:12px}
.savings-setup__roles span{display:flex;align-items:center;gap:8px;font-weight:650}
.savings-setup__roles b{display:grid;place-items:center;flex:none;width:24px;height:24px;border-radius:50%;background:#dce8d4;font-size:12px}
.savings-setup__roles small,.savings-setup .savings-setup__note{color:#52694e;font-size:13px;line-height:1.65}
.savings-setup select{width:100%;min-width:0;min-height:44px;border:1px solid #ccd8c1;border-radius:8px;background:#fafbf5;font-size:16px;padding:6px 8px}
.savings-setup .primary,.savings-setup .secondary{min-height:44px}
.savings-setup__footer{display:flex;flex-wrap:wrap;gap:8px 20px;margin-top:16px;border-top:1px solid #dce3d6}
.savings-setup__footer a{display:inline-flex;align-items:center;min-height:44px;text-decoration:underline;text-underline-offset:3px}
@media(max-width:520px){.savings-setup__roles{grid-template-columns:minmax(0,1fr)}}
</style>