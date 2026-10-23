import type { Account, Card, Pack } from '../../../../packages/contracts/index.js'
export const cards: Card[] = [
  { id: '10000000-0000-4000-8000-000000000001', name: '고요한 궤도', rarity: 'N', shape: 'orbit', color: '#6b81cc' },
  { id: '10000000-0000-4000-8000-000000000002', name: '새벽의 프리즘', rarity: 'R', shape: 'prism', color: '#e78a56' },
  { id: '10000000-0000-4000-8000-000000000003', name: '빛의 정원', rarity: 'SR', shape: 'bloom', color: '#84a484' }
]
export const packs: Pack[] = [
  { id: '30000000-0000-4000-8000-000000000001', versionId: '20000000-0000-4000-8000-000000000001', name: '작은 시작', description: '가벼운 한 걸음이 만드는 나만의 궤도', amountKrw: 1000, color: '#c8d6f3', cards },
  { id: '30000000-0000-4000-8000-000000000002', versionId: '20000000-0000-4000-8000-000000000002', name: '오늘의 조각', description: '차곡차곡 모으는 일상의 작은 빛', amountKrw: 5000, color: '#f0c8a8', cards },
  { id: '30000000-0000-4000-8000-000000000003', versionId: '20000000-0000-4000-8000-000000000003', name: '자라는 마음', description: '조금 더 멀리, 더 풍성한 내일로', amountKrw: 10000, color: '#cbddc6', cards }
]
export const accounts: Account[] = [
  { id: '40000000-0000-4000-8000-000000000001', label: '샘플 생활 계좌', mask: '가상 •••• 1001', role: 'SOURCE', accountType: 'DEMAND', depositCapability: 'ELIGIBLE', sample: true },
  { id: '40000000-0000-4000-8000-000000000002', label: '샘플 자유적립식 적금', mask: '가상 •••• 2001', role: 'TARGET', accountType: 'FREE_INSTALLMENT_SAVINGS', depositCapability: 'ELIGIBLE', sample: true },
  { id: '40000000-0000-4000-8000-000000000003', label: '샘플 수취 미확인 적금', mask: '가상 •••• 2002', role: 'TARGET', accountType: 'FREE_INSTALLMENT_SAVINGS', depositCapability: 'UNKNOWN', sample: true }
]
