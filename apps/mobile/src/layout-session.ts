
import type {InjectionKey,Ref} from 'vue'
export const layoutSessionKey:InjectionKey<{logout:()=>Promise<void>;logoutBusy:Ref<boolean>}> = Symbol('layout-session')
