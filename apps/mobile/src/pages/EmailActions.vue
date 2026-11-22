<script setup lang="ts">
import PasswordVisibility from "../components/PasswordVisibility.vue"
import {computed,onBeforeUnmount,ref,watch} from 'vue'
import {useRoute,useRouter} from 'vue-router'
import {useAuth} from '../stores/auth.js'
import {apiRequest} from '../api/http.js'
import {userMessage} from '../api/ux-copy.js'
import {loginLocation} from '../api/navigation.js'
const route=useRoute(),router=useRouter(),auth=useAuth()
const kind=computed(()=>route.path==='/verify-email'?'verify':route.path==='/reset-password'?'reset':'request')
const token=ref(typeof route.query.token==='string'?route.query.token:''),email=ref(''),password=ref(''),again=ref(''),busy=ref(false),error=ref(''),done=ref(false)
const showPassword=ref(false),showAgain=ref(false)
const enabled=computed(()=>kind.value==='verify'?auth.mail.emailVerification:auth.mail.passwordReset)
let previousPath='',generation=0
watch(()=>[route.path,route.query.token] as const,([path,value])=>{
 if(path!==previousPath||typeof value==='string'){
  generation++;previousPath=path;token.value=typeof value==='string'?value:'';password.value='';again.value='';email.value=''
  showPassword.value=false;showAgain.value=false;done.value=false;error.value='';busy.value=false
 }
 // The replace strips the secret but does not invalidate the in-memory link on this route.
 if(typeof value==='string')void router.replace({path,query:{}})
},{immediate:true,flush:'sync'})
onBeforeUnmount(()=>{generation++})
async function submit(){
 if(busy.value||done.value||!enabled.value)return
 const action=kind.value,currentToken=token.value,run=++generation
 if(action!=='request'&&!currentToken)return
 error.value=''
 if(action==='reset'&&password.value!==again.value){error.value='비밀번호가 서로 달라요. 다시 확인해 주세요.';return}
 busy.value=true
 try{
  if(action==='request')await apiRequest('/auth/password-reset/request',{email:email.value})
  else if(action==='verify')await apiRequest('/auth/email-verification/confirm',{token:currentToken})
  else await apiRequest('/auth/password-reset/confirm',{token:currentToken,newPassword:password.value})
  if(run!==generation)return
  token.value='';password.value='';again.value='';done.value=true
  if(action==='reset'){auth.passwordResetCompleted();await router.replace('/login')}
  else if(action==='verify')void auth.ensure(true).catch(()=>{})
 }catch(e){
  if(run===generation){error.value=userMessage(e);password.value='';again.value=''}
 }finally{if(run===generation)busy.value=false}
}
</script>
<template>
 <section class="email-actions" aria-labelledby="email-actions-title"><header class="v16-email-heading"><img class="v16-auth-moa" src="/assets/brand/moa.webp" width="68" height="68" alt=""/><h1 id="email-actions-title">{{kind==='verify'?'이메일을 확인해 주세요':kind==='reset'?'새 비밀번호를 정해요':'비밀번호를 다시 찾을까요?'}}</h1><p>{{kind==='request'?'가입할 때 사용한 이메일로 비밀번호 재설정 안내를 요청할 수 있어요.':kind==='reset'?'앞으로 로그인할 때 사용할 새 비밀번호를 입력해 주세요.':'가입한 이메일이 맞는지 확인해 주세요.'}}</p></header>
 <p v-if="!enabled" class="email-action-note" role="status">이메일 기능을 준비하고 있어요. 기존 로그인과 체험은 계속 이용할 수 있어요.</p>
 <template v-else><p v-if="auth.mail.delivery==='LOCAL_STUB'" class="mail-stub-note">테스트 화면이에요. 실제 이메일은 보내지 않아요.</p>
 <p v-if="error" role="alert" class="alert">{{error}}</p>
 <p v-if="done" class="email-action-note email-action-success" role="status">{{kind==='request'?'해당 계정이 있으면 안내 메일을 받을 수 있어요. 잠시 후 메일함을 확인해 주세요.':kind==='verify'?'이메일 확인을 마쳤어요.':'비밀번호를 바꿨어요. 새 비밀번호로 로그인해 주세요.'}}</p>
 <p v-else-if="kind!=='request'&&!token" class="email-action-note" role="status">안내 링크를 다시 열어 주세요. 만료됐다면 새 안내를 요청해 주세요.</p>
 <button v-if="done&&kind==='request'" type="button" class="text-link" @click="done=false">안내 다시 요청하기</button>
 <form v-if="!done&&(kind==='request'||token)" @submit.prevent="submit" :aria-busy="busy">
  <label v-if="kind==='request'">이메일<input v-model="email" type="email" autocomplete="username" maxlength="254" required :disabled="busy"/></label>
  <template v-if="kind==='reset'"><div class="v16-password-row"><label for="new-password">새 비밀번호</label><div class="v16-password-field"><input id="new-password" v-model="password" :type="showPassword ? 'text' : 'password'" autocomplete="new-password" minlength="12" maxlength="64" required :disabled="busy"/><PasswordVisibility :visible="showPassword" label="새 비밀번호" :disabled="busy" @toggle="showPassword=!showPassword"/></div></div><div class="v16-password-row"><label for="repeat-password">새 비밀번호 확인</label><div class="v16-password-field"><input id="repeat-password" v-model="again" :type="showAgain ? 'text' : 'password'" autocomplete="new-password" minlength="12" maxlength="64" required :disabled="busy"/><PasswordVisibility :visible="showAgain" label="확인 비밀번호" :disabled="busy" @toggle="showAgain=!showAgain"/></div></div><small>12~64자로 입력해 주세요.</small></template>
  <button class="primary" :disabled="busy">{{busy?'확인하고 있어요…':kind==='verify'?'이메일 인증 완료하기':kind==='reset'?'새 비밀번호로 바꾸기':'안내 메일 요청하기'}}</button>
 </form></template>
 <nav class="email-action-links" :class="{'email-action-links--request':kind==='request'}" aria-label="계정 안내"><RouterLink :to="kind==='request'&&route.query.returnTo?loginLocation(route.query.returnTo):'/login'" class="text-link email-login-return">로그인으로 돌아가기</RouterLink><RouterLink v-if="kind==='reset'" to="/forgot-password" class="text-link">새 비밀번호 안내 요청</RouterLink><RouterLink v-if="kind==='verify'" to="/account/security" class="text-link">이메일 인증 안내 다시 받기</RouterLink><RouterLink v-if="kind!=='request'" to="/" class="text-link">홈으로</RouterLink></nav>
 </section>
