import { ref } from 'vue'
import { defineStore } from 'pinia'
import { apiRequest, setMemberId } from '../api/http.js'
import { serverMode } from '../api/mode.js'
export interface Member { id: string; email: string; nickname: string; emailVerified: boolean }
export const useAuth = defineStore('auth', () => {
  const member = ref<Member | null>(null), ready = ref(!serverMode), notice = ref('')
  const mail=ref({emailVerification:false,passwordReset:false,delivery:'DISABLED'})
  function installMail(value?:{emailVerification?:boolean;passwordReset?:boolean;delivery?:string}){mail.value={emailVerification:value?.emailVerification===true,passwordReset:value?.passwordReset===true,delivery:value?.delivery??'DISABLED'}}
  let version = 0, pending: Promise<void> | undefined
  const channel = serverMode && typeof BroadcastChannel !== 'undefined' ? new BroadcastChannel('oripa.local.member-session.v1') : null
  function install(value: Member | null) { setMemberId(value?.id ?? null); member.value = value }
  async function ensure(force = false): Promise<void> {
    if (!serverMode || (ready.value && !force)) return
    if (pending) return pending
    const generation = version
    pending = (async () => { const result = await apiRequest<{ member?: Member; sessionExpired?: boolean; mailCapabilities?: {emailVerification?:boolean;passwordReset?:boolean;delivery?:string} }>('/auth/session'); if (generation === version) { install(result.data.member ?? null); installMail(result.data.mailCapabilities); if (result.data.sessionExpired) notice.value = '로그인 시간이 지났어요. 다시 로그인해 내 기록을 이어가세요.'; ready.value = true } })()
    try { await pending } finally { pending = undefined }
  }
  async function login(email: string, password: string) {
    const generation = ++version
    await apiRequest('/auth/login', { email, password })
    // Authentication rotates CSRF/session; fetch a fresh cookie without returning tokens in JSON.
    const current = await apiRequest<{member?: Member;mailCapabilities?: {emailVerification?:boolean;passwordReset?:boolean;delivery?:string}}>('/auth/session')
    if (generation === version) { install(current.data.member ?? null); installMail(current.data.mailCapabilities); ready.value = true; notice.value = ''; channel?.postMessage('changed') }
  }
  async function register(email: string, password: string, nickname: string, collectorParticipation = false) { const result = await apiRequest<{ verificationRequested?: boolean }>('/auth/register', { email, password, nickname, ...(collectorParticipation ? { collectorParticipation: true } : {}) }); notice.value = result.data.verificationRequested ? '가입이 완료됐어요. 받은편지함에서 이메일 인증 링크를 확인해 주세요. 메일이 오지 않으면 로그인 후 계정 보안에서 다시 요청할 수 있어요.' : mail.value.emailVerification ? '가입이 완료됐어요. 로그인 후 계정 보안에서 이메일 인증을 요청해 주세요.' : '내 공간이 준비됐어요. 이메일과 비밀번호로 로그인해 주세요.' }
  function passwordResetCompleted(){++version;install(null);ready.value=true;notice.value='비밀번호를 바꿨어요. 새 비밀번호로 로그인해 주세요.';channel?.postMessage('changed')}
  async function logout() { ++version; await apiRequest('/auth/logout', {}); install(null); ready.value = true; notice.value = '로그아웃했어요. 내 기록은 안전하게 남아 있어요.'; channel?.postMessage('changed'); await apiRequest('/auth/session') }
  if (serverMode && typeof window !== 'undefined') {
    window.addEventListener('oripa:auth-expired', () => { ++version; install(null); ready.value = true; notice.value = '로그인이 풀렸어요. 다시 로그인해 내 기록을 이어가세요.' })
    channel?.addEventListener('message', () => { ++version; install(null); ready.value = false; void ensure(true).catch(() => { ready.value = true }) })
    window.addEventListener('focus', () => { void ensure(true).catch(() => {}) })
    window.addEventListener('pageshow', e => { if (e.persisted) { ++version; install(null); ready.value = false; void ensure(true).catch(() => { ready.value = true }) } })
  }
  return { member, ready, notice, mail, passwordResetCompleted, ensure, login, register, logout }
})
