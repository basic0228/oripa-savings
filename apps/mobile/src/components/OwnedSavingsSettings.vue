<script setup lang="ts">
import {computed,onBeforeUnmount,onMounted,ref} from 'vue'
import {useRoute,useRouter} from 'vue-router'
import {api,useDemo} from '../stores/demo.js'
import {ServerSavingsApi} from '../api/server.js'
import {currentMemberId} from '../api/http.js'
import {readSavingsPreferences,saveSavingsPreferences} from '../api/savings-preferences.js'
import {safeContextReturnTo} from '../api/navigation.js'
const props=defineProps<{bankAvailable?:boolean}>()
const route=useRoute(),router=useRouter(),store=useDemo(),owner=currentMemberId()
const ids=ref<string[]>([]),ready=ref(false),loadFailed=ref(false),error=ref(''),notice=ref('')
const sourceId=ref(''),targetId=ref('')
let disposed=false
const qaAccounts=computed(()=>store.accounts.filter(a=>ids.value.includes(a.id)))
const sources=computed(()=>qaAccounts.value.filter(a=>a.role==='SOURCE'))
const targets=computed(()=>qaAccounts.value.filter(a=>a.role==='TARGET'&&a.depositCapability==='ELIGIBLE'))
const allowed=computed(()=>!!owner&&sources.value.some(a=>a.id===sourceId.value)&&targets.value.some(a=>a.id===targetId.value)&&sourceId.value!==targetId.value)
const back=computed(()=>route.query.returnTo?safeContextReturnTo(route.query.returnTo):null)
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
  saveSavingsPreferences(localStorage,owner,{...saved,mock:{source:sourceId.value,target:targetId.value}})
  if(back.value)await router.push(back.value)
  else notice.value='저축 계좌를 저장했어요.'
 }catch{error.value='계좌 선택을 저장하지 못했어요. 다시 시도해 주세요.'}
}
</script>
<template>
 <section class="bank-context v16-savings-settings" aria-labelledby="savings-availability-title">
  <div>
   <h2 id="savings-availability-title">저축 계좌 설정</h2>
   <p v-if="!ready" role="status">이용할 수 있는 계좌를 확인하고 있어요.</p>
   <form v-else-if="sources.length&&targets.length" class="v16-qa-accounts" @submit.prevent="save">
    <p>본인 명의의 서로 다른 출금 계좌와 저축 계좌를 선택해 주세요.</p>
    <label>출금 계좌<select v-model="sourceId"><option v-for="a in sources" :key="a.id" :value="a.id">{{a.label}} · {{a.mask}}</option></select></label>
    <label>저축 계좌<select v-model="targetId"><option v-for="a in targets" :key="a.id" :value="a.id" :disabled="a.id===sourceId">{{a.label}} · {{a.mask}}</option></select></label>
    <button type="submit" class="primary" :disabled="!allowed">{{back?'저장하고 팩으로 돌아가기':'설정 저장'}}</button>
   </form>
   <template v-else>
    <dl class="savings-role-status">
     <div><dt>출금 계좌</dt><dd>{{loadFailed?'확인할 수 없음':sources.length?'선택 가능한 계좌 있음':'선택된 계좌 없음'}}</dd></div>
     <div><dt>입금 계좌</dt><dd>{{loadFailed?'확인할 수 없음':targets.length?'선택 가능한 계좌 있음':'선택된 계좌 없음'}}</dd></div>
    </dl>
    <p v-if="loadFailed" role="alert">계좌 정보를 확인하지 못했어요. 다시 확인해 주세요.</p>
    <button v-if="loadFailed" type="button" class="secondary" @click="load">계좌 정보 다시 확인</button>
    <p v-else-if="props.bankAvailable===false">아직 실제 계좌를 연결할 수 없어요. 이용 가능해지면 계좌 연결·관리에서 안내할게요.</p>
    <p v-else>저축에 사용할 출금 계좌와 입금 계좌를 아직 모두 선택할 수 없어요.</p>
   </template>
   <p v-if="notice" role="status">{{notice}}</p>
   <p v-if="error" role="alert">{{error}}</p>
   <RouterLink v-if="back" :to="back" class="text-link">팩 상세로 돌아가기</RouterLink>
   <RouterLink v-else to="/accounts/linked" class="text-link">계좌 연결·관리로 돌아가기</RouterLink>
  </div>
 </section>
</template>

<style scoped>
.savings-role-status{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,128px),1fr));gap:10px;margin:12px 0}
.savings-role-status div{padding:10px 12px;border:1px solid var(--ui-border);border-radius:9px;background:var(--ui-surface)}
.savings-role-status dt{font-weight:600}.savings-role-status dd{margin:4px 0 0;color:var(--ui-muted);overflow-wrap:anywhere}
.v16-savings-settings .text-link{display:inline-flex;align-items:center;min-height:44px}
</style>
