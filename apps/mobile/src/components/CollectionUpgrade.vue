<script setup lang="ts">
import {computed,ref} from 'vue'
import type {CollectionEntry,UpgradeState} from '../../../../packages/contracts/index.js'
import {apiRequest,currentMemberId} from '../api/http.js'
import {ApiError} from '../api/mock.js'
import {userMessage} from '../api/ux-copy.js'
import {useDemo} from '../stores/demo.js'
import ModalDialog from './ModalDialog.vue'
const props=defineProps<{entry:CollectionEntry}>(),store=useDemo()
const modalOpen=ref(false),state=ref<UpgradeState>(),busy=ref(false),error=ref(''),message=ref(''),undo=ref(false)
type Pending={clientRequestId:string;targetLevel?:number;actionId?:string}
const retrying=ref(false),pending=ref<Pending>(),owner=currentMemberId(),storageKey='oripa.collection.upgrade.v1.'+owner+'.'+props.entry.card.id
const hasPending=ref(!!localStorage.getItem(storageKey))
const label=(level:number)=>['일반','몬스터볼','마스터볼'][level]??'일반'
const title=computed(()=>undo.value?'마지막 강화를 되돌릴까요?':'중복 카드로 효과를 더할까요?')
const target=computed(()=>undo.value?(state.value?.recordedLevel??1)-1:pending.value?.targetLevel??1)
function save(){if(pending.value){localStorage.setItem(storageKey,JSON.stringify(pending.value));hasPending.value=true}}
function clear(){localStorage.removeItem(storageKey);pending.value=undefined;hasPending.value=false}
async function open(isUndo=false){if(busy.value)return;error.value='';message.value='';state.value=undefined;undo.value=isUndo;busy.value=true;modalOpen.value=true;try{state.value=(await apiRequest<UpgradeState>('/me/collection/cards/'+props.entry.card.id+'/upgrade-preview')).data;if(owner!==currentMemberId())return;const raw=localStorage.getItem(storageKey);pending.value=undefined;if(raw){try{const p=JSON.parse(raw);if(typeof p.clientRequestId==='string'&&/^[a-f0-9-]{36}$/.test(p.clientRequestId)&&((p.targetLevel===1||p.targetLevel===2)&&!p.actionId||typeof p.actionId==='string'&&/^[a-f0-9-]{36}$/.test(p.actionId)&&p.targetLevel===undefined))pending.value=p;else clear()}catch{clear()}}
 retrying.value=!!pending.value;if(pending.value){undo.value=!!pending.value.actionId}else{undo.value=isUndo;pending.value=isUndo?{clientRequestId:crypto.randomUUID(),actionId:state.value.latestActionId}:{clientRequestId:crypto.randomUUID(),targetLevel:state.value.recordedLevel+1}}
 modalOpen.value=true;}catch(e){error.value=userMessage(e)}finally{busy.value=false}}
function close(){if(!busy.value)modalOpen.value=false}
defineExpose({open,hasPending})
async function submit(){if(busy.value||!pending.value||owner!==currentMemberId())return;busy.value=true;error.value='';const request={...pending.value};try{save();retrying.value=true;const path='/me/collection/cards/'+props.entry.card.id;await apiRequest(path+(request.actionId?'/upgrades/'+request.actionId+'/undo':'/upgrade'),request.actionId?{clientRequestId:request.clientRequestId}:{clientRequestId:request.clientRequestId,targetLevel:request.targetLevel});clear();modalOpen.value=false;message.value=request.actionId?'강화를 되돌렸어요. 유효한 재료가 보유 수량에 돌아왔어요.':'가상 수집 효과를 적용했어요.';await store.refresh()}catch(e){error.value=userMessage(e);if(e instanceof ApiError&&e.status>=400&&e.status<500&&![408,429].includes(e.status)){clear();modalOpen.value=false;await store.refresh().catch(()=>{})}}finally{busy.value=false}}
</script>
<template>
 <div class="collection-upgrade v16-upgrade-host">
  <p v-if="message" role="status">{{message}}</p><p v-if="error&&!modalOpen" role="alert">{{error}}</p>
  <ModalDialog v-model:open="modalOpen" :title="title" :labelled-by="'upgrade-title-'+entry.card.id" :locked="busy" class="v16-upgrade-dialog">
   <p v-if="busy&&!state" role="status">보유 카드와 사용할 재료를 확인하고 있어요.</p><template v-else-if="state">
    <p>{{entry.card.name}}</p><p>{{label(undo?state.recordedLevel:(pending?.targetLevel??1)-1)}} → {{label(target)}}</p>
    <p>현재 보유 {{state.availableQuantity}}장</p>
    <p v-if="!undo">기본 1장을 남기고 중복 {{state.nextCost}}장을 사용해요.</p>
    <p v-if="!undo&&!retrying">사용 후 보유 {{Math.max(0,state.availableQuantity-state.nextCost)}}장</p>
    <p v-if="undo">이 단계에 사용한 유효한 재료를 돌려받아요. 환입된 카드는 돌아오지 않아요.</p>
    <p>앱 안의 배지·테두리 효과예요. 저축액과 추첨 확률은 바뀌지 않아요.</p>
    <p v-if="!undo&&!state.canUpgrade" class="alert">현재는 재료가 부족하거나 단계가 변경됐어요. 접수된 요청이 있다면 같은 요청의 결과를 확인해요.</p>
   </template>
   <p v-if="error" role="alert">{{error}}</p>
   <template #actions><div class="dialog-actions">
    <button type="button" class="secondary" :disabled="busy" @click="close">취소</button>
    <button type="button" class="primary" :disabled="busy||!state||!pending||(!undo&&!state?.canUpgrade&&!retrying)" @click="submit">{{busy?'확인하고 있어요…':undo?'되돌리기 확정':'재료 사용 확정'}}</button>
   </div></template>
  </ModalDialog>
 </div>
</template>
<style scoped>
.v16-upgrade-host>p{margin:10px 0;font-size:13px}.v16-upgrade-dialog p{margin:8px 0;overflow-wrap:anywhere}.dialog-actions{display:flex;gap:8px}.dialog-actions button{flex:1;min-height:44px}
</style>
