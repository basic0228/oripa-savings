<script setup lang="ts">
import {computed} from 'vue'
import {isBoundProbabilityPolicy,boundProbabilityPresentation} from '../api/card-order.js'
import type {Pack} from '../../../../packages/contracts/index.js'
const props=defineProps<{pack:Pack;collapsible?:boolean}>()
const boundPolicy=computed(()=>isBoundProbabilityPolicy(props.pack))
const bound=computed(()=>boundProbabilityPresentation(props.pack))
const grouped=computed(()=>props.pack.probabilityPolicy==='RARITY_GROUP_V1')
const rows=computed(()=>['BASIC','RARE','SPECIAL','TOP'].map(group=>({group,probability:(props.pack.weights??[]).filter(w=>w.group===group).reduce((n,w)=>n+w.probability,0)})))
const nonBasicChance=computed(()=>grouped.value&&props.pack.weights?.length?Math.max(0,Math.min(1,1-rows.value[0]!.probability)):undefined)
const percent=(n:number)=>(n*100).toLocaleString('ko-KR',{maximumFractionDigits:6})+'%'
const summaryPercent=(n:number)=>(n*100).toLocaleString('ko-KR',{maximumFractionDigits:2})+'%'
const groupLabels:Record<string,string>={BASIC:'기본',RARE:'희귀',SPECIAL:'특별',TOP:'최상위'}
</script>
<template>
 <component v-if="boundPolicy" :is="collapsible?'details':'div'" :key="pack.id+':'+pack.versionId+':'+pack.probabilityVersionId" class="probability-summary">
  <summary v-if="collapsible" class="probability-summary__toggle">팩별 레어도 확률 · {{bound?'현재 적용':'확인 중'}}</summary>
  <div class="probability-summary__body"><template v-if="bound">
   <p class="rarity-application-bound">현재 적용: 팩별 레어도 확률 · 현재 버전 고정</p><p class="rarity-frozen-reference">팩 버전에 고정된 등급과 정수 가중치예요. 한 단계 높아질 때 카드 한 장의 확률은 1/2이 돼요. 최신 참고자료 미리보기나 실물 봉입률과 달라요.</p>
   <table><caption>현재 레어도별 전체 확률</caption><thead><tr><th>레어도</th><th>카드 수</th><th>합산 확률</th><th>정확한 비율</th></tr></thead><tbody><tr v-for="r in bound.rows" :key="r.label"><th>{{r.label}}</th><td>{{r.count}}</td><td>{{percent(r.numerator/r.denominator)}}</td><td>{{r.numerator}} / {{r.denominator}}</td></tr></tbody></table>
   <details><summary>현재 카드별 정확한 확률</summary><ul><li v-for="c in pack.cards" :key="c.id">{{c.name}} · {{percent(bound.weights.get(c.id)!.numerator!/bound.denominator)}} ({{bound.weights.get(c.id)!.numerator}} / {{bound.denominator}})</li></ul></details>
   <p>같은 카드가 다시 나올 수 있어요. 반올림으로 표시 합계가 100%와 다를 수 있어요.</p>
  </template><p v-else class="rarity-application-inactive">현재 버전의 확률 정보를 확인 중이에요. 완전한 고정 정보를 확인하기 전에는 확률을 표시하지 않아요.</p></div>
 </component>
 <component v-else :is="collapsible?'details':'div'" :key="pack.id+':'+pack.versionId" class="probability-summary">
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
