<script setup lang="ts">
import PasswordVisibility from "../components/PasswordVisibility.vue"
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuth } from '../stores/auth.js'
import { userMessage } from '../api/ux-copy.js'
import { useDemo, serverMode } from '../stores/demo.js'
import { loginLocation, safeContextReturnTo } from '../api/navigation.js'
import UiIcon from '../components/UiIcon.vue'
const route = useRoute(), router = useRouter(), auth = useAuth(), data = useDemo()
const registering = computed(() => route.path === '/register')
const destination = computed(() => safeContextReturnTo(route.query.returnTo))
const loginPurposePath=computed(()=>destination.value.split('?')[0])
const contextualPurpose=computed(()=>['/collection','/collectors/today','/history'].includes(loginPurposePath.value))
const loginPurpose=computed(()=>{
 const target=loginPurposePath.value
 if(target==='/collection')return '내 도감은 로그인하면 볼 수 있어요.'
 if(target==='/collectors/today')return '오늘의 콜렉터는 로그인하면 볼 수 있어요.'
 if(target==='/history')return '저축 기록은 로그인하면 볼 수 있어요.'
 return '모아둔 카드와 저축 기록을 이어서 확인해요.'
})
const email = ref(''), password = ref(''), nickname = ref(''), busy = ref(false), error = ref('')
const showPassword=ref(false), collectorParticipation=ref(false)
watch(registering, () => { showPassword.value=false; collectorParticipation.value=false; password.value = ''; error.value = '' })
async function submit() {
  if (busy.value) return
  error.value = ''
  if(registering.value && collectorParticipation.value && !/^(?=.*[A-Za-z가-힣])[A-Za-z가-힣0-9][A-Za-z가-힣0-9 _-]{1,15}$/.test(nickname.value.trim().normalize('NFC'))){
    error.value='공개할 닉네임은 한글 또는 영문을 포함해 2~16자로 입력해 주세요.'
    return
  }
  busy.value = true
  try {
    if (registering.value) { await auth.register(email.value, password.value, nickname.value, collectorParticipation.value); password.value = ''; await router.replace(loginLocation(destination.value)) }
    else { data.clearPrivate(); await auth.login(email.value, password.value); password.value = ''; await router.replace(destination.value) }
  } catch (e) { error.value = userMessage(e); password.value = '' }
  finally { busy.value = false }
}
</script>
<template>
  <section v-if="serverMode" class="auth-panel">
    <span class="v16-auth-rings" aria-hidden="true"><i v-for="n in 4" :key="n"/></span>
    <header class="auth-heading"><img class="v16-auth-moa" src="/assets/brand/moa.webp" width="76" height="76" alt=""/><h1>{{registering?'새 계정 만들기':'다시 만나 반가워요'}}</h1><p :class="{'auth-context-lead': !registering&&contextualPurpose}">{{registering?'저축한 순간과 발견한 카드를 한곳에 모아요.':loginPurpose}}</p></header>
    <p v-if="!registering && auth.notice" class="recovery-note" role="status">{{auth.notice}}</p>
    <p v-if="error" class="alert" role="alert">{{error}}</p>
    <form @submit.prevent="submit" class="auth-form">
      <label>이메일<input v-model="email" type="email" autocomplete="username" maxlength="254" placeholder="name@example.com" required :disabled="busy" /></label>
      <label v-if="registering">닉네임<input v-model="nickname" autocomplete="nickname" minlength="2" maxlength="24" placeholder="기록에 사용할 이름" required :disabled="busy" /></label>
      <div class="v16-password-row"><label for="account-password">비밀번호</label><div class="v16-password-field"><input id="account-password" v-model="password" :type="showPassword ? 'text' : 'password'" :autocomplete="registering ? 'new-password' : 'current-password'" :minlength="registering ? 12 : 1" maxlength="64" :placeholder="registering?'12자 이상 입력해 주세요':'비밀번호를 입력해 주세요'" required :disabled="busy" /><PasswordVisibility :visible="showPassword" label="비밀번호" :disabled="busy" @toggle="showPassword=!showPassword"/></div></div>
      <small v-if="registering">12~64자. 한글을 넣으면 입력할 수 있는 글자 수가 더 짧아질 수 있어요.</small>
      <div v-if="registering" class="signup-collector">
        <label><input v-model="collectorParticipation" type="checkbox" :disabled="busy" aria-describedby="signup-collector-help"><span>오늘의 콜렉터 순위 공개 (선택)</span></label>
        <p id="signup-collector-help">동의하면 로그인한 다른 이용자에게 닉네임, 오늘 순위, 점수만 보여요. 순위 화면에서 언제든 공개를 끌 수 있어요.</p>
      </div>
      <button class="primary" type="submit" :disabled="busy">{{busy ? '확인 중…' : registering ? '회원가입' : '로그인'}}</button>
    </form>
    <div class="auth-actions"><RouterLink :to="loginLocation(destination, registering ? '/login' : '/register')" class="auth-switch" :aria-label="registering?'이미 계정이 있나요? 로그인':'처음인가요? 회원가입'"><span>{{registering?'이미 계정이 있나요?':'처음인가요?'}}</span><strong>{{registering?'로그인':'회원가입'}} <span aria-hidden="true">↗</span></strong></RouterLink><RouterLink v-if="!registering && auth.mail.passwordReset" :to="loginLocation(destination, '/forgot-password')" class="text-link auth-reset">비밀번호를 잊으셨나요?</RouterLink></div>
    <div class="auth-notice"><UiIcon name="shield"/><div><p>저축 이체는 계좌 연결과 확인이 가능해진 뒤 이용할 수 있어요.</p><p v-if="registering && auth.mail.emailVerification">가입 뒤 계정 화면에서 이메일 인증을 확인할 수 있어요.</p><p v-if="!auth.mail.emailVerification&&!auth.mail.passwordReset">이메일 인증·비밀번호 찾기는 아직 준비 중이에요.</p></div></div>
  </section>
  <section v-else class="intro"><h1>이 기기에서 가볍게 체험 중이에요</h1><p>가입하고 내 기록을 보관하려면 회원용 화면으로 이동해 주세요.</p><a href="http://127.0.0.1:5176/">회원용 화면 열기</a></section>