</template>
<style scoped>
.email-actions.email-actions{box-sizing:border-box;width:min(100%,480px);margin:clamp(14px,4vw,36px) auto 28px;padding:clamp(15px,5vw,30px);border:1px solid var(--ui-border);border-radius:18px;background:var(--ui-surface);color:var(--ui-ink)}
.v16-email-heading{text-align:center;margin:0 0 16px}
.v16-email-heading .v16-auth-moa{display:block;margin:0 auto 8px;width:48px;height:auto}
.email-actions h1{font-size:clamp(23px,5.8vw,29px);line-height:1.35;word-break:keep-all;text-wrap:balance}
.v16-email-heading p{max-width:36ch;margin:6px auto 0;font-size:13px;line-height:1.55;color:var(--ui-muted);word-break:keep-all;text-wrap:balance}
.email-actions>p{font-size:13px;margin:12px 0;overflow-wrap:anywhere;line-height:1.6}
.email-actions form{display:grid;gap:12px;margin:12px 0 0}
.email-actions form label{display:grid;gap:5px;font-size:14px;font-weight:600}
.email-actions form input{box-sizing:border-box;padding:10px 12px;border:1px solid var(--ui-border);border-radius:9px;min-width:0;width:100%;min-height:44px;font-size:16px}
.email-actions form .primary{min-height:44px;margin:3px 0 0}
.email-actions :is(.mail-stub-note,small){color:var(--ui-muted)}
.email-action-note{padding:10px 12px;background:var(--ui-soft);border-radius:10px;color:var(--ui-ink)}
.email-action-success{background:#ebf2eb;color:#315643}
.email-action-links{display:flex;flex-wrap:wrap;gap:2px 12px;justify-content:center;align-items:center;margin-top:12px;border-top:1px solid var(--ui-border);padding-top:5px}
.email-action-links .text-link,.email-actions>button.text-link{display:inline-flex;align-items:center;min-height:44px;margin:0;padding:0 4px}
.email-action-links--request{display:grid;justify-items:center}
.email-action-links--request .email-login-return{justify-content:center;width:min(100%,220px);text-align:center}
</style>
