<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuth } from '../stores/auth.js'
import { userMessage } from '../api/ux-copy.js'
import { useDemo, serverMode } from '../stores/demo.js'
import { cancelLocation, loginLocation, safeReturnTo } from '../api/navigation.js'
const route = useRoute(), router = useRouter(), auth = useAuth(), data = useDemo()
const registering = computed(() => route.path === '/register')
const destination = computed(() => safeReturnTo(route.query.returnTo))
const cancel = computed(() => cancelLocation(route.query.returnTo))
const email = ref(''), password = ref(''), nickname = ref(''), busy = ref(false), error = ref('')
watch(registering, () => { password.value = ''; error.value = '' })
async function submit() {
  if (busy.value) return
  busy.value = true; error.value = ''
  try {
    if (registering.value) { await auth.register(email.value, password.value, nickname.value); password.value = ''; await router.replace(loginLocation(destination.value)) }
    else { data.clearPrivate(); await auth.login(email.value, password.value); password.value = ''; await router.replace(destination.value) }
  } catch (e) { error.value = userMessage(e); password.value = '' }
  finally { busy.value = false }
}
</script>
<template>
  <section v-if="serverMode" class="auth-panel">
    <h1>{{registering ? '나만의 기록을 열어요.' : '반가워요, 이어서 모아볼까요?'}}</h1>
    <p v-if="auth.notice" class="recovery-note" role="status">{{auth.notice}}</p>
    <p v-if="error" class="alert" role="alert">{{error}}</p>
    <form @submit.prevent="submit" class="auth-form">
      <label>이메일<input v-model="email" type="email" autocomplete="username" maxlength="254" required :disabled="busy" /></label>
      <label v-if="registering">닉네임<input v-model="nickname" autocomplete="nickname" minlength="2" maxlength="24" required :disabled="busy" /></label>
      <label>비밀번호<input v-model="password" type="password" :autocomplete="registering ? 'new-password' : 'current-password'" :minlength="registering ? 12 : 1" maxlength="64" required :disabled="busy" /></label>
      <small v-if="registering">12~64자. 한글을 넣으면 입력할 수 있는 글자 수가 더 짧아질 수 있어요.</small>
      <button class="primary" type="submit" :disabled="busy">{{busy ? '확인 중…' : registering ? '회원가입' : '로그인'}}</button>
    </form>
    <RouterLink :to="loginLocation(destination, registering ? '/login' : '/register')" class="text-link">{{registering ? '이미 계정이 있나요? 로그인' : '처음인가요? 회원가입'}}</RouterLink>
    <RouterLink :to="cancel" class="text-link cancel-auth" replace>취소하고 둘러보기 →</RouterLink>
    <RouterLink v-if="!registering && auth.mail.passwordReset" to="/forgot-password" class="text-link cancel-auth">비밀번호를 잊으셨나요?</RouterLink>
    <div class="auth-notice"><p>가입하면 내 체험 계좌가 준비돼요. 실제 은행과는 연결되지 않아요.</p><p v-if="!auth.mail.emailVerification&&!auth.mail.passwordReset">이메일 인증·비밀번호 찾기는 아직 준비 중이에요.</p></div>
  </section>
  <section v-else class="intro"><h1>이 기기에서 가볍게 체험 중이에요</h1><p>가입하고 내 기록을 보관하려면 회원용 화면으로 이동해 주세요.</p><a href="http://127.0.0.1:5176/">회원용 화면 열기</a></section>
</template>
<style scoped>
.cancel-auth{display:block;margin-top:18px}.auth-panel{max-width:490px;margin:48px auto 80px;padding:32px;background:#fffdf8;border:1px solid #dce3d5;border-radius:24px}.auth-panel h1{font-size:30px;line-height:1.3}.auth-panel>p{line-height:1.7}.auth-form{display:grid;gap:18px;margin:24px 0}.auth-form label{display:grid;gap:9px;font-weight:600}.auth-form input{width:100%;box-sizing:border-box;padding:13px;border:1px solid #cbd6c6;border-radius:10px;font:inherit;background:white}.auth-form small,.auth-notice{color:#667866;font-size:12px;line-height:1.7}.auth-notice{border-top:1px solid #dce3d5;margin-top:28px;padding-top:20px}.auth-form button{width:100%}@media(max-width:600px){.auth-panel{padding:22px;margin:22px auto 55px}.auth-panel h1{font-size:26px}}
</style>
