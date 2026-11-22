<script setup lang="ts">
import UiIcon from './UiIcon.vue'
import {nextTick,onBeforeUnmount,ref,watch} from 'vue'
const props=withDefaults(defineProps<{open:boolean;title:string;labelledBy:string;locked?:boolean;initialFocus?:'heading'|'cancel'}>(),{locked:false})
const emit=defineEmits<{'update:open':[value:boolean]}>()
const dialog=ref<HTMLDialogElement>(),heading=ref<HTMLElement>()
let trigger:HTMLElement|null=null,previousOverflow:string|undefined
function release(){if(previousOverflow!==undefined){document.body.style.overflow=previousOverflow;previousOverflow=undefined}if(trigger?.isConnected)trigger.focus();trigger=null}
function dismiss(){if(!props.locked)emit('update:open',false)}
function closed(){release();emit('update:open',false)}
function backdrop(event:MouseEvent){if(event.target!==dialog.value)return;const r=dialog.value!.getBoundingClientRect();if(event.clientX<r.left||event.clientX>r.right||event.clientY<r.top||event.clientY>r.bottom)dismiss()}
function keydown(event:KeyboardEvent){
  if(event.key!=='Tab')return
  const controls=[...dialog.value!.querySelectorAll<HTMLElement>('button,a[href],input,select,textarea,summary,[tabindex]:not([tabindex="-1"])')].filter(e=>e.getClientRects().length&&!e.matches(':disabled'))
  const first=controls[0],last=controls.at(-1),active=document.activeElement
  if(!first){event.preventDefault();heading.value?.focus();return}
  if(!controls.includes(active as HTMLElement)){event.preventDefault();(event.shiftKey?last:first)?.focus()}
  else if(event.shiftKey&&active===first){event.preventDefault();last?.focus()}
  else if(!event.shiftKey&&active===last){event.preventDefault();first.focus()}
}
watch(()=>props.open,async open=>{await nextTick();if(!dialog.value)return;if(open&&!dialog.value.open){trigger=document.activeElement instanceof HTMLElement?document.activeElement:null;previousOverflow=document.body.style.overflow;document.body.style.overflow='hidden';dialog.value.showModal();const initial=props.initialFocus==='cancel'?dialog.value.querySelector<HTMLElement>('[data-dialog-cancel]'):null;(initial??heading.value)?.focus()}else if(!open&&dialog.value.open)dialog.value.close()},{immediate:true,flush:'post'})
onBeforeUnmount(()=>{dialog.value?.close();release()})
</script>
<template>
  <dialog ref="dialog" class="ui-dialog" :aria-labelledby="labelledBy" @cancel.prevent="dismiss" @close="closed" @click="backdrop" @keydown="keydown">
    <header class="ui-dialog__header"><h2 :id="labelledBy" ref="heading" tabindex="-1">{{title}}</h2><button type="button" class="ui-dialog__close" :disabled="locked" @click="dismiss" :aria-label="title+' 닫기'"><UiIcon name="close"/></button></header>
    <div class="ui-dialog__body"><slot /></div>
    <footer v-if="$slots.actions" class="ui-dialog__actions"><slot name="actions" /></footer>
  </dialog>
</template>
