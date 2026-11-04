import optimized from './optimized-images.json'
const sources:Readonly<Record<string,string>>=optimized
/** Presentation URLs only: keep frozen card data and third-party URLs unchanged. */
export function displayImage(url?:string|null){return url?(sources[url]??url):undefined}
