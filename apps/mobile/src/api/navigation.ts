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
  return { path, query: { returnTo: safeReturnTo(returnTo) } }
}
export function cancelLocation(returnTo: unknown): string {
  const path = safeReturnTo(returnTo)
  return publicBrowsePath(path) ? path : '/'
}

export function accountActionPath(path:string):boolean{return ['/forgot-password','/reset-password','/verify-email'].includes(path)}
