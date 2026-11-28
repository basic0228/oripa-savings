<script setup lang="ts">
import AccountStatusPanel from '../components/AccountStatusPanel.vue'
import LayoutHeading from '../components/LayoutHeading.vue'
import {computed,nextTick,onBeforeUnmount,onMounted,ref,watch} from 'vue'
import {useRoute,useRouter} from 'vue-router'
import type {BankLinkState,LinkedBankAccount,BankBalance,BankTransactionPage,BankRegistration} from '../../../../packages/contracts/bank-links.js'
import {bankLinks,refreshBankLinks,startBankLink,startBankConsent,completeBankLink,selectBankAccount,unlinkBankAccount,readBankBalance,readBankTransactions,renewBankLink,readBankRegistration} from '../api/bank-links.js'
import {useAuth} from '../stores/auth.js'
import {userMessage} from '../api/ux-copy.js'
import ModalDialog from '../components/ModalDialog.vue'
import UiIcon from '../components/UiIcon.vue'
import {simulationControlsEnabled} from '../api/mode.js'
import OwnedSavingsSettings from '../components/OwnedSavingsSettings.vue'
import SavingsAccountSettings from '../components/SavingsAccountSettings.vue'
import {safeContextReturnTo} from '../api/navigation.js'
const headerBack = computed(() => { const target=safeContextReturnTo(route.query.returnTo); return route.query.configure==='savings'&&target.startsWith('/packs/')?target:'/my' })
const route=useRoute(),router=useRouter(),state=ref<BankLinkState>(),loading=ref(true),busy=ref(false),error=ref(''),loadError=ref(''),unlinkError=ref(''),message=ref(''),confirm=ref(false),removing=ref<LinkedBankAccount>()
const statusElement=ref<HTMLElement>()
const inquiryElement=ref<HTMLElement>()
const savingsOpen=ref(false)
const inquiryLayout=matchMedia('(max-width: 850px)')
const stackInquiry=ref(inquiryLayout.matches)
function updateInquiryLayout(){stackInquiry.value=inquiryLayout.matches}
onMounted(()=>inquiryLayout.addEventListener('change',updateInquiryLayout))
onBeforeUnmount(()=>inquiryLayout.removeEventListener('change',updateInquiryLayout))
const connecting=ref(false),refreshing=ref(false),renewing=ref(false)
const registration=ref<BankRegistration>()
const queryTab=ref<'balance'|'transactions'|'registration'>('balance')
watch(()=>state.value?.registrationAvailable,available=>{if(!available&&queryTab.value==='registration')queryTab.value='balance'})
function manageToggle(event:Event){const current=event.currentTarget as HTMLDetailsElement;if(!current.open)return;for(const menu of current.closest('.bank-accounts')!.querySelectorAll<HTMLDetailsElement>('.bank-tools[open],.bank-account-manage[open]'))if(menu!==current)menu.open=false}
function queryTabKeys(event:KeyboardEvent){if(!['ArrowLeft','ArrowRight','Home','End'].includes(event.key))return;const buttons=[...(event.currentTarget as HTMLElement).querySelectorAll<HTMLButtonElement>('[role=tab]')],index=buttons.indexOf(document.activeElement as HTMLButtonElement);if(index<0)return;event.preventDefault();const next=event.key==='Home'?0:event.key==='End'?buttons.length-1:(index+(event.key==='ArrowRight'?1:-1)+buttons.length)%buttons.length;buttons[next]?.click();buttons[next]?.focus()}
const auth=useAuth(),balance=ref<BankBalance>(),transactions=ref<BankTransactionPage>(),queryErrors=ref<Partial<Record<QueryKind,string>>>({}),queryBusy=ref<QueryKind|''>('')
const queryError=computed(()=>queryErrors.value[queryTab.value]??'')
const today=new Intl.DateTimeFormat('sv-SE',{timeZone:'Asia/Seoul',year:'numeric',month:'2-digit',day:'2-digit'}).format(new Date())
const rangeError=ref(''),invalidDate=ref<'from'|'to'>(),fromInput=ref<HTMLInputElement>(),toInput=ref<HTMLInputElement>()
const fromDate=ref(today.slice(0,8)+'01'),toDate=ref(today),direction=ref<'A'|'I'|'O'>('A')
type QueryKind='balance'|'transactions'|'registration'
let queryRun=0
const attemptedQueries=new Set<QueryKind>()
const money=(value:number)=>new Intl.NumberFormat('ko-KR').format(value)+'원'
function clearQueries(){attemptedQueries.clear();queryRun++;balance.value=undefined;registration.value=undefined;transactions.value=undefined;queryErrors.value={};queryBusy.value=''}
watch([fromDate,toDate,direction],()=>{rangeError.value='';invalidDate.value=undefined;transactions.value=undefined;delete queryErrors.value.transactions}, {flush:'sync'})
watch(()=>auth.member?.id,()=>{run++;clearQueries();state.value=undefined;busy.value=false;connecting.value=false;refreshing.value=false;renewing.value=false;queryBusy.value='';message.value='';error.value='';loadError.value='';unlinkError.value=''}, {flush:'sync'})
let run=0,disposed=false
const selected=computed(()=>state.value?.accounts.find(a=>a.selected&&a.status==='ACTIVE'))
const canShowInquiry=computed(()=>!!selected.value&&selected.value.numberDisplayReady!==false&&!!state.value?.queriesAvailable)
const inquiryTarget=computed(()=>stackInquiry.value&&canShowInquiry.value&&selected.value?'#'+CSS.escape('bank-inquiry-inline-'+selected.value.id):'#bank-inquiry-main')
const isSelected=(a:LinkedBankAccount)=>a.selected&&a.status==='ACTIVE'
const needsNumberRefresh=computed(()=>state.value?.accounts.some(a=>a.numberDisplayReady===false))
const numberLabel=(account:LinkedBankAccount)=>account.numberDisplayReady===false?'번호 표시 재확인':account.mask
const bankMarks:Record<string,string>={'004':'KB','003':'IBK','088':'신한','020':'우리','081':'하나','011':'NH','090':'K'}
const bankMonogram=(account:LinkedBankAccount)=>bankMarks[account.bankCode]??account.bankName.slice(0,1)
function focusInquiry(){if(stackInquiry.value)inquiryElement.value?.scrollIntoView({behavior:matchMedia('(prefers-reduced-motion:reduce)').matches?'auto':'smooth',block:'start'});inquiryElement.value?.focus({preventScroll:true})}
async function refreshRegistration(){
 if(busy.value||!state.value?.refreshAvailable)return
 clearQueries();const current=++run,owner=auth.member?.id,priorIds=new Set(state.value.accounts.map(a=>a.id));busy.value=true;refreshing.value=true;error.value='';message.value=''
 try{const result=await refreshBankLinks();if(!disposed&&current===run&&owner===auth.member?.id){const added=result.accounts.filter(a=>a.status==='ACTIVE'&&!priorIds.has(a.id)).length;state.value=visibleBankState(result);message.value=added?`새 계좌 ${added}개를 목록에 추가했어요.`:result.accounts.some(a=>a.status==='ACTIVE')?'금융결제원에서 등록 정보를 다시 확인했어요.':'조회에 동의한 계좌가 없어요. 계좌 연결하기로 다시 확인해 주세요.'}}
 catch(e){if(!disposed&&current===run&&owner===auth.member?.id)error.value=userMessage(e)}
 finally{if(!disposed&&current===run){busy.value=false;refreshing.value=false}}
}
async function renewAuthentication(){
 if(busy.value||!state.value?.renewAvailable)return;clearQueries();const current=++run,owner=auth.member?.id;busy.value=true;renewing.value=true;error.value='';message.value='';
 try{const result=await renewBankLink();if(!disposed&&current===run&&owner===auth.member?.id){state.value=visibleBankState(result);message.value='인증을 갱신했어요. 필요하면 등록 정보도 새로고침해 주세요.'}}catch(e){if(!disposed&&current===run&&owner===auth.member?.id)error.value=userMessage(e)}finally{if(!disposed&&current===run){busy.value=false;renewing.value=false}}
}
const accountTypeLabel=(code:string)=>({1:'수시입출금',2:'예·적금',6:'수익증권',T:'종합계좌'}[code]??'정보 없음')
const consentTime=(value?:string)=>value?new Intl.DateTimeFormat('ko-KR',{timeZone:'Asia/Seoul',dateStyle:'medium',timeStyle:'short'}).format(new Date(value)):'일시 정보 없음'
function visibleBankState(result:BankLinkState):BankLinkState{
 return !simulationControlsEnabled&&result.environment==='TEST'?{...result,available:false,accounts:[]}:result
}
async function load(){const current=++run;loading.value=true;loadError.value='';try{const result=await bankLinks();if(!disposed&&current===run)state.value=visibleBankState(result)}catch(e){if(!disposed&&current===run)loadError.value=userMessage(e)}finally{if(!disposed&&current===run)loading.value=false}}
async function retryLoad(){error.value='';await load()}
async function connect(account?:LinkedBankAccount){if(busy.value||!state.value?.available||(account&&!state.value.transferConsentEnabled))return;busy.value=true;connecting.value=true;error.value='';try{const result=await (account?startBankConsent(account.id):startBankLink()),url=new URL(result.authorizationUrl);const bank=url.protocol==='https:'&&((state.value.environment==='SANDBOX'&&url.hostname==='testapi.openbanking.or.kr')||(state.value.environment==='READ_ONLY'&&url.hostname==='openapi.openbanking.or.kr'))&&!url.username&&!url.password&&(!url.port||url.port==='443');const fixture=state.value.environment==='TEST'&&['127.0.0.1','localhost'].includes(location.hostname)&&url.origin===location.origin;if(!bank&&!fixture)throw new Error('계좌 인증 주소를 확인할 수 없어요.');if(!disposed){if(route.query.configure==='savings'&&auth.member?.id)sessionStorage.setItem('oripa.savings.return.'+auth.member.id,safeContextReturnTo(route.query.returnTo));location.assign(url.href)}}catch(e){if(!disposed)error.value=userMessage(e)}finally{if(!disposed){busy.value=false;connecting.value=false}}}
async function choose(id:string|null){if(busy.value)return;clearQueries();busy.value=true;error.value='';try{const result=await selectBankAccount(id);if(!disposed){state.value=visibleBankState(result);message.value=id?'기본 조회 계좌를 선택했어요.':'기본 계좌 선택을 해제했어요.'}}catch(e){if(!disposed)error.value=userMessage(e)}finally{if(!disposed)busy.value=false}}
async function openInquiry(account:LinkedBankAccount){
 if(busy.value)return
 // Set the tab before awaiting selection so the prior tab cannot query the new account.
 queryTab.value='balance'
 if(!isSelected(account))await choose(account.id)
 if(disposed||selected.value?.id!==account.id)return
 await nextTick()
 focusInquiry()
}
watch(confirm,open=>{if(!open)unlinkError.value=''})
function askUnlink(account:LinkedBankAccount){if(busy.value)return;removing.value=account;unlinkError.value='';confirm.value=true}
async function unlink(){if(busy.value||!removing.value)return;clearQueries();busy.value=true;unlinkError.value='';const id=removing.value.id;try{const result=await unlinkBankAccount(id);if(!disposed){state.value=visibleBankState(result);error.value='';confirm.value=false;removing.value=undefined;message.value='계좌 연결을 해제했어요.';await nextTick();statusElement.value?.focus()}}catch(e){if(!disposed){unlinkError.value=userMessage(e);}}finally{if(!disposed)busy.value=false}}
async function query(kind:QueryKind,more=false){
 if(busy.value||queryBusy.value||!selected.value||selected.value.numberDisplayReady===false||!state.value?.queriesAvailable)return
 attemptedQueries.add(kind)
 if(kind==='transactions'){
  const start=Date.parse(fromDate.value+'T00:00:00Z'),end=Date.parse(toDate.value+'T00:00:00Z')
  const field=!Number.isFinite(start)?'from':'to'
  const reason=!Number.isFinite(start)||!Number.isFinite(end)?'시작일과 종료일을 모두 선택해 주세요.':end<start?'종료일은 시작일과 같거나 이후여야 해요.':toDate.value>today?'종료일은 오늘(한국시간)까지 선택할 수 있어요.':end-start>92*86400000?'시작일과 종료일을 포함해 최대 93일까지 조회할 수 있어요. 기간을 줄여 주세요.':''
  if(reason){rangeError.value=reason;invalidDate.value=field;await nextTick();(field==='from'?fromInput:toInput).value?.focus();return}
  rangeError.value='';invalidDate.value=undefined
 }
 const id=selected.value.id,current=++queryRun;queryBusy.value=kind;delete queryErrors.value[kind]
 if(kind==='registration')registration.value=undefined;else if(kind==='balance')balance.value=undefined;else if(!more)transactions.value=undefined
 try{
  if(kind==='registration'){const result=await readBankRegistration(id);if(!disposed&&current===queryRun&&selected.value?.id===id)registration.value=result}
  else if(kind==='balance'){const result=await readBankBalance(id);if(!disposed&&current===queryRun&&selected.value?.id===id)balance.value=result}
  else{const result=await readBankTransactions(id,{fromDate:fromDate.value,toDate:toDate.value,direction:direction.value,...(more&&transactions.value?.nextCursor?{cursor:transactions.value.nextCursor}:{})});if(!disposed&&current===queryRun&&selected.value?.id===id)transactions.value={...result,items:more?[...(transactions.value?.items??[]),...result.items]:result.items}}
 }catch(e){if(!disposed&&current===queryRun){queryErrors.value[kind]=userMessage(e);if(kind==='registration')registration.value=undefined;else if(kind==='balance')balance.value=undefined;else if(!more)transactions.value=undefined}}
 finally{if(!disposed&&current===queryRun)queryBusy.value=''}
}
watch([()=>selected.value?.id,()=>selected.value?.numberDisplayReady,()=>state.value?.queriesAvailable,queryTab,busy,queryBusy,loading,()=>route.query.configure],()=>{
 const kind=queryTab.value
 if(!loading.value&&route.query.configure!=='savings'&&kind!=='registration'&&!attemptedQueries.has(kind))void query(kind)
},{flush:'post'})
onMounted(async()=>{const ticket=typeof route.query.complete==='string'?route.query.complete:undefined,outcome=route.query.link;if(ticket||outcome){const key='oripa.savings.return.'+auth.member?.id,back=sessionStorage.getItem(key);sessionStorage.removeItem(key);await router.replace({path:'/accounts/linked',query:back?{configure:'savings',...(safeContextReturnTo(back).startsWith('/packs/')?{returnTo:safeContextReturnTo(back)}:{})}:{}});}if(ticket){busy.value=true;try{state.value=visibleBankState(await completeBankLink(ticket));message.value=state.value.consentCompleted?'출금 동의를 완료했어요. 동의만으로 돈이 빠져나가지는 않아요.':'본인 인증을 마치고 계좌를 연결했어요.'}catch(e){error.value=userMessage(e)}finally{busy.value=false;loading.value=false}}else if(outcome==='cancelled')message.value='은행 인증을 취소했어요.';else if(outcome==='failed')error.value='은행 인증을 마치지 못했어요. 다시 시도해 주세요.';if(!state.value)await load()})
onBeforeUnmount(()=>{disposed=true;run++;clearQueries()})
</script>
<template>
 <LayoutHeading :title="route.query.configure==='savings'?'저축 계좌 설정':route.path==='/accounts'?'계좌 연결 및 선택':'계좌 연결·관리'" :back="headerBack" :back-label="headerBack==='/my'?'내 기록으로 돌아가기':'선택한 팩으로 돌아가기'"/>
 <section class="bank-accounts v16-account-shell" :data-account-screen="route.query.configure==='savings' ? 'settings' : route.path==='/accounts' ? 'connect' : 'manage'">
  <div v-if="state?.available&&route.query.configure!=='savings'" class="bank-connection-bar">
   <div class="bank-context"><span class="bank-environment" v-if="state.environment==='SANDBOX'||state.environment==='TEST'"><i aria-hidden="true"></i>테스트 환경</span><p class="bank-readonly"><UiIcon name="shield"/><span>{{state.transferConsentEnabled?'잔액 조회와 출금 동의를 테스트할 수 있어요. 실제 돈은 이동하지 않아요.':'계좌 조회만 할 수 있어요. 실제 돈은 이동하지 않아요.'}}</span></p></div>
   <div class="bank-connection-actions">
    <button v-if="state.accounts.length" class="primary bank-add" @click="connect()" :disabled="busy||loading" :aria-busy="connecting"><UiIcon name="plus"/>{{connecting?'인증 화면 여는 중…':'계좌 추가하기'}}</button>
   </div>
  </div>
  <p v-if="message" ref="statusElement" role="status" tabindex="-1" class="bank-status"><UiIcon name="check"/><span>{{message}}</span></p>
  <p v-if="error&&!confirm" class="alert" role="alert">{{error}}</p>
  <OwnedSavingsSettings v-if="!simulationControlsEnabled&&route.query.configure==='savings'&&!loadError" :bank-state="state" :bank-busy="loading||busy" :connecting="connecting" @connect="connect" />
  <SavingsAccountSettings v-if="simulationControlsEnabled && state" :state="state" :busy="busy"/>
  <div v-if="loading&&route.query.configure!=='savings'" role="status" class="bank-loading"><span>연결한 계좌를 확인하고 있어요.</span><div aria-hidden="true" class="bank-skeleton-grid"><div v-for="n in 2" :key="n"><i></i><i></i><i></i></div></div></div>
  <AccountStatusPanel v-else-if="loadError" heading-id="bank-load-error" title="연결 계좌를 불러오지 못했어요." :description="loadError" error>
   <template #actions><button class="secondary" @click="retryLoad">다시 시도</button></template>
  </AccountStatusPanel>
  <AccountStatusPanel v-else-if="state&&!state.available&&route.query.configure!=='savings'" class="bank-unavailable" heading-id="bank-unavailable-title" title="실제 계좌 연결을 준비하고 있어요." description="계좌 연결이 가능해지면 여기에서 안내할게요."/>
  <template v-else-if="state&&!loading&&route.query.configure!=='savings'">
   <details v-if="!simulationControlsEnabled&&state.available" class="bank-inline-savings" @toggle="savingsOpen=($event.currentTarget as HTMLDetailsElement).open">
    <summary><UiIcon name="accounts"/><span><strong>저축 계좌 설정</strong><small>돈을 보낼 계좌와 모을 계좌를 정해요.</small></span><UiIcon name="chevron"/></summary>
    <OwnedSavingsSettings v-if="savingsOpen" :key="auth.member?.id" embedded :bank-state="state" :bank-busy="busy" :connecting="connecting" @connect="connect" />
   </details>
   <section v-if="!state.accounts.length&&(route.query.configure!=='savings'||state.environment!=='READ_ONLY')" class="bank-empty bank-register" aria-labelledby="bank-register-title">
    <div class="bank-welcome-art" aria-hidden="true"><span class="bank-welcome-orbit"></span><span class="bank-welcome-card"><UiIcon name="accounts"/><i></i><i></i></span><span class="bank-welcome-check"><UiIcon name="check"/></span></div>
    <span v-if="state.environment==='SANDBOX'" class="bank-register__badge">금융결제원 테스트 환경</span>
    <h2 id="bank-register-title">아직 연결한 계좌가 없어요.</h2><p>은행 인증을 마치면 연결한 계좌의 잔액과 거래내역을 확인할 수 있어요.</p>
    <button class="primary bank-connect" @click="connect()" :disabled="busy" :aria-busy="connecting">{{connecting?'인증 화면 여는 중…':'계좌 연결하기 →'}}</button>
    <ol class="bank-register-steps"><li><b>1</b><span>본인 인증</span></li><li><b>2</b><span>계좌 선택·동의</span></li><li><b>3</b><span>앱에서 확인</span></li></ol>
    <p class="bank-register__note">계좌번호와 은행 비밀번호는 금융결제원 인증 화면에서만 입력해요.<template v-if="state.environment==='SANDBOX'"> 테스트 정보로 등록한 계좌·잔액이 표시될 수 있어요.</template></p>
   </section>
   <template v-else-if="state.accounts.length">
    <div class="bank-workspace">
    <section class="bank-list" aria-labelledby="bank-list-title">
     <div class="bank-list-head"><div><h2 id="bank-list-title" class="bank-list-title">내 계좌 <span>{{state.accounts.length}}</span></h2><p>계좌마다 잔액과 거래내역을 볼 수 있어요.</p></div>
      <details v-if="state.refreshAvailable||state.renewAvailable" class="bank-tools" @toggle="manageToggle"><summary>연결 도구 <UiIcon name="chevron"/></summary><div><button v-if="state.refreshAvailable" class="bank-refresh-button" @click="refreshRegistration" :disabled="busy" aria-label="계좌 목록 새로고침" :aria-busy="refreshing"><UiIcon name="refresh" :class="{'bank-spinning':refreshing}"/>{{refreshing?'새로고침 중…':'계좌 목록 새로고침'}}</button><button v-if="state.renewAvailable" class="bank-refresh-button bank-renew-button" :disabled="busy" aria-label="인증 갱신" @click="renewAuthentication">{{renewing?'갱신 중…':'인증 갱신'}}</button><small>추가한 계좌가 안 보일 때 목록을 새로고침해 주세요.</small></div></details>
     </div>
     <p v-if="needsNumberRefresh" class="bank-number-notice">번호 표시를 다시 확인해야 해요. 연결 도구에서 계좌 목록을 새로고침해 주세요.</p>
     <div class="bank-account-grid"><template v-for="account in state.accounts" :key="account.id"><article class="bank-account" :class="{'bank-account--selected':isSelected(account),'bank-selection':isSelected(account),'bank-account--inactive':account.status!=='ACTIVE'}" :data-bank="account.bankCode">
      <div class="bank-account__head"><span class="bank-mark" aria-hidden="true">{{bankMonogram(account)}}</span><div><h3><button v-if="account.status==='ACTIVE'" type="button" class="bank-card-select" :disabled="busy" :aria-expanded="isSelected(account)&&canShowInquiry" :aria-controls="isSelected(account)&&canShowInquiry?'bank-account-detail':undefined" :aria-describedby="'bank-mask-'+account.id" @click="openInquiry(account)">{{account.bankName}}</button><template v-else>{{account.bankName}}</template></h3><p>{{account.label}}</p></div><span v-if="account.status==='EXPIRED'" class="bank-badge bank-badge--warning">인증 만료</span><span v-else-if="account.status==='REVOKING'" class="bank-badge bank-badge--warning">해제 확인 중</span><span v-else-if="isSelected(account)" class="bank-badge"><UiIcon name="check"/>선택됨</span></div>
      <strong :id="'bank-mask-'+account.id" class="bank-mask" :class="{'bank-mask--pending':account.numberDisplayReady===false}">{{numberLabel(account)}}</strong>
      <small v-if="account.numberDisplayReady===false" class="bank-mask-source">새로고침으로 번호 표시를 확인해 주세요.</small>
      <span v-if="state.transferConsentEnabled&&account.status==='ACTIVE'" class="bank-consent-state" :class="{'bank-consent-state--needed':!account.transferAgreed}">{{account.transferAgreed?'출금 동의 완료':'출금 동의 필요'}}</span>
      <p v-if="account.status==='REVOKING'" class="bank-account__notice">연결 해제를 다시 확인해 주세요.</p><p v-else-if="account.status==='EXPIRED'" class="bank-account__notice">계좌 추가하기에서 다시 인증해 주세요.</p>
      <div class="bank-account__actions">
       <details class="bank-account-manage" @toggle="manageToggle"><summary>계좌 관리 <UiIcon name="chevron"/></summary><div>
        <template v-if="state.transferConsentEnabled&&account.status==='ACTIVE'&&!account.transferAgreed"><button class="bank-consent-action" :disabled="busy" @click="connect(account)">출금 동의하기 ↗</button><small>이 계좌에서 돈을 보낼 때 필요한 동의예요. 동의만으로 돈이 나가지는 않아요.</small></template>
        <button v-if="isSelected(account)" class="bank-clear" :disabled="busy" @click="choose(null)">기본 조회 계좌 해제</button><button class="text-link bank-unlink" :disabled="busy" @click="askUnlink(account)">{{account.status==='REVOKING'?'해제 다시 시도':'연결 해제'}}</button>
       </div></details>
      </div>
     </article><div v-if="stackInquiry&&canShowInquiry&&isSelected(account)" :id="'bank-inquiry-inline-'+account.id" class="bank-inquiry-inline"></div></template></div>
     <p class="bank-list-hint">{{state.environment==='SANDBOX'?'테스트 API가 제공한 마스킹 번호예요.':'금융결제원이 제공한 마스킹 번호예요.'}}</p>
    </section>
    <div v-show="!stackInquiry||!canShowInquiry" id="bank-inquiry-main"></div>
    <Teleport :to="inquiryTarget" defer>
    <section v-if="selected&&canShowInquiry" id="bank-account-detail" ref="inquiryElement" tabindex="-1" class="bank-inquiry" aria-labelledby="bank-inquiry-title">
     <div class="bank-inquiry__heading"><div><p class="bank-section-label">선택한 계좌</p><h2 id="bank-inquiry-title">{{selected.bankName}}</h2><p class="bank-inquiry-mask">{{selected.mask}}</p></div><span class="bank-inquiry-symbol" aria-hidden="true"><UiIcon name="accounts"/></span></div>
     <div class="bank-query-tabs" @keydown="queryTabKeys" role="tablist" aria-label="계좌 조회 종류"><button id="bank-tab-balance" role="tab" :aria-selected="queryTab==='balance'" :tabindex="queryTab==='balance'?0:-1" aria-controls="bank-panel-balance" @click="queryTab='balance'">잔액</button><button id="bank-tab-transactions" role="tab" :aria-selected="queryTab==='transactions'" :tabindex="queryTab==='transactions'?0:-1" aria-controls="bank-panel-transactions" @click="queryTab='transactions'">거래내역</button><button v-if="state.registrationAvailable" id="bank-tab-registration" role="tab" :aria-selected="queryTab==='registration'" :tabindex="queryTab==='registration'?0:-1" aria-controls="bank-panel-registration" @click="queryTab='registration'">등록·동의</button></div>
     <div v-show="queryTab==='balance'" id="bank-panel-balance" role="tabpanel" aria-labelledby="bank-tab-balance" class="bank-query-panel">
      <div class="bank-query-heading"><div><h3>잔액 확인</h3><p>선택한 계좌의 잔액을 보여줘요.</p></div><button class="secondary bank-balance-button" :disabled="busy||!!queryBusy" @click="query('balance')">{{queryBusy==='balance'?'잔액 확인 중…':balance?'잔액 새로고침':'잔액 다시 확인'}}</button></div>
      <div v-if="balance" class="bank-balance" role="status"><div><small>계좌 잔액</small><strong>{{money(balance.balanceKrw)}}</strong></div><div><small>출금 가능 금액</small><strong>{{money(balance.availableKrw)}}</strong></div><p>{{balance.productName}}</p></div>
      <div v-if="!balance&&!queryError&&queryBusy!=='balance'" class="bank-query-empty"><UiIcon name="accounts"/><p>잔액을 불러올 준비 중이에요.</p></div>
     </div>
     <div v-show="queryTab==='transactions'" id="bank-panel-transactions" role="tabpanel" aria-labelledby="bank-tab-transactions" class="bank-query-panel"><div class="bank-query-heading"><div><h3>거래내역</h3><p>처음에는 이번 달 내역을 보여줘요. 기간이나 입출금 구분을 바꿀 수 있어요.</p></div><small>최대 93일</small></div>
           <form class="bank-inquiry__form" novalidate @submit.prevent="query('transactions')"><label>시작일<input ref="fromInput" v-model="fromDate" :aria-invalid="invalidDate==='from'?true:undefined" :aria-describedby="invalidDate==='from'?'bank-range-error':undefined" type="date" required :max="toDate||today" :disabled="busy||!!queryBusy"></label><label>종료일<input ref="toInput" v-model="toDate" :aria-invalid="invalidDate==='to'?true:undefined" :aria-describedby="invalidDate==='to'?'bank-range-error':undefined" type="date" required :min="fromDate" :max="today" :disabled="busy||!!queryBusy"></label><label>입출금 구분<select v-model="direction" :disabled="busy||!!queryBusy"><option value="A">전체</option><option value="I">입금</option><option value="O">출금</option></select></label><button class="primary" :disabled="busy||!!queryBusy">{{queryBusy==='transactions'?'내역 조회 중…':'조건 적용'}}</button></form><p v-if="rangeError" id="bank-range-error" class="alert" role="alert">{{rangeError}}</p>

           <div v-if="transactions" class="bank-transactions"><p v-if="!transactions.items.length" class="bank-inquiry__note bank-transactions-empty">조회된 거래내역이 없어요.<span>기간이나 입출금 구분을 바꿔 다시 확인해 보세요.</span></p><ol v-else><li v-for="(entry,index) in transactions.items" :key="index"><div><strong>{{entry.description||entry.type}}</strong><small>{{entry.date}} {{entry.time.slice(0,5)}} · {{entry.direction}}</small></div><div><strong :class="{'bank-credit':entry.direction==='입금'}">{{entry.direction==='입금'?'+':'−'}}{{money(entry.amountKrw)}}</strong><small>거래 후 {{money(entry.balanceAfterKrw)}}</small></div></li></ol><button v-if="transactions.nextCursor" class="secondary bank-more-button" :disabled="busy||!!queryBusy" @click="query('transactions',true)">다음 거래 더 보기</button></div>
      <p v-if="!transactions&&!queryError&&queryBusy!=='transactions'" class="bank-query-placeholder">조건을 바꿨다면 ‘조건 적용’을 눌러 주세요.</p>
     </div>
     <div v-if="state.registrationAvailable" v-show="queryTab==='registration'" id="bank-panel-registration" role="tabpanel" aria-labelledby="bank-tab-registration" class="bank-query-panel"><div class="bank-query-heading"><div><h3>등록·동의 정보</h3><p>계좌 등록 상태와 동의 내역을 확인해요.</p></div><button class="secondary bank-registration-button" :disabled="busy||!!queryBusy" @click="query('registration')">{{queryBusy==='registration'?'확인 중…':'등록·동의 확인'}}</button></div>
           <dl v-if="registration" class="bank-registration-info" aria-label="금융결제원 계좌 등록 정보"><div><dt>등록 상태</dt><dd>{{registration.active?'사용 중':'해지됨'}}</dd></div><div><dt>예금주</dt><dd>{{registration.holderMasked}}</dd></div><div><dt>계좌 종류</dt><dd>{{accountTypeLabel(registration.accountType)}}</dd></div><div><dt>번호 표시</dt><dd>{{registration.mask}}</dd></div><div><dt>조회 동의</dt><dd>{{registration.inquiryAgreed?'동의함':'미동의'}}<small v-if="registration.inquiryAgreed">{{consentTime(registration.inquiryAgreedAt)}}</small></dd></div><div><dt>출금 동의</dt><dd>{{registration.transferAgreed?'동의함':'미동의'}}<small v-if="registration.transferAgreed">{{consentTime(registration.transferAgreedAt)}}</small></dd></div></dl>

      <div v-if="state.transferConsentEnabled&&selected.transferAgreed&&registration&&!registration.transferAgreed" class="bank-consent-guide"><div><strong>출금 동의가 필요해요.</strong><p>금융결제원에서 같은 계좌를 선택하고 출금에 동의해 주세요. 인증 갱신만으로는 동의가 추가되지 않아요.</p></div><button class="secondary" :disabled="busy" @click="connect(selected)">출금 동의하기 ↗</button></div>
      <p v-if="!registration" class="bank-query-placeholder">등록·동의 확인을 누르면 최신 정보가 표시돼요.</p>
     </div>
     <p v-if="queryError" role="alert" class="alert">{{queryError}}</p><p v-if="queryBusy" role="status" class="bank-inquiry__note">선택한 계좌 정보를 확인하고 있어요.</p><p class="bank-inquiry__note bank-query-footnote">조회한 정보는 앱의 저축 기록이나 카드 보상에 반영되지 않아요.</p>
    </section>
    <section v-else class="bank-inquiry bank-inquiry-empty"><UiIcon name="accounts"/><h2>{{!selected?'계좌를 선택해 주세요.':'계좌 정보를 준비하고 있어요.'}}</h2><p>{{!selected?'목록에서 확인할 계좌를 선택해 주세요.':'번호 표시와 조회 설정을 확인한 뒤 이용할 수 있어요.'}}</p></section>
    </Teleport>
    </div>
    <details class="bank-register bank-guide"><summary><span><UiIcon name="shield"/>계좌 연결 안내</span><UiIcon name="chevron"/></summary><div class="bank-guide-body"><p>계좌 추가하기를 누르면 금융결제원 인증 화면이 열려요. 연결할 계좌의 필요한 권한에 동의하면 이 화면으로 돌아와요.</p><ol class="bank-register-steps"><li><b>1</b><span>본인 인증</span></li><li><b>2</b><span>계좌 선택·조회 동의</span></li><li><b>3</b><span>앱에서 확인</span></li></ol><p class="bank-register__note">계좌번호와 은행 비밀번호는 이 앱에 입력하지 않아요.<template v-if="state.environment==='SANDBOX'"> 현재 금융결제원 테스트 환경으로, 테스트 계좌·잔액이 표시될 수 있어요. 실제 송금은 진행되지 않아요.</template></p></div></details>
   </template>
  </template>
  <button v-else class="secondary" @click="load" :disabled="loading">다시 확인하기</button>
  <ModalDialog v-model:open="confirm" title="계좌 연결을 해제할까요?" labelled-by="bank-unlink-title" :locked="busy" class="bank-unlink-dialog"><div v-if="removing" class="bank-unlink-summary"><span class="bank-mark" :data-bank="removing.bankCode" aria-hidden="true">{{bankMonogram(removing)}}</span><div><strong>{{removing.bankName}}</strong><span>{{numberLabel(removing)}}</span></div></div><p>이 앱에서 해당 계좌를 조회하거나 선택할 수 없게 돼요. 다시 이용하려면 본인 인증과 계좌 연결이 필요해요.</p><p v-if="unlinkError" role="alert" class="alert">{{unlinkError}}</p><template #actions><div class="bank-dialog-actions"><button class="secondary" :disabled="busy" @click="confirm=false">취소</button><button class="primary bank-danger" :disabled="busy" @click="unlink">{{busy?'해제하는 중이에요…':'연결 해제'}}</button></div></template></ModalDialog>
 </section>