</template>
<style scoped>
.auth-panel{max-width:480px;margin:44px auto 72px;padding:36px 38px 26px;background:linear-gradient(155deg,#fffef9,#fafbf6);border:1px solid #d7dfd1;border-radius:26px;box-shadow:0 18px 60px #314f3d06}.auth-heading{text-align:center;margin-bottom:30px}.auth-symbol{display:grid;place-items:center;width:56px;height:56px;margin:0 auto 20px;border-radius:18px;background:#e6ecdf;color:#45613c;box-shadow:inset 0 0 0 1px #d5dfcb}.auth-symbol .ui-icon{width:26px;height:26px}.auth-heading .eyebrow{font-size:12px;letter-spacing:.05em;color:#64775c;margin-bottom:9px}.auth-panel h1{font-size:29px;line-height:1.45;letter-spacing:-1.1px;text-wrap:balance;margin:0}.auth-heading>p:last-child{font-size:14px;color:var(--ui-muted);line-height:1.8;margin:12px auto 0;max-width:31ch;word-break:keep-all;text-wrap:balance}.auth-panel>p{line-height:1.7}.auth-form{display:grid;gap:20px;margin:24px 0}.auth-form label{display:grid;gap:9px;font-size:14px;font-weight:600;color:var(--ui-ink)}.auth-form input{width:100%;min-height:52px;box-sizing:border-box;padding:13px 15px;border:1px solid #cbd6c6;border-radius:12px;font-size:16px;line-height:1.5;background:#fffefb;color:var(--ui-ink);transition:border-color .18s,box-shadow .18s}.auth-form input::placeholder{font-size:14px;color:#86927f}.auth-form input:focus{outline:2px solid #718762;outline-offset:2px;border-color:#718762}.auth-form small,.auth-notice{color:var(--ui-muted);font-size:12px;line-height:1.8}.auth-form small{margin-top:-10px}.auth-form button{width:100%;min-height:52px;margin:4px 0 0;border-radius:12px;font-size:15px}.auth-actions{display:grid;gap:7px}.auth-switch{display:flex;align-items:center;justify-content:center;flex-wrap:wrap;column-gap:10px;min-height:52px;padding:10px 14px;border:1px solid #dce3d5;border-radius:12px;background:#edf1e7;font-size:14px;line-height:1.7;text-decoration:none;color:var(--ui-muted)}.auth-switch strong{display:inline-flex;gap:8px;color:var(--ui-brand);font-weight:650}.auth-switch:hover{border-color:#aebda3;background:#e7eede}.auth-reset{justify-content:center}.auth-notice{display:flex;align-items:flex-start;gap:9px;border-top:1px solid #e0e5da;margin-top:18px;padding-top:18px}.auth-notice>.ui-icon{width:16px;height:16px;flex-shrink:0;margin-top:3px}.auth-notice p+p{margin-top:4px}@media(max-width:600px){.auth-panel{padding:28px 24px 22px;margin:24px auto 40px;border-radius:22px}.auth-panel h1{font-size:27px}.auth-heading{margin-bottom:26px}.auth-heading>p:last-child{font-size:13px}.auth-form{gap:18px}.auth-switch{font-size:14px}.auth-notice{font-size:12px}}@media(max-width:350px){.auth-panel{padding:24px 20px 20px}.auth-panel h1{font-size:25px}.auth-heading>p:last-child{max-width:23ch}.auth-switch{column-gap:7px}.auth-notice{font-size:12px}}
.auth-heading>p.auth-context-lead{max-width:100%;text-wrap:wrap}
.auth-form .signup-collector{border:1px solid #bfd0df;background:#eef4f9;border-radius:12px;padding:4px 10px 10px;min-width:0}
.auth-form .signup-collector label{display:flex;align-items:center;gap:9px;min-height:44px}
.auth-form .signup-collector input{width:18px;min-height:18px;height:18px;padding:0;flex:none;accent-color:#436886}
.auth-form .signup-collector p{margin:0;color:var(--ui-muted);font-size:12px;line-height:1.55}
</style>
