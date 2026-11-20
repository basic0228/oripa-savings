<script setup lang="ts">
import LayoutHeading from '../components/LayoutHeading.vue'
import {ref} from 'vue'
import {useAuth} from '../stores/auth.js'
import {apiRequest} from '../api/http.js'
import {userMessage} from '../api/ux-copy.js'
const auth=useAuth(),busy=ref(false),message=ref(''),error=ref('')
async function request(){if(busy.value)return;busy.value=true;error.value='';try{await apiRequest('/auth/email-verification/request',{});message.value='인증 안내를 요청했어요. 메일함을 확인해 주세요.'}catch(e){error.value=userMessage(e)}finally{busy.value=false}}
</script>
<template><LayoutHeading title="계정·이메일" back="/my" back-label="내 기록으로 돌아가기"/><section class="account-security v16-security-paper binder-page"><span class="v16-account-rings" aria-hidden="true"><i></i><i></i></span><header class="v16-security-heading"><div><p class="eyebrow">내 정보</p></div><img src="/assets/brand/moa.webp" width="68" height="68" alt=""/></header><div class="v16-security-email"><span>내 이메일</span><strong>{{auth.member?.email}}</strong><span class="badge">{{auth.member?.emailVerified?'이메일 확인 완료':'이메일 확인 전'}}</span></div><p v-if="message" role="status">{{message}}</p><p v-if="error" class="alert" role="alert">{{error}}</p><button v-if="auth.mail.emailVerification&&!auth.member?.emailVerified" @click="request" class="primary" :disabled="busy">{{busy?'요청하고 있어요…':'이메일 인증 안내 받기'}}</button><p v-if="auth.mail.delivery==='LOCAL_STUB'" class="small-note">테스트 화면이에요. 실제 이메일은 보내지 않아요.</p><p v-if="!auth.member?.emailVerified" class="small-note">이메일 확인 전에도 도감을 이용할 수 있어요.</p><RouterLink v-if="auth.mail.passwordReset" to="/forgot-password" class="text-link">비밀번호 재설정</RouterLink></section></template>
<style scoped>.account-security{max-width:520px;margin:35px auto;padding:28px;border:1px solid #dce3d5;border-radius:20px;background:#fffdf8}.account-security h1{font-size:30px;margin:24px 0 18px}.account-security>p{overflow-wrap:anywhere;margin:16px 0;font-size:13px}.account-security>.text-link{margin-top:20px}</style>
