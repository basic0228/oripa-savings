<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { apiRequest } from '../api/http.js'
import { userMessage } from '../api/ux-copy.js'
type Profile={available:boolean;participating:boolean;nickname:string|null}
const profile=ref<Profile>(),nickname=ref(''),consent=ref(false)
const profileError=ref(''),notice=ref(''),profileBusy=ref(false),saving=ref(false)
let disposed=false
function install(data:Profile){profile.value=data;nickname.value=data.participating?data.nickname??'':'';consent.value=false}
async function loadProfile(){
 if(profileBusy.value||saving.value)return
 profileBusy.value=true;profileError.value=''
 try{const {data}=await apiRequest<Profile>('/me/collector-profile');if(!disposed)install(data)}
 catch(e){if(!disposed)profileError.value=userMessage(e)}
 finally{if(!disposed)profileBusy.value=false}
}
async function save(participating:boolean){
 if(saving.value||!profile.value?.available||(participating&&!profile.value.participating&&!consent.value))return
 const name=nickname.value.trim().normalize('NFC')
 profileError.value='';notice.value=''
 if(participating&&!/^(?=.*[가-힣A-Za-z])[가-힣A-Za-z0-9][가-힣A-Za-z0-9 _-]{1,15}$/.test(name)){
  profileError.value='공개 닉네임은 한글 또는 영문을 포함해 2~16자로 입력해 주세요.';return
 }
 saving.value=true
 try{
  const {data}=await apiRequest<Profile>('/me/collector-profile',{participating,nickname:participating?name:null})
  if(!disposed){install(data);notice.value=data.participating?'순위 공개 설정을 저장했어요.':'순위 공개를 껐어요.'}
 }catch(e){if(!disposed){profile.value=undefined;profileError.value=userMessage(e)}}
 finally{if(!disposed){saving.value=false}}
}
onMounted(()=>{void loadProfile()})
onBeforeUnmount(()=>{disposed=true})
</script>
<template>
  <section class="collector-settings" aria-label="내 순위 공개 설정" :aria-busy="profileBusy||saving">
   <p id="collector-public-fields">동의한 이용자는 로그인한 다른 이용자에게 공개 닉네임, 오늘 순위, 점수만 보여요. 이메일, 계좌, 이체 내역, 저축액은 공개하지 않아요.</p>
   <p v-if="profileBusy" role="status">공개 설정을 확인하고 있어요.</p>
   <p v-else-if="profile&&!profile.available">아직 순위 공개를 사용할 수 없어요.</p>
   <form v-else-if="profile?.available" @submit.prevent="save(true)">
    <p class="collector-profile-state">{{profile.participating?'순위 공개 중':'순위 비공개'}}</p>
    <label for="collector-nickname">공개 닉네임</label>
    <input id="collector-nickname" v-model="nickname" type="text" maxlength="16" autocomplete="off" :disabled="saving" aria-describedby="collector-public-fields collector-nickname-help">
    <p id="collector-nickname-help" class="small-note">2~16자. 연락처나 이메일 대신 한글 또는 영문이 포함된 별명을 넣어 주세요.</p>
    <label v-if="!profile.participating" class="collector-consent"><input v-model="consent" type="checkbox" :disabled="saving"> 위 항목을 다른 로그인 이용자에게 공개하는 데 동의해요.</label>
    <div class="collector-actions"><button class="primary" :disabled="saving||(!profile.participating&&!consent)">{{profile.participating?'닉네임 저장':'순위 공개하기'}}</button>
     <button v-if="profile.participating" type="button" class="secondary" :disabled="saving" @click="save(false)">공개 끄기</button></div>
   </form>
   <p v-if="profileError" role="alert">{{profileError}}</p>
   <button v-if="!profile&&!profileBusy&&profileError" class="secondary" type="button" @click="loadProfile">설정 다시 확인하기</button>
   <p v-if="notice" role="status">{{notice}}</p>
  </section>
</template>
<style scoped>
.collector-settings{display:grid;gap:7px;min-width:0;padding:10px 0 0;color:var(--ui-ink);overflow-wrap:anywhere}
.collector-settings p{margin:0;line-height:1.55;font-size:13px;color:var(--ui-muted)}
.collector-settings .collector-profile-state{display:table;margin:0 0 7px;padding:4px 9px;border-radius:12px;background:#f2e7c8;color:#6b562e;font-weight:650}
.collector-settings input[type=text]{display:block;width:min(100%,320px);box-sizing:border-box;min-height:44px;margin:5px 0;padding:8px 10px;border:1px solid var(--ui-border);border-radius:9px;background:#fffdf7;color:var(--ui-ink)}
.collector-actions{display:flex;flex-wrap:wrap;gap:7px;margin-top:8px}
.collector-actions button,.collector-settings>button{width:auto;max-width:100%;margin:0;min-height:44px}
.collector-consent{display:flex;align-items:flex-start;gap:7px;padding-block:10px}
.collector-consent input{margin-top:4px;flex:none;accent-color:#436886}
.collector-settings [role=alert]{color:#8d3028}.collector-settings :is(input,button):focus-visible{outline:2px solid #3c5e80;outline-offset:2px}
</style>
