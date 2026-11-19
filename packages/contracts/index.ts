export type Mode = { mode: 'MOCK'; realMoneyMoved: false }
export type Envelope<T> = { meta: Mode & { requestId: string; memberId?: string }; data: T }
export type OpeningStatus = 'CREATED' | 'REQUESTED' | 'PROCESSING' | 'UNKNOWN' | 'FAILED' | 'TRANSFER_SUCCEEDED' | 'GRANTED' | 'REVEALED' | 'REVERSED'
export type TransferStatus = 'READY' | 'REQUESTED' | 'PROCESSING' | 'UNKNOWN' | 'DEBIT_ONLY' | 'FAILED' | 'SUCCEEDED' | 'REVERSED'
export type Scenario = 'SUCCESS' | 'FAILED' | 'UNKNOWN' | 'DEBIT_ONLY' | 'GRANT_DELAY'
export interface Account { id: string; label: string; mask: string; role: 'SOURCE' | 'TARGET'; accountType: 'DEMAND' | 'FREE_INSTALLMENT_SAVINGS'; depositCapability: 'UNKNOWN' | 'ELIGIBLE' | 'INELIGIBLE'; sample: true }
export interface OriginalCardArt {
 id:string;name:string;role:string;rarity:'N'|'R'|'SR'|'UR';color:string;scene:string;image?:string;viewBox?:string
 sheetWidth?:number;sheetHeight?:number;team?:boolean;teamImage?:string;symbol?:'seed';category?:string
 theme?:'spring'|'moon'|'snow';seriesName?:string;seriesTitle?:string;seriesNumber?:string;scenePosition?:string;sceneSize?:string;quote:string;story:string
}
export interface Card { resolvedRarity?:string;rarityRank?:number;sourceRarityRaw?:string;rarityResolutionStatus?:string; id: string; name: string; rarity: string; originalArt?:OriginalCardArt;rendererVersion?:1; sourceCardId?: string; sourceSnapshotId?: string; imageUrl?: string | null; originalRarity?: string | null; language?: string | null; cardNumber?: string | null; virtualOnly?: boolean; rightsStatus?: 'PENDING'|'OWN_ORIGINAL'; shape: 'orbit' | 'prism' | 'bloom'; color: string }
export interface ProbabilityWeight {cardId:string;weight:number;probability:number;numerator?:number;denominator?:number;group?:string}
export interface UpgradeState {supported:boolean;level:number;recordedLevel:number;suspended:boolean;totalAcquired:number;activeQuantity:number;usedQuantity:number;availableQuantity:number;nextCost:number;canUpgrade:boolean;latestActionId?:string}
export interface CollectionEntry {card:Card;count:number;upgrade?:UpgradeState}
export interface BoundRarityTaxonomy {status:string;referenceStatus:string;levels:{label:string;rank:number;cardCount:number}[];observed:{label:string;cardCount:number}[];unplaced:unknown[];applicationPoolBound:boolean;probabilityVersionId:string;referenceVersion?:string;referenceHash?:string;sourceSnapshotId?:string;sourceUrls?:string[];referenceScope?:string;referenceCaveat?:string;sourcePage?:number}
export interface Pack { applicationPoolBound?:boolean;rarityPolicyStatus?:string;weightTotal?:number;rarityTaxonomy?:BoundRarityTaxonomy; id: string; versionId: string; name: string; description: string; amountKrw: number; color: string; cards: Card[]; cardCount?: number; originalSeriesId?:string; catalogPackId?: string; catalogPackName?: string; imageUrl?: string | null; sourcePacks?: {id:string;name:string}[]; probabilityPolicy?: string; probabilityVersionId?:string; weights?:ProbabilityWeight[]; virtualOnly?: boolean }
// No amount or userId accepted: the service owns amount and authenticated identity.
export interface CreateOpeningRequest { packId: string; packVersionId: string; sourceAccountId: string; targetAccountId: string; clientRequestId: string; catalogPackId?: string; probabilityVersionId?:string }
export interface DailyRewardQuota {limit:number;used:number;remaining:number;day:string;timeZone:'Asia/Seoul';resetsAt:string;basis:'OPENING_CREATED_DATE'}
export interface Preview { pack: Pack; source: Account; target: Account; allowed: boolean; reason?: string; reasonCode?:string;dailyRewardQuota?:DailyRewardQuota }
export interface Opening { executionMode?:'KFTC_SANDBOX';bankTest?:{withdrawalStatus:string;depositStatus:string;stopped:boolean;canStop?:boolean;recipientStatus?:string}; id: string; userId: string; request: CreateOpeningRequest; payloadHash?: string; providerKey?: string; packName: string; originalSeriesId?:string;originalPackImageUrl?:string; catalogPackId?: string; catalogPackImageUrl?: string | null; amountKrw: number; sourceSnapshot: string; targetSnapshot: string; status: OpeningStatus; createdAt: string; transferSucceededAt?: string; revealedAt?: string; failureCode?: string; scenario: Scenario }
export interface Transfer { id: string; openingId: string; providerKey?: string; status: TransferStatus }
export interface Grant { id: string; openingId: string; card: Card; status: 'ACTIVE' | 'REVOKED'; grantedAt: string; collectorPoints?: number | null }
export interface OpeningView { opening: Opening; transfer: Transfer; grant?: Grant }
export interface SavingsApi {
  listPacks(): Promise<Envelope<Pack[]>>
  getPack(id:string,catalogPackId?:string): Promise<Envelope<Pack>>
  listAccounts(): Promise<Envelope<Account[]>>
  preview(input: Omit<CreateOpeningRequest, 'clientRequestId'>): Promise<Envelope<Preview>>
  createOpening(input: CreateOpeningRequest): Promise<Envelope<OpeningView>>
  getOpening(id: string): Promise<Envelope<OpeningView>>
  getResult(id: string): Promise<Envelope<Grant | null>>
  listHistory(): Promise<Envelope<OpeningView[]>>
  listCollection(): Promise<Envelope<CollectionEntry[]>>
}
