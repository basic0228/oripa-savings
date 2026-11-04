// Presentation artwork is versioned independently of frozen reward/card data.
export const originalPackCovers:Readonly<Record<string,string>>={
  springfire:'/assets/originals/springfire/pack-front-slim-v2.png',
  moonharbor:'/assets/originals/moonharbor/pack-front-slim-v2.png',
  snowfort:'/assets/originals/snowfort/pack-front-slim-v2.png',
}
export function originalPackImage(seriesId?:string,imageUrl?:string|null){
  const cover=seriesId&&Object.hasOwn(originalPackCovers,seriesId)?originalPackCovers[seriesId]:undefined
  return cover??imageUrl??undefined
}
