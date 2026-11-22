<script setup lang="ts">
import PasswordVisibility from "../components/PasswordVisibility.vue"
import {computed,ref,watch} from 'vue'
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
let previousPath=''
watch(()=>[route.path,route.query.token] as const,([path,value])=>{if(path!==previousPath){showPassword.value=false;showAgain.value=false;previousPath=path;token.value='';password.value='';again.value='';email.value='';done.value=false;error.value=''}if(typeof value==='string'){token.value=value;void router.replace({path,query:{}})}},{immediate:true})
async function submit(){if(busy.value||done.value||!enabled.value)return;error.value='';if(kind.value==='reset'&&password.value!==again.value){error.value='비밀번호가 서로 달라요. 다시 확인해 주세요.';return}busy.value=true;try{if(kind.value==='request')await apiRequest('/auth/password-reset/request',{email:email.value});else if(kind.value==='verify')await apiRequest('/auth/email-verification/confirm',{token:token.value});else await apiRequest('/auth/password-reset/confirm',{token:token.value,newPassword:password.value});token.value='';password.value='';again.value='';done.value=true;if(kind.value==='reset'){auth.passwordResetCompleted();await router.replace('/login')}else if(kind.value==='verify')await auth.ensure(true)}catch(e){error.value=userMessage(e);password.value='';again.value=''}finally{busy.value=false}}
</script>
<template>
 <section class="email-actions"><span class="v16-auth-rings" aria-hidden="true"><i v-for="n in 2" :key="n"/></span><header class="v16-email-heading"><img class="v16-auth-moa" src="/assets/brand/moa.webp" width="68" height="68" alt=""/><h1>{{kind==='verify'?'이메일을 확인해 주세요':kind==='reset'?'새 비밀번호를 정해요':'비밀번호를 다시 찾을까요?'}}</h1></header>
 <p v-if="!enabled" role="status">이메일 기능을 준비하고 있어요. 기존 로그인과 체험은 계속 이용할 수 있어요.</p>
 <template v-else><p v-if="auth.mail.delivery==='LOCAL_STUB'" class="mail-stub-note">테스트 화면이에요. 실제 이메일은 보내지 않아요.</p>
 <p v-if="error" role="alert" class="alert">{{error}}</p>
 <p v-if="done" role="status">{{kind==='request'?'해당 계정이 있으면 안내 메일을 받을 수 있어요. 잠시 후 메일함을 확인해 주세요.':kind==='verify'?'이메일 확인을 마쳤어요.':'비밀번호를 바꿨어요. 새 비밀번호로 로그인해 주세요.'}}</p>
 <p v-else-if="kind!=='request'&&!token" role="status">안내 링크를 다시 열어 주세요. 만료됐다면 새 안내를 요청해 주세요.</p>
 <button v-if="done&&kind==='request'" type="button" class="text-link" @click="done=false">안내 다시 요청하기</button>
 <form v-if="!done&&(kind==='request'||token)" @submit.prevent="submit">
  <label v-if="kind==='request'">이메일<input v-model="email" type="email" autocomplete="username" maxlength="254" required :disabled="busy"/></label>
  <template v-if="kind==='reset'"><div class="v16-password-row"><label for="new-password">새 비밀번호</label><div class="v16-password-field"><input id="new-password" v-model="password" :type="showPassword ? 'text' : 'password'" autocomplete="new-password" minlength="12" maxlength="64" required :disabled="busy"/><PasswordVisibility :visible="showPassword" label="새 비밀번호" :disabled="busy" @toggle="showPassword=!showPassword"/></div></div><div class="v16-password-row"><label for="repeat-password">새 비밀번호 확인</label><div class="v16-password-field"><input id="repeat-password" v-model="again" :type="showAgain ? 'text' : 'password'" autocomplete="new-password" minlength="12" maxlength="64" required :disabled="busy"/><PasswordVisibility :visible="showAgain" label="확인 비밀번호" :disabled="busy" @toggle="showAgain=!showAgain"/></div></div><small>12~64자로 입력해 주세요.</small></template>
  <button class="primary" :disabled="busy">{{busy?'확인하고 있어요…':kind==='verify'?'이메일 인증 완료하기':kind==='reset'?'새 비밀번호로 바꾸기':'안내 메일 요청하기'}}</button>
 </form></template>
 <RouterLink :to="kind==='request'&&route.query.returnTo?loginLocation(route.query.returnTo):'/login'" class="text-link">로그인으로 돌아가기</RouterLink><RouterLink v-if="kind==='reset'" to="/forgot-password" class="text-link">새 비밀번호 안내 요청</RouterLink><RouterLink v-if="kind==='verify'" to="/account/security" class="text-link">이메일 인증 안내 다시 받기</RouterLink><RouterLink to="/" class="text-link">홈으로</RouterLink>
 </section>
</template>
<style scoped>.email-actions{max-width:490px;margin:40px auto;padding:28px;border-radius:20px;background:#fffdf8;border:1px solid #dce3d5}.email-actions h1{font-size:29px;line-height:1.4}.email-actions>p{font-size:13px;margin:20px 0;overflow-wrap:anywhere}.email-actions form{display:grid;gap:16px;margin:24px 0}.email-actions label{display:grid;gap:8px;font-size:13px}.email-actions input{padding:12px;border:1px solid #cbd6c6;border-radius:8px;min-width:0;width:100%}.email-actions .text-link{display:block;margin-top:20px}.mail-stub-note{color:#697b5d}.email-actions small{color:#697b5d}@media(max-width:420px){.email-actions{padding:20px}.email-actions h1{font-size:24px}}</style>
