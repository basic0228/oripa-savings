export type LayoutTab = 'home' | 'oripa' | 'collection' | 'rank'
export type ChromeConfig = { heading:'brand'|'context'; tabs:boolean; profile:'any'|'member'|'none'; active?:LayoutTab }
const brand:ChromeConfig={heading:'brand',tabs:true,profile:'any'}
export const defaultChrome:ChromeConfig={heading:'context',tabs:true,profile:'member'}
export const chrome={
 home:{...brand,active:'home'}, oripa:{...brand,active:'oripa'}, collection:{...brand,active:'collection'}, rank:{...brand,active:'rank'}, my:brand,
 browseDetail:{...defaultChrome,profile:'any',active:'oripa'},
 login:{heading:'brand',tabs:true,profile:'none'},
 auth:{heading:'brand',tabs:false,profile:'none'},
 transaction:{heading:'context',tabs:false,profile:'none'},
} satisfies Record<string,ChromeConfig>
declare module 'vue-router' { interface RouteMeta { chrome?:ChromeConfig } }
