<script setup lang="ts">
import LayoutHeading from '../components/LayoutHeading.vue'
import CollectorProfileSettings from '../components/CollectorProfileSettings.vue'
import UiIcon from '../components/UiIcon.vue'
import {onBeforeUnmount,ref,watch} from 'vue'
import {useAuth} from '../stores/auth.js'
import {apiRequest} from '../api/http.js'
import {simulationControlsEnabled} from '../api/mode.js'
import {userMessage} from '../api/ux-copy.js'

const auth=useAuth(),busy=ref(false),message=ref(''),error=ref(''),collectorSettingsOpened=ref(false)
let generation=0
function openCollectorSettings(event:Event){
 if((event.currentTarget as HTMLDetailsElement|null)?.open)collectorSettingsOpened.value=true
}
watch(()=>auth.member?.id,()=>{generation++;collectorSettingsOpened.value=false;busy.value=false;message.value='';error.value=''},{flush:'sync'})
onBeforeUnmount(()=>{generation++})
async function request(){
 if(busy.value||!auth.member||auth.member.emailVerified||!auth.mail.emailVerification)return
 const run=++generation
 busy.value=true;message.value='';error.value=''
 try{
  await apiRequest('/auth/email-verification/request',{})
  if(run===generation)message.value='인증 안내를 요청했어요. 메일함을 확인해 주세요.'
 }catch(e){if(run===generation)error.value=userMessage(e)}
 finally{if(run===generation)busy.value=false}
}
</script>

<template>
 <LayoutHeading title="계정·이메일" back="/my" back-label="내 기록으로 돌아가기"/>
 <section class="account-security v16-security-paper binder-page" aria-labelledby="account-info-title">
  <span class="v16-account-rings" aria-hidden="true"><i></i><i></i></span>
  <header class="v16-security-heading">
   <div><p class="eyebrow">내 정보</p><h2 id="account-info-title">내 계정과 이메일 관리</h2><p>가입한 이메일과 확인 상태를 살펴봐요.</p></div>
   <img src="/assets/brand/moa.webp" width="68" height="68" alt=""/>
  </header>
  <template v-if="auth.member">
   <section class="account-email-panel" aria-labelledby="account-email-title">
    <h3 id="account-email-title">내 이메일</h3>
    <div class="v16-security-email"><strong>{{auth.member.email}}</strong><span class="badge" :class="{verified:auth.member.emailVerified}">{{auth.member.emailVerified?'이메일 확인 완료':'이메일 확인 전'}}</span></div>
    <p v-if="!auth.member.emailVerified" class="small-note">이메일 확인 전에도 도감을 이용할 수 있어요.</p>
    <p v-if="!auth.member.emailVerified&&!auth.mail.emailVerification" class="small-note">현재 이메일 인증 안내는 보낼 수 없어요.</p>
    <p v-if="simulationControlsEnabled&&auth.mail.delivery==='LOCAL_STUB'" class="small-note">테스트 화면이에요. 실제 이메일은 보내지 않아요.</p>
    <button v-if="auth.mail.emailVerification&&!auth.member.emailVerified" type="button" class="primary" :aria-busy="busy" :disabled="busy" @click="request">{{busy?'요청하고 있어요…':'이메일 인증 안내 받기'}}</button>
    <p v-if="message" class="account-notice" role="status">{{message}}</p>
    <p v-if="error" class="alert account-notice-error" role="alert">{{error}}</p>
   </section>
   <section v-if="auth.mail.passwordReset" class="account-password-panel" aria-labelledby="account-password-title">
    <div><h3 id="account-password-title">비밀번호</h3><p>가입한 이메일로 재설정 안내를 받을 수 있어요.</p></div>
    <RouterLink to="/forgot-password" class="secondary">비밀번호 재설정 <UiIcon name="chevron" aria-hidden="true"/></RouterLink>
   </section>
   <details :key="auth.member.id" class="account-collector-settings" @toggle="openCollectorSettings">
    <summary>내 순위 공개 설정 <UiIcon name="chevron" aria-hidden="true"/></summary>
    <CollectorProfileSettings v-if="collectorSettingsOpened"/>
   </details>
  </template>
  <p v-else role="status" class="small-note">{{auth.ready?'로그인 후 계정 정보를 확인할 수 있어요.':'계정 정보를 확인하고 있어요.'}}</p>
 </section>
</template>

<style scoped>
.account-security{width:min(100%,660px);margin:clamp(14px,3vw,35px) auto;padding:clamp(14px,3.2vw,28px);border:1px solid var(--ui-border);border-radius:20px;background:var(--paper-grain),var(--ui-surface);color:var(--ui-ink);overflow-wrap:anywhere}
.v16-security-heading{display:flex;align-items:center;justify-content:space-between;gap:8px;margin-bottom:clamp(12px,3vw,22px)}.v16-security-heading img{flex:none;width:clamp(40px,11vw,68px);height:auto}.v16-security-heading h2{margin:0;font-size:clamp(17px,4.8vw,24px);word-break:keep-all;line-height:1.35}.v16-security-heading p:not(.eyebrow),.account-password-panel p{margin:5px 0 0;font-size:12px;line-height:1.6;color:var(--ui-muted)}
.account-email-panel,.account-password-panel{display:grid;gap:9px;min-width:0;border:1px solid var(--ui-border);border-radius:14px;background:var(--ui-surface);padding:clamp(10px,3vw,17px)}.account-password-panel{margin-top:10px}.account-email-panel h3,.account-password-panel h3{margin:0;font-size:15px}.account-email-panel p{margin:0}
.account-email-panel .v16-security-email{display:flex;flex-wrap:wrap;align-items:center;gap:8px;min-width:0;padding:0;margin:0;background:none;border:0}.v16-security-email strong{max-width:100%;min-width:0}.v16-security-email .badge{background:#f2e7c8;color:#6b562e}.v16-security-email .badge.verified{background:#e8eee5;color:#345442}
.account-email-panel .primary,.account-password-panel .secondary{width:fit-content;max-width:100%;min-height:44px;margin:0}.account-password-panel .secondary{display:inline-flex;align-items:center;gap:5px}.account-notice{padding:9px 11px;border-radius:9px;background:#ebf2eb;color:#315643;line-height:1.55}.account-notice-error{padding:9px 11px;line-height:1.55}
.account-collector-settings{margin-top:10px;padding:0 clamp(10px,3vw,17px);border:1px solid var(--ui-border);border-radius:14px;background:var(--ui-surface)}.account-collector-settings summary{min-height:44px;display:flex;align-items:center;justify-content:space-between;gap:8px;font-size:14px;font-weight:650;cursor:pointer}.account-collector-settings[open]{padding-bottom:12px}.account-collector-settings[open] summary .ui-icon{transform:rotate(90deg)}
</style>
