/** Allow only known internal screens; never treat a return target as a URL. */
export function safeReturnTo(value: unknown): string {
  if (typeof value !== 'string' || value.length > 160 || /[\\%?#\s]/.test(value)) return '/my'
  if (['/catalog/series/springfire','/catalog/series/moonharbor','/catalog/series/snowfort','/accounts/linked','/collectors/today'].includes(value)) return value
  return /^(?:\/|\/catalog|\/catalog\/packs\/[a-zA-Z0-9-]{1,80}|\/oripa|\/my|\/collection|\/history|\/accounts|\/account\/security|\/packs\/[a-zA-Z0-9-]{1,80}(?:\/source\/[a-zA-Z0-9-]{1,80})?|\/transaction\/[a-zA-Z0-9-]{1,80})$/.test(value) ? value : '/my'
}
export function publicBrowsePath(path: string): boolean {
  if (['/catalog/series/springfire','/catalog/series/moonharbor','/catalog/series/snowfort'].includes(path)) return true
  return path === '/catalog' || /^\/catalog\/packs\/[a-zA-Z0-9-]{1,80}$/.test(path) || path === '/' || path === '/oripa' || /^\/packs\/[a-zA-Z0-9-]{1,80}(?:\/source\/[a-zA-Z0-9-]{1,80})?$/.test(path)
}
export function authPath(path: string): boolean { return path === '/login' || path === '/register' || accountActionPath(path) }
export function loginLocation(returnTo: unknown, path = '/login') {
  return { path, query: { returnTo: safeContextReturnTo(returnTo) } }
}
export function cancelLocation(returnTo: unknown): string {
  const target = safeContextReturnTo(returnTo)
  return publicBrowsePath(target.split('?')[0]) ? target : '/'
}

export function accountActionPath(path:string):boolean{return ['/forgot-password','/reset-password','/verify-email'].includes(path)}

export function safeHistoryQuery(month:unknown,status:unknown){
 return {
  ...(typeof month==='string'&&/^\d{4}-(?:0[1-9]|1[0-2])$/.test(month)?{month}:{}),
  ...(typeof status==='string'&&['COMPLETE','PENDING','FAILED'].includes(status)?{status}:{})
 }
}

/** Retain only supported internal presentation state. No arbitrary redirects or parameters. */
export function safeContextReturnTo(value: unknown): string {
 if(typeof value!=='string'||value.length>320)return safeReturnTo(value)
 const at=value.indexOf('?')
 if(at<0)return safeReturnTo(value)
 const path=safeReturnTo(value.slice(0,at))
 const raw=new URLSearchParams(value.slice(at+1))
 const query=new URLSearchParams()
 if(path.startsWith('/packs/')){
  const amount=raw.get('amount'),from=raw.get('from'),origin=raw.get('origin'),series=raw.get('series')
  if(amount&&['1000','5000','10000'].includes(amount))query.set('amount',amount)
  if(from==='home')query.set('from','home')
  if(from==='catalog'&&origin&&/^[a-zA-Z0-9-]{1,80}$/.test(origin)){query.set('from','catalog');query.set('origin',origin)}
  if(from==='series'&&series&&['springfire','moonharbor','snowfort'].includes(series)){query.set('from','series');query.set('series',series)}
 }else if(path==='/history'||path.startsWith('/transaction/')){
  for(const [k,v] of Object.entries(safeHistoryQuery(raw.get('month'),raw.get('status'))))if(v)query.set(k,v)
 }else {return safeReturnTo(value)}
 return path+(query.size?'?'+query.toString():'')
}