</template>

<style scoped>
.bank-accounts{max-width:960px;margin:0 auto;color:var(--ui-ink);--bank-muted:#5b6b5b;--bank-line:#d9dfd2}
.bank-accounts .back-link{margin:16px 0 20px;color:var(--bank-muted);gap:8px}
.bank-heading{display:flex;justify-content:space-between;align-items:center;gap:24px;margin-bottom:24px}
.bank-heading .eyebrow{font-size:12px;letter-spacing:.06em;color:var(--bank-muted);margin:0 0 8px}
.bank-heading h1{font-size:36px;letter-spacing:-1.4px;line-height:1.3;margin:0 0 12px}
.bank-heading p:last-child{font-size:15px;line-height:1.8;color:var(--bank-muted);margin:0;word-break:keep-all}
.bank-add{width:auto;min-width:168px;flex-shrink:0;margin:0;border-radius:14px;gap:8px}
.bank-add .ui-icon{width:18px;height:18px}
.bank-context{display:flex;gap:12px;align-items:center;flex-wrap:wrap;padding:0 0 24px;border-bottom:1px solid var(--bank-line);margin-bottom:28px}
.bank-environment{display:inline-flex;align-items:center;gap:6px;flex-shrink:0;font-size:12px;color:#526345;background:#e9eddf;padding:5px 10px;border-radius:20px;line-height:1.5}
.bank-environment i{width:5px;height:5px;border-radius:50%;background:#6b8151}
.bank-readonly{display:flex;align-items:center;gap:7px;font-size:13px;line-height:1.6;color:var(--bank-muted);margin:0}
.bank-readonly .ui-icon{width:16px;height:16px}
.bank-status{display:flex;align-items:flex-start;gap:10px;padding:14px 16px;border:1px solid #d2dfc7;border-radius:12px;margin:16px 0 24px;color:#314f3d;background:#eaf1e3;font-size:14px;line-height:1.7;scroll-margin-bottom:110px}
.bank-status .ui-icon{width:20px;height:20px;margin-top:2px}
.bank-list-head{display:flex;align-items:center;justify-content:space-between;gap:16px;margin-bottom:20px}
.bank-list-head>div:first-child{min-width:0;flex:1}
.bank-list-title{font-size:21px;line-height:1.4;letter-spacing:-.6px;margin:0 0 6px}
.bank-list-title span{font-size:17px;color:#667d57;margin-left:5px;font-weight:600}
.bank-list-head>div>p{font-size:13px;line-height:1.7;color:var(--bank-muted);margin:0}
.bank-refresh-button{display:inline-flex;align-items:center;justify-content:center;gap:7px;min-height:44px;padding:8px 12px;border:1px solid #d0d9c7;border-radius:12px;background:transparent;color:var(--ui-brand);font-size:14px;white-space:nowrap}
.bank-refresh-button .ui-icon{width:16px;height:16px}
.bank-number-notice{font-size:13px;line-height:1.8;padding:14px 16px;margin:0 0 16px;border:1px solid #e6d5b6;border-radius:12px;color:#795725;background:#f7f0e1;word-break:keep-all}
.bank-no-selection{display:flex;align-items:center;gap:10px;font-size:13px;line-height:1.7;padding:12px 16px;background:#eeefe7;border-radius:12px;color:var(--bank-muted);margin-bottom:16px}
.bank-no-selection .ui-icon{width:18px;height:18px}
.bank-account-grid{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:16px}
.bank-account{position:relative;min-width:0;border:1px solid var(--bank-line);border-radius:20px;padding:24px;background:#fafbf5;transition:border-color .18s,box-shadow .18s}
.bank-account--selected{border-color:#6c8662;background:linear-gradient(125deg,#edf2e5,#f7f9f1);box-shadow:inset 0 0 0 1px #6c8662}
.bank-account--inactive{background:#f0f0e9}
.bank-account__head{display:flex;align-items:center;gap:12px;min-height:44px}
.bank-account__head>div{min-width:0;flex:1}
.bank-mark{display:grid;place-items:center;flex-shrink:0;width:44px;height:44px;border-radius:14px;background:#e1e9d8;color:#415b3a;font-size:15px;font-weight:700;letter-spacing:-.5px}
[data-bank="004"] .bank-mark,.bank-mark[data-bank="004"]{background:#f2e8c8;color:#745d21}
[data-bank="003"] .bank-mark,.bank-mark[data-bank="003"]{background:#e1eaf1;color:#315d7d;font-size:13px}
[data-bank="088"] .bank-mark,[data-bank="020"] .bank-mark{background:#e0eaf2;color:#325e82}
[data-bank="081"] .bank-mark{background:#dcebe3;color:#2f6552}
[data-bank="090"] .bank-mark{background:#f1eab9;color:#5a5223}
.bank-account h3{font-size:18px;font-weight:650;letter-spacing:-.5px;line-height:1.5;margin:0 0 2px}
.bank-account__head p{font-size:12px;line-height:1.6;color:var(--bank-muted);margin:0;overflow-wrap:anywhere}
.bank-badge{display:inline-flex;align-items:center;gap:3px;font-size:11px;line-height:1.5;color:#3f5d38;background:#dfe9d5;border-radius:20px;padding:5px 8px;white-space:nowrap;flex-shrink:0;align-self:flex-start;margin-top:2px}
.bank-badge .ui-icon{width:13px;height:13px}
.bank-badge--warning{background:#eee5d0;color:#785626}
.bank-mask{display:block;font-size:25px;font-weight:600;line-height:1.4;margin:24px 0 6px;letter-spacing:1.5px;font-variant-numeric:tabular-nums;overflow-wrap:anywhere}
.bank-mask--pending{font-size:18px;letter-spacing:-.3px}
.bank-mask-source{display:block;font-size:11px;line-height:1.8;color:var(--bank-muted)}
.bank-account__notice{font-size:13px;line-height:1.8;color:#795725;margin:12px 0 0;word-break:keep-all}
.bank-account__actions{display:flex;align-items:center;justify-content:space-between;gap:12px;border-top:1px solid #dce3d4;padding-top:16px;margin-top:22px}
.bank-account__actions .secondary{min-height:44px;width:auto;flex:1;margin:0;border:1px solid #d3ddc9;border-radius:10px;background:#eef2e7;font-size:13px;padding:9px 12px}
.bank-clear{display:inline-flex;align-items:center;justify-content:center;min-height:44px;width:auto;padding:8px 2px;background:transparent;color:var(--bank-muted);font-size:13px;white-space:nowrap}
.bank-current-note{display:inline-flex;align-items:center;gap:5px;min-height:44px;flex:1;color:#49653f;font-size:12px}
.bank-current-note .ui-icon{width:16px;height:16px}
.bank-unlink{font-size:13px;min-height:44px;color:var(--bank-muted);text-decoration:none;padding:8px 2px;white-space:nowrap;flex-shrink:0;background:transparent}
.bank-unlink:hover{text-decoration:underline;color:#694d35}
.bank-list-hint{font-size:12px;line-height:1.8;color:var(--bank-muted);margin:14px 0 0;word-break:keep-all}
.bank-inquiry{border:1px solid var(--bank-line);border-radius:20px;padding:28px;background:#fafbf5;margin-top:32px;scroll-margin-block:24px 112px}
.bank-inquiry__heading{display:flex;align-items:center;justify-content:space-between;gap:20px}
.bank-section-label{font-size:12px;color:var(--bank-muted);margin:0 0 8px}
.bank-inquiry h2{font-size:23px;letter-spacing:-.7px;line-height:1.4;margin:0 0 4px}
.bank-inquiry-mask{font-size:14px;color:var(--bank-muted);letter-spacing:.7px;margin:0}
.bank-inquiry__heading .secondary{width:auto;min-width:110px;min-height:44px;margin:0;border-radius:12px;border:1px solid #d0dbc5;background:#edf2e4;font-size:13px}
.bank-inquiry__note{font-size:12px;color:var(--bank-muted);line-height:1.8;margin:14px 0 0;word-break:keep-all}
.bank-test-note{display:inline-block;background:#eeefe5;border-radius:6px;padding:4px 8px;margin:16px 0 0;font-size:11px}
.bank-balance{display:grid;grid-template-columns:1fr 1fr;gap:20px 24px;padding:24px;margin:20px 0 0;border:1px solid #d5dfc9;background:linear-gradient(115deg,#e7eedd,#f1f4e9);border-radius:14px}
.bank-balance small{display:block;font-size:12px;color:var(--bank-muted);margin-bottom:8px}
.bank-balance strong{font-size:26px;letter-spacing:-.8px;overflow-wrap:anywhere;font-variant-numeric:tabular-nums}
.bank-balance p{grid-column:1/-1;font-size:12px;color:var(--bank-muted);margin:0}
.bank-transactions-heading{display:flex;justify-content:space-between;align-items:center;gap:12px;border-top:1px solid var(--bank-line);padding-top:24px;margin-top:24px}
.bank-transactions-heading h3{font-size:17px;letter-spacing:-.4px;margin:0}
.bank-transactions-heading span{font-size:11px;color:var(--bank-muted)}
.bank-inquiry__form{display:grid;grid-template-columns:minmax(0,1fr) minmax(0,1fr) minmax(0,.75fr) auto;gap:12px;align-items:end;margin-top:20px}
.bank-inquiry__form label{display:grid;gap:8px;min-width:0;font-size:12px;color:var(--bank-muted)}
.bank-inquiry__form input,.bank-inquiry__form select{width:100%;min-width:0;max-width:100%;box-sizing:border-box;min-height:48px;border:1px solid #cbd5c1;border-radius:10px;padding:10px 12px;background:#fdfdf8;color:var(--ui-ink);font:inherit;font-size:14px;line-height:1.5}
.bank-inquiry__form input::-webkit-date-and-time-value{text-align:left}
.bank-inquiry__form .primary{width:auto;min-height:48px;margin:0;border-radius:10px;font-size:13px;padding:10px 18px}
.bank-transactions ol{list-style:none;padding:0;margin:20px 0 0}
.bank-transactions li{display:flex;justify-content:space-between;gap:20px;border-top:1px solid var(--bank-line);padding:18px 0}
.bank-transactions li>div{min-width:0;overflow-wrap:anywhere}
.bank-transactions li>div:last-child{text-align:right;max-width:60%;flex-shrink:0}
.bank-transactions strong{display:block;font-size:14px;font-weight:600;line-height:1.7}
.bank-transactions .bank-credit{color:#386843}
.bank-transactions small{display:block;font-size:11px;color:var(--bank-muted);line-height:1.8;margin-top:4px}
.bank-more-button{margin-bottom:0;border-radius:10px}
.bank-transactions-empty{text-align:center;border:1px dashed var(--bank-line);border-radius:12px;padding:24px 16px}
.bank-transactions-empty span{display:block;font-size:12px;margin-top:6px}
.bank-register-steps{display:flex;list-style:none;padding:0;margin:28px 0;gap:24px;justify-content:center}
.bank-register-steps li{display:flex;gap:7px;align-items:center;font-size:12px;color:var(--bank-muted);line-height:1.7}
.bank-register-steps li b{display:grid;place-items:center;width:22px;height:22px;flex-shrink:0;border-radius:50%;background:#e4ebda;color:#49653f;font-size:11px}
.bank-register__note{font-size:12px;line-height:1.9;color:var(--bank-muted);margin:0;word-break:keep-all}
.bank-guide{margin-top:28px;border-block:1px solid var(--bank-line)}
.bank-guide summary{display:flex;align-items:center;justify-content:space-between;gap:12px;min-height:64px;padding:12px 4px;cursor:pointer;list-style:none;color:var(--bank-muted);font-size:14px}
.bank-guide summary::-webkit-details-marker{display:none}
.bank-guide summary>span{display:flex;gap:8px;align-items:center}
.bank-guide summary .ui-icon{width:18px;height:18px}
.bank-guide summary>.ui-icon{width:15px;height:15px;transform:rotate(90deg);transition:transform .18s}
.bank-guide[open] summary>.ui-icon{transform:rotate(-90deg)}
.bank-guide-body{padding:4px 4px 24px}
.bank-guide-body>p:first-child{font-size:13px;line-height:1.9;color:var(--bank-muted);margin:0;word-break:keep-all}
.bank-guide .bank-register-steps{justify-content:flex-start;margin:20px 0}
.bank-guide .bank-register__note{border-top:1px solid var(--bank-line);padding-top:16px}
.bank-empty{padding:40px 32px;text-align:center;border:1px solid var(--bank-line);border-radius:24px;background:#f9faf3}
.bank-empty h2{font-size:26px;letter-spacing:-.9px;line-height:1.4;margin:16px 0 12px}
.bank-empty>p:not(.bank-register__note){font-size:14px;line-height:1.9;color:var(--bank-muted);margin:0;word-break:keep-all}
.bank-empty .primary,.bank-empty .secondary{width:100%;max-width:320px;min-height:52px;margin:24px auto 0;border-radius:12px;font-size:15px}
.bank-empty .bank-register__note{max-width:560px;border-top:1px solid var(--bank-line);padding-top:20px;margin:0 auto}
.bank-register__badge{display:inline-block;font-size:11px;color:#506641;background:#e4ebd9;padding:5px 10px;border-radius:20px}
.bank-welcome-art{position:relative;width:156px;height:130px;margin:0 auto 24px}
.bank-welcome-orbit{position:absolute;inset:0 14px;border-radius:50%;background:#e5ebdb}
.bank-welcome-card{position:absolute;inset:22px 10px 15px 16px;display:flex;flex-direction:column;align-items:flex-start;gap:8px;padding:16px 20px;border-radius:14px;background:#34523e;color:#f0f5e7;box-shadow:0 10px 18px #314f3d18;transform:rotate(-9deg)}
.bank-welcome-card .ui-icon{width:27px;height:27px}
.bank-welcome-card i{width:50px;height:3px;border-radius:2px;background:#a2b592}
.bank-welcome-card i:last-child{width:29px;background:#738c66}
.bank-welcome-check{position:absolute;right:0;bottom:8px;display:grid;place-items:center;width:38px;height:38px;border-radius:50%;border:4px solid #f9faf3;background:#b3c899;color:#314f3d}
.bank-welcome-check .ui-icon{width:22px;height:22px}
.bank-empty-icon{display:grid;place-items:center;width:70px;height:70px;margin:0 auto 24px;border-radius:50%;background:#e4ebda;color:#6b8457}
.bank-empty-icon .ui-icon{width:34px;height:34px}
.bank-loading>span{display:block;font-size:14px;color:var(--bank-muted);margin-bottom:24px}
.bank-skeleton-grid{display:grid;grid-template-columns:1fr 1fr;gap:16px}
.bank-skeleton-grid>div{padding:24px;border:1px solid var(--bank-line);border-radius:20px;background:#f9faf3}
.bank-skeleton-grid i{display:block;width:48%;height:16px;border-radius:6px;background:#e4e9dc;margin:0 0 24px}
.bank-skeleton-grid i:first-child{height:40px;width:40px;border-radius:12px}
.bank-skeleton-grid i:last-child{width:75%;margin:0}
.bank-unlink-summary{display:flex;align-items:center;gap:12px;padding:16px;background:#eef1e7;border-radius:12px;margin-bottom:20px}
.bank-unlink-summary>div{display:grid;gap:4px;min-width:0}
.bank-unlink-summary strong{font-size:16px}
.bank-unlink-summary>div>span{font-size:14px;color:var(--bank-muted);overflow-wrap:anywhere}
.bank-dialog-actions{display:grid;grid-template-columns:1fr 1fr;gap:12px}
.bank-dialog-actions>*{margin:0;min-height:48px}
.bank-spinning{animation:bank-spin 1s linear infinite}
@keyframes bank-spin{to{transform:rotate(360deg)}}
@media(hover:hover){.bank-account:not(.bank-account--inactive):hover{border-color:#849975}.bank-refresh-button:hover{background:#e8eee0}.bank-clear:hover{text-decoration:underline}}
@media(max-width:700px){.bank-heading{align-items:flex-start;gap:16px}.bank-heading h1{font-size:30px}.bank-add{min-width:0;font-size:13px;padding:10px 14px;border-radius:12px}.bank-add .ui-icon{display:none}.bank-account-grid,.bank-skeleton-grid{grid-template-columns:minmax(0,1fr)}.bank-inquiry{padding:22px}.bank-inquiry__form{grid-template-columns:1fr 1fr}.bank-guide .bank-register-steps{flex-wrap:wrap;gap:12px 24px}}
@media(max-width:440px){.bank-accounts .back-link{margin:8px 0 12px}.bank-heading{position:relative;margin-bottom:20px}.bank-heading h1{font-size:28px;letter-spacing:-1px;margin-bottom:10px}.bank-heading .eyebrow{margin-bottom:8px}.bank-heading p:last-child{font-size:13px;max-width:100%}.bank-heading>div{min-width:0;width:100%}.bank-add{position:absolute;right:0;top:22px;font-size:12px;min-height:44px;padding:8px 10px;border:1px solid #bdcbb2;background:transparent;color:var(--ui-brand)}.bank-heading:has(.bank-add) h1{padding-right:110px;font-size:26px}.bank-context{gap:8px;padding-bottom:20px;margin-bottom:24px}.bank-readonly{font-size:11px;gap:5px}.bank-readonly .ui-icon{width:14px;height:14px}.bank-environment{font-size:10px;padding:4px 8px}.bank-list-head{flex-wrap:wrap;gap:12px;margin-bottom:16px}.bank-list-title{font-size:20px}.bank-list-title span{font-size:16px}.bank-list-head>div>p{font-size:12px}.bank-refresh{margin-left:auto}.bank-refresh-button{font-size:11px;min-height:44px;gap:5px;padding:8px 9px;border-radius:10px}.bank-refresh-button .ui-icon{width:14px;height:14px}.bank-account{padding:20px;border-radius:18px}.bank-account__head{gap:10px}.bank-account h3{font-size:17px}.bank-mark{width:40px;height:40px;border-radius:12px;font-size:14px}.bank-badge{font-size:10px;padding:4px 7px}.bank-mask{font-size:24px;margin-top:22px}.bank-account__actions{padding-top:14px;margin-top:20px}.bank-mask-source{font-size:10px}.bank-list-hint{font-size:11px}.bank-inquiry{padding:20px;margin-top:24px;border-radius:18px}.bank-inquiry h2{font-size:21px}.bank-inquiry__heading{gap:12px}.bank-inquiry__heading .secondary{min-width:88px;padding:9px 12px;font-size:12px}.bank-inquiry__form{gap:14px 10px}.bank-inquiry__form input,.bank-inquiry__form select{padding:10px 8px;font-size:13px}.bank-inquiry__form .primary{font-size:12px;padding:10px}.bank-balance{gap:20px;padding:18px}.bank-balance strong{font-size:22px}.bank-transactions li{gap:12px}.bank-transactions strong{font-size:13px}.bank-transactions small{font-size:10px}.bank-empty{padding:32px 20px;border-radius:20px}.bank-empty h2{font-size:23px}.bank-empty>p:not(.bank-register__note){font-size:13px}.bank-register-steps{gap:12px;margin:24px 0;flex-wrap:wrap}.bank-register-steps li{gap:5px;font-size:11px}.bank-register-steps li b{width:20px;height:20px;font-size:10px}.bank-register__note{font-size:11px}.bank-guide summary{font-size:13px}.bank-welcome-art{transform:scale(.9);margin-bottom:12px}.bank-status{font-size:13px}}
@media(max-width:350px){.bank-heading:has(.bank-add) h1{font-size:24px;padding-right:100px;letter-spacing:-1.3px}.bank-heading h1{font-size:26px}.bank-add{font-size:11px;padding:8px}.bank-list-head{align-items:stretch}.bank-refresh{margin-left:0;width:100%}.bank-refresh-button{width:100%;font-size:12px}.bank-context{gap:8px;align-items:flex-start;flex-direction:column}.bank-balance{grid-template-columns:1fr}.bank-transactions li{flex-direction:column;gap:6px}.bank-transactions li>div:last-child{max-width:100%}.bank-register-steps{flex-direction:column;align-items:center;gap:10px}.bank-guide .bank-register-steps{align-items:flex-start}.bank-account__head{flex-wrap:wrap}.bank-badge{margin-left:auto}.bank-inquiry__form{grid-template-columns:minmax(0,1fr)}}
@media(max-width:440px){.bank-refresh-button{font-size:12px}.bank-account__head p{font-size:13px}.bank-mask-source{font-size:12px}.bank-readonly{font-size:12px}.bank-account__actions .secondary,.bank-clear,.bank-unlink{font-size:13px}.bank-list-hint,.bank-register__note,.bank-inquiry__note{font-size:12px}.bank-register-steps li{font-size:12px}.bank-list-head>div:first-child{flex-basis:140px}.bank-transactions small{font-size:12px}}
@media(max-width:350px){.bank-list-head>div:first-child{flex-basis:100%}.bank-account__actions{gap:9px}.bank-current-note{font-size:11px;gap:3px}.bank-current-note .ui-icon{width:13px;height:13px}.bank-account__actions .secondary{padding-inline:8px}}
@media(prefers-reduced-motion:reduce){.bank-spinning{animation:none}.bank-account,.bank-guide summary>.ui-icon{transition:none}}
</style>

<style scoped>
.bank-refresh{display:flex;gap:8px;flex-wrap:wrap}.bank-inquiry__actions{display:flex;gap:8px;flex-wrap:wrap;justify-content:flex-end}.bank-registration-info{margin:20px 0 0;padding:20px;background:#edf2e5;border:1px solid #d1ddc5;border-radius:14px;display:grid;grid-template-columns:1fr 1fr;gap:18px}.bank-registration-info>div{min-width:0}.bank-registration-info dt{font-size:12px;color:var(--bank-muted);margin-bottom:6px}.bank-registration-info dd{margin:0;font-size:15px;font-weight:600;overflow-wrap:anywhere}.bank-registration-info small{display:block;font-size:11px;font-weight:400;color:var(--bank-muted);margin-top:6px}@media(max-width:600px){.bank-list-head:has(.bank-renew-button){flex-direction:column;align-items:stretch}.bank-list-head:has(.bank-renew-button)>div:first-child{flex:0 1 auto}.bank-list-head:has(.bank-renew-button) .bank-refresh{margin-left:0}.bank-inquiry__heading:has(.bank-registration-button){align-items:stretch;flex-direction:column}.bank-inquiry__actions{justify-content:stretch}.bank-inquiry__actions>.secondary{flex:1}.bank-registration-info{padding:16px;gap:18px 12px}.bank-refresh .bank-renew-button{width:auto;flex-shrink:0}.bank-refresh:has(.bank-renew-button)>.bank-refresh-button:first-child{width:auto;flex:1}}
</style>

<style scoped>
.bank-accounts{max-width:1080px;--bank-muted:#71806b;--bank-line:#dce3d6}.bank-heading{margin-bottom:20px;gap:24px}.bank-heading h1{font-size:34px;letter-spacing:-1.3px}.bank-heading p:last-child{font-size:14px;max-width:550px}.bank-heading .eyebrow{font-size:10px;letter-spacing:1.4px}.bank-add{min-width:148px;min-height:48px;border-radius:12px;font-size:14px;background:#425c47}.bank-context{padding:0 0 20px;margin-bottom:28px;border-bottom:1px solid var(--bank-line);gap:10px}.bank-environment{font-size:11px;background:#e9efdf}.bank-readonly{font-size:12px}.bank-status{font-size:13px;background:#edf2e7;border-color:#dce3d6}
.bank-workspace{display:grid;grid-template-columns:minmax(280px,.85fr) minmax(0,1.4fr);gap:28px;align-items:start}.bank-list{min-width:0}.bank-list-head{position:relative;z-index:3;display:flex;flex-wrap:nowrap;flex-direction:row;align-items:center;gap:12px;margin-bottom:16px}.bank-list-head>div:first-child{flex:1;flex-basis:auto}.bank-list-title{font-size:18px;margin:0 0 5px;font-weight:600}.bank-list-title span{display:inline-grid;place-items:center;min-width:24px;height:24px;padding:0 6px;margin-left:4px;border-radius:20px;background:#e9efdf;font-size:12px}.bank-list-head>div>p{font-size:12px;line-height:1.7}
.bank-tools{position:relative;flex-shrink:0}.bank-tools summary,.bank-account-manage summary{display:flex;align-items:center;justify-content:center;gap:6px;min-height:44px;cursor:pointer;list-style:none;color:#52694e;font-size:12px}.bank-tools summary::-webkit-details-marker,.bank-account-manage summary::-webkit-details-marker{display:none}.bank-tools summary .ui-icon,.bank-account-manage summary .ui-icon{width:12px;height:12px;transform:rotate(90deg)}.bank-tools[open] summary .ui-icon,.bank-account-manage[open] summary .ui-icon{transform:rotate(-90deg)}.bank-tools>div,.bank-account-manage>div{position:absolute;right:0;top:calc(100% + 4px);width:232px;max-width:calc(100vw - 64px);padding:10px;border:1px solid #d5decd;border-radius:14px;background:#fafbf5;box-shadow:0 12px 32px #314f3d16;z-index:5}.bank-tools button,.bank-account-manage>div>button{display:flex;align-items:center;justify-content:flex-start;width:100%;min-height:44px;margin:0;padding:10px 12px;border:0;border-radius:8px;background:transparent;text-align:left;white-space:normal;color:#425c47;font-size:13px;line-height:1.6}.bank-tools button:hover,.bank-account-manage>div>button:hover{background:#edf2e5}.bank-tools small,.bank-account-manage small{display:block;padding:8px 12px;font-size:11px;color:var(--bank-muted);line-height:1.8}.bank-tools .ui-icon{width:16px;height:16px}.bank-account-manage .bank-unlink{color:#8a6047}
.bank-account-grid{grid-template-columns:minmax(0,1fr);gap:12px}.bank-account{padding:20px;border:1px solid #dce3d6;border-radius:16px;background:#f8f9f2;transition:border-color 180ms}.bank-account--selected{border-color:#a8ba9a;background:linear-gradient(120deg,#edf2e5,#f7f8ef);box-shadow:inset 3px 0 #779068}.bank-account:has(.bank-account-manage[open]){z-index:4}.bank-account__head{gap:10px;min-height:40px;flex-wrap:nowrap}.bank-mark{width:38px;height:38px;border-radius:12px;font-size:13px}.bank-account h3{font-size:16px;line-height:1.5;font-weight:600;margin:0}.bank-account__head p{font-size:12px;line-height:1.6}.bank-badge{font-size:10px;padding:4px 7px;margin:0;background:#e1ead8}.bank-badge .ui-icon{width:12px;height:12px}.bank-mask{font-size:21px;font-weight:550;letter-spacing:1px;margin:14px 0 6px}.bank-mask--pending{font-size:16px;letter-spacing:0}.bank-mask-source{font-size:11px}.bank-consent-state{display:inline-block;font-size:11px;color:#647a56;line-height:1.8}.bank-consent-state--needed{color:#97733d}.bank-account__notice{font-size:12px;margin:8px 0 0}.bank-account__actions{display:flex;align-items:center;gap:16px;border:0;padding:0;margin:14px 0 0;min-height:44px}.bank-account__actions>.secondary{flex:1;min-height:44px;margin:0;padding:9px 12px;border:1px solid #d5dfca;border-radius:9px;background:#eef2e6;font-size:12px}.bank-current-note{flex:1;font-size:12px}.bank-account-manage{position:relative;flex-shrink:0}.bank-account-manage summary{padding:0 6px}.bank-list-hint{font-size:11px;line-height:1.8;margin-top:14px}.bank-number-notice{font-size:12px;padding:12px 14px}
.bank-inquiry{min-width:0;min-height:420px;padding:28px;margin:0;border:1px solid #dce3d6;border-radius:20px;background:linear-gradient(135deg,#f0f2e9,#f8f5ed 75%,#edf0ef);scroll-margin-block:24px 112px}.bank-inquiry__heading,.bank-inquiry__heading:has(.bank-registration-button){display:flex;flex-direction:row;align-items:center;justify-content:space-between;gap:16px}.bank-inquiry h2{font-size:24px;line-height:1.5;margin:0 0 4px;letter-spacing:-.8px}.bank-section-label{font-size:11px;letter-spacing:1px;margin:0 0 8px}.bank-inquiry-mask{font-size:14px;letter-spacing:1px}.bank-inquiry-symbol{display:grid;place-items:center;width:50px;height:50px;flex-shrink:0;border:1px solid #dce3d6;border-radius:16px;color:#728568;background:#f6f7ed}.bank-inquiry-symbol .ui-icon{width:24px;height:24px}
.bank-query-tabs{display:flex;gap:4px;padding:5px;margin:26px 0 0;border:1px solid #dce3d6;border-radius:12px;background:#e9ede1}.bank-query-tabs button{flex:1;min-width:0;min-height:44px;padding:10px 8px;font-size:13px;border:0;border-radius:8px;background:transparent;color:#71806b;line-height:1.6;white-space:nowrap}.bank-query-tabs [aria-selected=true]{color:#314f3d;background:#fafbf5;box-shadow:0 2px 8px #314f3d08;font-weight:600}.bank-query-panel{padding-top:26px;min-width:0}.bank-query-heading{display:flex;justify-content:space-between;align-items:center;gap:16px;margin-bottom:20px}.bank-query-heading>div{min-width:0}.bank-query-heading h3{font-size:17px;line-height:1.6;margin:0 0 4px;font-weight:600;letter-spacing:-.4px}.bank-query-heading p{font-size:12px;line-height:1.8;color:var(--bank-muted);margin:0;word-break:keep-all}.bank-query-heading>small{font-size:11px;white-space:nowrap;color:var(--bank-muted)}.bank-query-heading>.secondary{width:auto;min-width:104px;min-height:44px;margin:0;padding:10px 14px;border:1px solid #cdd9c1;border-radius:10px;background:#e7eedc;font-size:12px;white-space:nowrap;flex-shrink:0}.bank-query-empty{display:grid;place-items:center;gap:12px;min-height:140px;margin:0;padding:24px 16px;text-align:center;border:1px dashed #d6dfcc;border-radius:14px;color:#839177}.bank-query-empty .ui-icon{width:26px;height:26px}.bank-query-empty p,.bank-query-placeholder{font-size:12px;color:var(--bank-muted);line-height:1.9;word-break:keep-all}.bank-query-placeholder{padding:22px 0;text-align:center;margin:0}.bank-query-footnote{padding-top:18px;border-top:1px solid #dce3d6;margin-top:24px;font-size:11px}
.bank-balance{grid-template-columns:minmax(0,1fr);gap:20px;padding:22px;margin:0;background:#fafbf5;border:1px solid #dce3d6;border-radius:14px}.bank-balance>div+div{padding-top:18px;border-top:1px solid #e1e6d9}.bank-balance small{font-size:12px;margin-bottom:6px}.bank-balance strong{font-size:28px;line-height:1.4;font-weight:550;color:#425c47}.bank-balance>div+div strong{font-size:21px}.bank-balance p{font-size:12px}
.bank-inquiry__form{display:grid;grid-template-columns:minmax(0,1fr) minmax(0,1fr);gap:16px 12px;margin:0}.bank-inquiry__form label{font-size:12px;gap:8px}.bank-inquiry__form input,.bank-inquiry__form select{font-size:16px;min-height:46px;padding:10px;max-width:100%;background:#fafbf5}.bank-inquiry__form .primary{min-height:46px;width:100%;border-radius:10px;font-size:13px;padding:10px 12px;white-space:normal}.bank-transactions li{gap:14px;padding:16px 0;flex-direction:row}.bank-transactions li>div:last-child{max-width:55%;text-align:right}.bank-transactions small{font-size:11px}.bank-transactions strong{font-size:13px}.bank-transactions-empty{margin-top:20px}.bank-registration-info{padding:20px;margin:0;gap:22px 16px;grid-template-columns:minmax(0,1fr) minmax(0,1fr);border:1px solid #dce3d6;background:#fafbf5;border-radius:14px}.bank-registration-info dt{font-size:11px;margin:0 0 6px;color:var(--bank-muted)}.bank-registration-info dd{font-size:14px;font-weight:550}.bank-registration-info small{font-size:11px;line-height:1.8;font-weight:400}.bank-consent-guide{display:flex;flex-direction:column;align-items:flex-start;gap:14px;padding:18px;margin-top:18px;border:1px solid #e0d7bd;border-radius:12px;background:#f6f1e4}.bank-consent-guide strong{font-size:13px;font-weight:600;color:#79623e}.bank-consent-guide p{font-size:12px;line-height:1.9;color:#8b7956;margin:6px 0 0;word-break:keep-all}.bank-consent-guide .secondary{width:auto;min-height:44px;margin:0;border:1px solid #d8ccb0;border-radius:8px;background:transparent;font-size:12px;padding:10px 14px}.bank-inquiry-empty{display:flex;flex-direction:column;align-items:center;justify-content:center;gap:14px;text-align:center}.bank-inquiry-empty>.ui-icon{width:36px;height:36px;color:#829276}.bank-inquiry-empty h2{font-size:21px;margin:0}.bank-inquiry-empty p{max-width:310px;margin:0;font-size:13px;line-height:1.9;color:var(--bank-muted)}
.bank-guide{margin-top:32px}.bank-guide summary{font-size:13px}.bank-guide summary>.ui-icon{transform:rotate(90deg)}
@media(max-width:850px){.bank-workspace{grid-template-columns:minmax(0,1fr);gap:28px}.bank-account-grid{grid-template-columns:repeat(2,minmax(0,1fr))}.bank-heading h1{font-size:30px}.bank-inquiry{min-height:0}.bank-balance{grid-template-columns:minmax(0,1fr) minmax(0,1fr)}.bank-balance>div+div{border-top:0;padding-top:0}.bank-inquiry__form{grid-template-columns:minmax(0,1fr) minmax(0,1fr) minmax(0,.8fr) auto}}
@media(max-width:600px){.bank-heading{position:static;flex-direction:column;align-items:stretch;gap:18px;margin-bottom:18px}.bank-heading:has(.bank-add) h1{padding-right:0;font-size:29px;letter-spacing:-1.2px}.bank-heading h1{font-size:29px}.bank-heading .bank-add{position:static;inset:auto;align-self:flex-start;min-width:0;min-height:44px;margin:0;padding:10px 16px;font-size:13px;border-radius:10px}.bank-heading p:last-child{font-size:13px}.bank-context{flex-direction:row;align-items:center;gap:8px;padding-bottom:18px;margin-bottom:22px}.bank-readonly{font-size:11px;line-height:1.8}.bank-readonly .ui-icon{display:none}.bank-list-head{flex-direction:row;align-items:center;gap:10px;margin-bottom:14px}.bank-list-head>div:first-child{flex:1;flex-basis:auto}.bank-list-title{font-size:18px}.bank-tools summary{font-size:12px}.bank-account-grid{grid-template-columns:minmax(0,1fr);gap:12px}.bank-account{padding:18px;border-radius:14px}.bank-account h3{font-size:16px}.bank-account__head{flex-wrap:nowrap}.bank-account__head p{font-size:12px}.bank-badge{font-size:10px;margin-left:0}.bank-mask{font-size:21px;margin-top:12px}.bank-account__actions{margin-top:12px;gap:16px}.bank-account__actions>.secondary{font-size:12px;min-height:44px}.bank-inquiry{padding:22px;border-radius:18px}.bank-inquiry h2{font-size:23px}.bank-query-tabs{margin-top:22px}.bank-query-tabs button{font-size:12px;padding:10px 6px}.bank-query-panel{padding-top:22px}.bank-query-heading{align-items:flex-start;gap:12px}.bank-query-heading h3{font-size:16px}.bank-query-heading p{font-size:12px}.bank-query-heading>.secondary{min-width:0;min-height:44px;font-size:12px;padding:10px 12px}.bank-balance{grid-template-columns:minmax(0,1fr);padding:20px}.bank-balance>div+div{padding-top:16px;border-top:1px solid #e1e6d9}.bank-inquiry__form{grid-template-columns:minmax(0,1fr) minmax(0,1fr);gap:16px}.bank-inquiry__form label:has(input[type=date]){grid-column:1/-1}.bank-inquiry__form input,.bank-inquiry__form select{padding:10px 8px}.bank-inquiry__form .primary{font-size:12px}.bank-registration-info{padding:16px;gap:20px 12px}.bank-registration-info dd{font-size:13px}.bank-query-empty{min-height:130px}.bank-transactions li{gap:10px}.bank-transactions strong{font-size:13px}.bank-transactions small{font-size:11px}.bank-list-hint,.bank-query-footnote{font-size:11px}}
@media(prefers-reduced-motion:reduce){.bank-account{transition:none}}
.bank-heading .bank-add{color:#fff}.bank-list-head:has(.bank-renew-button){flex-direction:row;align-items:center}.bank-list-head:has(.bank-renew-button)>div:first-child{flex:1;flex-basis:auto}
</style>
<style scoped>
.bank-heading h2{margin:0 0 4px;font-size:clamp(17px,4.5vw,24px);line-height:1.35;color:var(--ui-ink)}
@media(max-width:390px){.bank-heading h2{word-break:keep-all}}

.bank-inline-savings{margin:0 0 16px;border:1px solid var(--ui-border);border-radius:14px;background:var(--ui-surface);padding:0 12px}
.bank-inline-savings>summary{display:flex;align-items:center;gap:10px;min-height:58px;padding:8px 0;cursor:pointer;list-style:none;color:var(--ui-ink)}
.bank-inline-savings>summary::-webkit-details-marker{display:none}
.bank-inline-savings>summary>span{flex:1;min-width:0}
.bank-inline-savings>summary strong,.bank-inline-savings>summary small{display:block}
.bank-inline-savings>summary small{margin-top:3px;color:var(--bank-muted);font-size:12px;word-break:keep-all}
.bank-inline-savings>summary>.ui-icon{width:18px;height:18px;flex:none;color:#355776}
.bank-inline-savings>summary>.ui-icon:last-child{transform:rotate(90deg)}
.bank-inline-savings[open]>summary>.ui-icon:last-child{transform:rotate(-90deg)}
.bank-inline-savings[open]{padding-bottom:12px}
/* Connected-account workspace: one action bar, then the account list and inquiry. */
.bank-connection-bar{display:flex;align-items:center;justify-content:space-between;flex-wrap:wrap;gap:8px 14px;margin:0 0 14px;padding:10px 12px;border:1px solid var(--ui-border);border-radius:14px;background:var(--ui-surface)}
.bank-connection-bar .bank-context{display:flex;align-items:center;flex-wrap:wrap;gap:5px 8px;min-width:0;flex:1 1 176px;margin:0;padding:0;border:0}
.bank-connection-bar .bank-readonly{margin:0;word-break:keep-all}
.bank-connection-actions{display:flex;align-items:center;flex-wrap:wrap;gap:7px;max-width:100%}
.bank-connection-actions .bank-add{position:static;display:inline-flex;align-items:center;justify-content:center;gap:5px;width:auto;min-width:0;min-height:44px;margin:0;padding:7px 11px;font-size:12px;line-height:1.4;text-align:center;white-space:normal;border-radius:10px}
.bank-connection-actions .bank-add{background:#355776;border-color:#355776;color:#fff}
.bank-connection-actions .bank-add:hover:not(:disabled){background:#274764;border-color:#274764;color:#fff}
.bank-connection-actions .bank-add .ui-icon{display:block;width:15px;height:15px;flex:none}
.bank-workspace .bank-list,.bank-workspace .bank-inquiry{min-width:0;margin-top:0;border-radius:16px;background:var(--ui-surface);box-shadow:none}
.bank-list-head{gap:8px}.bank-list-head p{margin:3px 0 0}
.bank-account{padding:clamp(12px,3.5vw,18px);border-radius:14px;background:var(--ui-surface)}
.bank-account--selected{border-color:#8daac3;background:#edf4fa;box-shadow:inset 3px 0 #6e97b6}
.bank-account__head>div{min-width:0}.bank-account__head h3,.bank-account__head p{overflow-wrap:anywhere}
.bank-account .bank-mask{margin:9px 0 4px;overflow-wrap:anywhere}
.bank-account__actions{gap:8px;margin-top:8px}.bank-account__actions>.secondary{background:#f3f6f7;border-color:#ccdbe5;white-space:normal}
.bank-card-select{border:0;color:inherit;background:none;padding:0;text-align:left;font:inherit;cursor:pointer}
.bank-card-select::after{content:"";position:absolute;inset:0;border-radius:inherit}
.bank-account:has(.bank-card-select:not(:disabled)):hover{border-color:#759bb8}
.bank-card-select:focus-visible::after{outline:2px solid #355776;outline-offset:2px}
.bank-account__actions{justify-content:flex-end}
.bank-account-manage{z-index:1}
.bank-inquiry-inline{min-width:0}
@media(max-width:850px){.bank-account-grid{grid-template-columns:minmax(0,1fr)}}
.bank-workspace .bank-inquiry{padding:clamp(14px,3.5vw,24px);min-height:0}
.bank-inquiry .bank-query-tabs{margin:15px 0 0;background:#eef3f6;border-color:#d0dfe9}
.bank-inquiry .bank-query-tabs button{color:#4c6071}
.bank-inquiry .bank-query-tabs [aria-selected=true]{color:#244663;background:#fff;box-shadow:0 1px 4px #34506b26}
.bank-inquiry .bank-query-panel{padding-top:16px}
.bank-inquiry .bank-query-heading{align-items:center;gap:8px;margin-bottom:12px}
.bank-inquiry .bank-query-empty{min-height:0;padding:13px 10px;background:#f5f8fa;border:1px dashed #c9dbe8;gap:6px}
.bank-inquiry .bank-query-empty p{margin:0;color:#4c6071}
.bank-inquiry .bank-query-footnote{margin:13px 0 0;padding-top:10px}
@media(max-width:600px){.bank-workspace{gap:14px}.bank-connection-actions .bank-add .ui-icon{display:block}}

</style>
