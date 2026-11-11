<script setup lang="ts">
import {computed} from 'vue'
import type {Pack} from '../../../../packages/contracts/index.js'
const props=defineProps<{pack:Pack;collapsible?:boolean}>()
const grouped=computed(()=>props.pack.probabilityPolicy==='RARITY_GROUP_V1')
const rows=computed(()=>['BASIC','RARE','SPECIAL','TOP'].map(group=>({group,probability:(props.pack.weights??[]).filter(w=>w.group===group).reduce((n,w)=>n+w.probability,0)})))
const nonBasicChance=computed(()=>grouped.value&&props.pack.weights?.length?Math.max(0,Math.min(1,1-rows.value[0]!.probability)):undefined)
const percent=(n:number)=>(n*100).toLocaleString('ko-KR',{maximumFractionDigits:6})+'%'
const summaryPercent=(n:number)=>(n*100).toLocaleString('ko-KR',{maximumFractionDigits:2})+'%'
const groupLabels:Record<string,string>={BASIC:'기본',RARE:'희귀',SPECIAL:'특별',TOP:'최상위'}
</script>
<template>
 <component :is="collapsible?'details':'div'" :key="pack.id+':'+pack.versionId" class="probability-summary">
  <summary v-if="collapsible" class="probability-summary__toggle"><span>가상 수집 확률</span><strong v-if="nonBasicChance!==undefined">기본 제외 {{summaryPercent(nonBasicChance)}}</strong><span v-else>{{grouped?'확률 정보 확인 중':'모든 카드 동일 확률'}}</span><span class="probability-summary__chevron" aria-hidden="true">⌄</span></summary>
  <div class="probability-summary__body">
   <p class="probability-summary__lead">도착 확인 한 건당 카드 한 장</p><p>{{grouped?'그룹을 먼저 고른 뒤, 그룹 안에서 한 장을 같은 확률로 골라요.':'이 팩은 모든 후보 카드를 같은 확률로 골라요.'}}</p><table v-if="grouped"><caption>그룹별 가상 확률 요약 · 소수 둘째 자리까지 반올림</caption><thead><tr><th scope="col">그룹</th><th scope="col">총확률</th></tr></thead><tbody><tr v-for="r in rows" :key="r.group"><th scope="row">{{groupLabels[r.group]}}</th><td>{{summaryPercent(r.probability)}}</td></tr></tbody></table><details v-if="grouped"><summary>그룹별 상세 수치 보기</summary><ul><li v-for="r in rows" :key="r.group">{{groupLabels[r.group]}} · {{percent(r.probability)}}</li></ul><p>없는 그룹의 확률은 나머지 그룹에 비례 배분해요. 반올림한 요약의 합계는 100%와 조금 다를 수 있어요.</p></details><p v-else-if="pack.originalSeriesId">50종 각각 2%예요. 디자인 등급에 따라 확률이 달라지지 않아요.</p><p v-else-if="pack.probabilityVersionId">분류 보류 카드가 있어 균등 확률을 유지해요.</p><p>같은 카드가 다시 나올 수 있어요. 실제 상품의 봉입 확률과는 달라요.</p>
  </div>
 </component>
</template>
<style scoped>.probability-summary{font-size:14px;line-height:1.8;color:#516451;margin:16px 0}.probability-summary table{border-collapse:collapse;width:100%;max-width:480px;margin:12px 0}.probability-summary caption{text-align:left;font-weight:600}.probability-summary th,.probability-summary td{text-align:left;border-bottom:1px solid #dce3d5;padding:7px 10px}.probability-summary p+p{margin-top:7px}</style>
<style scoped>
.probability-summary__toggle{display:flex;align-items:center;gap:12px;min-height:44px;list-style:none;font-size:14px;color:#425c47}
.probability-summary__toggle::-webkit-details-marker{display:none}
.probability-summary__toggle>span:first-child{flex:1;min-width:0}
.probability-summary__toggle strong{font-size:14px;white-space:nowrap;font-variant-numeric:tabular-nums}
.probability-summary__chevron{flex-shrink:0;transition:transform 150ms}
.probability-summary[open]>.probability-summary__toggle .probability-summary__chevron{transform:rotate(180deg)}
.probability-summary[open]>.probability-summary__body{margin-top:16px}
@media(prefers-reduced-motion:reduce){.probability-summary__chevron{transition:none}}
</style>
