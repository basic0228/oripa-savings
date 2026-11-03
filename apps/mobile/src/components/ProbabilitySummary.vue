<script setup lang="ts">
import {computed} from 'vue'
import type {Pack} from '../../../../packages/contracts/index.js'
const props=defineProps<{pack:Pack}>()
const grouped=computed(()=>props.pack.probabilityPolicy==='RARITY_GROUP_V1')
const rows=computed(()=>['BASIC','RARE','SPECIAL','TOP'].map(group=>({group,probability:(props.pack.weights??[]).filter(w=>w.group===group).reduce((n,w)=>n+w.probability,0)})))
const percent=(n:number)=>(n*100).toLocaleString('ko-KR',{maximumFractionDigits:6})+'%'
</script>
<template><div class="probability-summary"><p>{{grouped?'등급 그룹을 먼저 뽑고, 그룹 안의 카드를 같은 확률로 골라요.':'이 팩은 모든 후보 카드를 같은 확률로 골라요.'}}</p><table v-if="grouped"><caption>이 팩의 그룹별 가상 확률</caption><thead><tr><th scope="col">그룹</th><th scope="col">총확률</th></tr></thead><tbody><tr v-for="r in rows" :key="r.group"><th scope="row">{{r.group}}</th><td>{{percent(r.probability)}}</td></tr></tbody></table><p v-if="grouped">없는 그룹의 확률은 나머지 그룹에 비례 배분해요.</p><p v-else-if="pack.originalSeriesId">50종 각각 2%예요. 금액과 디자인 등급에 따라 확률이 달라지지 않아요. 성공한 모의저축 한 건당 한 장이 저장돼요.</p><p v-else-if="pack.probabilityVersionId">분류 보류 카드가 있어 균등 확률을 유지해요.</p><p>같은 카드가 다시 나올 수 있어요. 실제 상품의 봉입 확률과는 달라요.</p></div></template>
<style scoped>.probability-summary{font-size:12px;line-height:1.8;color:#516451;margin:16px 0}.probability-summary table{border-collapse:collapse;width:100%;max-width:480px;margin:12px 0}.probability-summary caption{text-align:left;font-weight:600}.probability-summary th,.probability-summary td{text-align:left;border-bottom:1px solid #dce3d5;padding:7px 10px}.probability-summary p+p{margin-top:7px}</style>
