import {onBeforeUnmount,onMounted,ref,watch} from 'vue'

const waiting=new WeakMap<Element,()=>void>()
let observer:IntersectionObserver|undefined
/** One observer for packs and original cards, including SVG and CSS artwork. */
export function useImageVisibility(priority:()=>boolean=()=>false){
 const root=ref<HTMLElement>(),visible=ref(priority())
 function show(){visible.value=true;if(root.value){observer?.unobserve(root.value);waiting.delete(root.value)}}
 onMounted(()=>{
  if(visible.value||priority()||!root.value||typeof IntersectionObserver==='undefined'){show();return}
  observer??=new IntersectionObserver(entries=>{for(const entry of entries)if(entry.isIntersecting)waiting.get(entry.target)?.()},{rootMargin:'300px'})
  waiting.set(root.value,show);observer.observe(root.value)
 })
 watch(priority,value=>{if(value)show()})
 onBeforeUnmount(()=>{if(root.value){observer?.unobserve(root.value);waiting.delete(root.value)}})
 return {root,visible}
}
