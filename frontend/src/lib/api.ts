/**
 * The ONE place where the frontend talks to the backend.
 * - Adds the login token (JWT) to every request.
 * - Turns backend errors into ApiError with a translatable "code".
 * In development VITE_API_BASE_URL is empty and the Vite proxy forwards /api to Spring Boot.
 */
const API_BASE_URL: string = import.meta.env.VITE_API_BASE_URL ?? ''
const TOKEN_KEY = 'smartkrishi.token'

// ---------- token storage ----------
// Stored in localStorage so a page refresh keeps you logged in. Trade-off: any script running on
// this page could read it, so we never use third-party scripts and React escapes all text (XSS protection).
export const tokenStore = {
  get: () => localStorage.getItem(TOKEN_KEY),
  set: (token: string) => localStorage.setItem(TOKEN_KEY, token),
  clear: () => localStorage.removeItem(TOKEN_KEY),
}

/** Fired when the backend says the token is no longer valid; AuthContext listens and logs out. */
export const SESSION_EXPIRED_EVENT = 'smartkrishi:session-expired'

export interface FieldError {
  field: string
  code: string
}

export class ApiError extends Error {
  readonly status: number
  readonly code: string
  readonly fieldErrors: FieldError[]

  constructor(status: number, code: string, message: string, fieldErrors: FieldError[] = []) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.fieldErrors = fieldErrors
  }
}

export async function apiRequest<T>(method: string, path: string, body?: unknown, signal?: AbortSignal): Promise<T> {
  const headers: Record<string, string> = { Accept: 'application/json' }
  const isForm = body instanceof FormData
  // For file uploads (FormData) the browser sets Content-Type itself, including the boundary.
  if (body !== undefined && !isForm) headers['Content-Type'] = 'application/json'
  const token = tokenStore.get()
  if (token) headers.Authorization = `Bearer ${token}`

  let response: Response
  try {
    response = await fetch(`${API_BASE_URL}${path}`, {
      method,
      headers,
      body: body === undefined ? undefined : isForm ? body : JSON.stringify(body),
      signal,
    })
  } catch (e) {
    if (e instanceof DOMException && e.name === 'AbortError') throw e
    throw new ApiError(0, 'NETWORK', 'Network error')
  }

  if (response.status === 204) return undefined as T
  const text = await response.text()
  const data: unknown = text ? safeJson(text) : undefined

  if (!response.ok) {
    const err = (data ?? {}) as { code?: string; message?: string; fieldErrors?: FieldError[] }
    if (response.status === 401 && token) window.dispatchEvent(new Event(SESSION_EXPIRED_EVENT))
    throw new ApiError(response.status, err.code ?? 'UNKNOWN', err.message ?? `HTTP ${response.status}`, err.fieldErrors ?? [])
  }
  return data as T
}

function safeJson(text: string): unknown {
  try {
    return JSON.parse(text)
  } catch {
    return undefined
  }
}

// ---------- types mirroring the backend JSON ----------

export type Role = 'FARMER' | 'BUYER' | 'TRANSPORTER' | 'ADMIN'
export type UserStatus = 'ACTIVE' | 'PENDING_VERIFICATION' | 'SUSPENDED' | 'REJECTED'

export interface ComponentStatus {
  status: 'UP' | 'DOWN'
  detail: string
}

export interface HealthResponse {
  status: 'UP' | 'DOWN'
  service: string
  version: string
  timestamp: string
  database: ComponentStatus
  mlService: ComponentStatus
}

export interface District {
  id: number
  code: string
  nameEn: string
  nameKn: string
  /** Approximate district headquarters town (Phase 4), a fallback start point */
  centreTown: string | null
  latitude: number | null
  longitude: number | null
}

export interface User {
  id: number
  fullName: string
  phone: string
  email: string | null
  role: Role
  status: UserStatus
  statusNote: string | null
  preferredLanguage: 'kn' | 'en'
  districtId: number | null
  districtNameEn: string | null
  districtNameKn: string | null
  createdAt: string
  lastLoginAt: string | null
}

export interface AuthResponse {
  token: string
  expiresAt: string
  user: User
}

export interface RegisterPayload {
  fullName: string
  phone: string
  email?: string
  password: string
  role: Exclude<Role, 'ADMIN'>
  districtId: number
  preferredLanguage: 'kn' | 'en'
  village?: string
  taluk?: string
  businessName?: string
  gstNumber?: string
  apmcLicenseNumber?: string
  drivingLicenseNumber?: string
}

export interface FarmerProfile {
  user: User
  village: string
  taluk: string | null
}

export interface BuyerProfile {
  user: User
  businessName: string
  gstNumber: string | null
  apmcLicenseNumber: string | null
}

export interface TransportProfile {
  user: User
  drivingLicenseNumber: string
}

export interface AdminSummary {
  usersByRole: Record<Role, number>
  pendingVerification: number
  suspended: number
  failedLoginsTotal: number
}

export interface AuditEntry {
  id: number
  userId: number | null
  action: string
  targetType: string | null
  targetId: number | null
  details: string | null
  ipAddress: string | null
  createdAt: string
}

// ---------- Phase 3: crops, markets, prices ----------

export interface Crop {
  id: number
  code: string
  nameEn: string
  nameKn: string
  category: string
  unit: string
}

export interface Market {
  id: number
  code: string
  nameEn: string
  nameKn: string
  marketType: string
  districtId: number
  districtNameEn: string
  districtNameKn: string
}

export interface PriceSource {
  id: number
  code: string
  name: string
  website: string | null
  demo: boolean
  description: string | null
}

/** Prices are Rs per quintal. demo = made-up test data; stale = older than staleAfterDays. */
export interface PriceRow {
  marketId: number
  marketCode: string
  marketNameEn: string
  marketNameKn: string
  districtNameEn: string
  districtNameKn: string
  variety: string
  priceDate: string
  minPrice: number
  maxPrice: number
  modalPrice: number
  arrivalQuintal: number | null
  sourceCode: string
  sourceName: string
  demo: boolean
  daysOld: number
  stale: boolean
  addedAt: string
}

export interface LatestPrices {
  cropId: number
  cropNameEn: string
  cropNameKn: string
  unit: string
  today: string
  staleAfterDays: number
  rows: PriceRow[]
}

export interface HistoryPoint {
  priceDate: string
  variety: string
  minPrice: number
  maxPrice: number
  modalPrice: number
  arrivalQuintal: number | null
  sourceCode: string
  demo: boolean
}

export interface PriceHistory {
  cropId: number
  cropNameEn: string
  cropNameKn: string
  marketId: number
  marketNameEn: string
  marketNameKn: string
  days: number
  points: HistoryPoint[]
}

export interface RowError {
  line: number
  column: string | null
  code: string
}

export interface ImportResult {
  ok: boolean
  batchId: number | null
  rowsTotal: number
  rowsImported: number
  rowsDuplicate: number
  errors: RowError[]
  errorsTruncated: boolean
}

export interface ImportBatch {
  id: number
  sourceCode: string
  sourceName: string
  demo: boolean
  sourceReference: string
  fileName: string
  rowsTotal: number
  rowsImported: number
  rowsDuplicate: number
  uploadedByName: string
  createdAt: string
  pricesStillStored: number
}

// ---------- Phase 4: net-return calculator ----------

export interface VehiclePreset {
  code: 'PICKUP' | 'MINI_TRUCK' | 'TRUCK'
  capacityQuintal: number
  ratePerKm: number
}

export interface NetReturnDefaults {
  vehicles: VehiclePreset[]
  loadingPerQuintal: number
  marketFeePercent: number
  commissionPercent: number
  otherCostsPerTrip: number
  maxDistanceKm: number
  maxPriceAgeDays: number
  distanceMethod: 'OSRM_ROAD' | 'ESTIMATE'
  savedLat: number | null
  savedLng: number | null
}

export interface EstimateRequest {
  cropId: number
  quantityQuintal: number
  originLat: number
  originLng: number
  vehicleCapacityQuintal: number
  transportRatePerKm: number
  loadingPerQuintal: number
  marketFeePercent: number
  commissionPercent: number
  otherCostsPerTrip: number
  maxDistanceKm: number
  maxPriceAgeDays: number
}

/** All money in whole rupees. */
export interface MarketResult {
  marketId: number
  marketCode: string
  marketNameEn: string
  marketNameKn: string
  districtNameEn: string
  districtNameKn: string
  locationApproximate: boolean
  distanceKm: number
  priceDate: string
  priceDaysOld: number
  variety: string
  sourceCode: string
  demo: boolean
  minPrice: number
  modalPrice: number
  maxPrice: number
  trips: number
  grossValue: number
  transportCost: number
  loadingCost: number
  marketFee: number
  commission: number
  otherCosts: number
  totalCosts: number
  netReturn: number
  netPerQuintal: number
  netIfMinPrice: number
  netIfMaxPrice: number
  differenceVsNearest: number
}

export interface EstimateResponse {
  cropId: number
  cropNameEn: string
  cropNameKn: string
  quantityQuintal: number
  assumptions: EstimateRequest
  distanceMethod: 'OSRM_ROAD' | 'ESTIMATE'
  roadFactor: number
  osrmFailed: boolean
  today: string
  results: MarketResult[]
  skipped: { noPriceRecently: number; tooFar: number; noRoad: number }
  nearestMarketId: number | null
  anyDemo: boolean
}

// ---------- Phase 5: listings, offers, orders, transport ----------

export type QualityGrade = 'A' | 'B' | 'C' | 'UNGRADED'
export type VehicleType = 'PICKUP' | 'MINI_TRUCK' | 'TRUCK'

export interface CreateListingPayload {
  cropId: number
  variety?: string
  qualityGrade: QualityGrade
  quantityQuintal: number
  askingPrice?: number
  availableFrom: string
  village: string
  notes?: string
}

/** Quantities in quintal, prices in Rs per quintal. */
export interface Listing {
  id: number
  cropId: number
  cropNameEn: string
  cropNameKn: string
  variety: string | null
  qualityGrade: QualityGrade
  quantityQuintal: number
  remainingQuintal: number
  askingPrice: number | null
  availableFrom: string
  village: string
  districtNameEn: string
  districtNameKn: string
  notes: string | null
  status: 'OPEN' | 'SOLD' | 'WITHDRAWN'
  farmerName: string
  createdAt: string
  openOffers: number
  myOpenOfferId: number | null
}

export interface OfferTerms {
  pricePerQuintal: number
  quantityQuintal: number
  message?: string
}

export interface OfferEvent {
  actor: 'BUYER' | 'FARMER' | 'SYSTEM'
  action: 'OFFER' | 'COUNTER' | 'ACCEPT' | 'REJECT' | 'WITHDRAW' | 'CLOSE'
  pricePerQuintal: number | null
  quantityQuintal: number | null
  message: string | null
  createdAt: string
}

export interface Offer {
  id: number
  listingId: number
  cropNameEn: string
  cropNameKn: string
  variety: string | null
  qualityGrade: QualityGrade
  village: string
  districtNameEn: string
  districtNameKn: string
  listingRemaining: number
  askingPrice: number | null
  listingStatus: Listing['status']
  farmerName: string
  buyerName: string
  buyerBusiness: string | null
  pricePerQuintal: number
  quantityQuintal: number
  totalAmount: number
  lastActionBy: 'BUYER' | 'FARMER'
  status: 'OPEN' | 'ACCEPTED' | 'REJECTED' | 'WITHDRAWN' | 'CLOSED'
  myTurn: boolean
  orderId: number | null
  updatedAt: string
  events: OfferEvent[]
}

export interface TransportSummary {
  id: number
  status: 'OPEN' | 'ACCEPTED' | 'PICKED_UP' | 'DELIVERED' | 'CANCELLED'
  vehicleType: VehicleType
  trips: number
  distanceKm: number
  distanceMethod: 'OSRM_ROAD' | 'ESTIMATE'
  ratePerKm: number
  fare: number
  dropLabel: string
  transporterName: string | null
  transporterPhone: string | null
  vehicleRegistration: string | null
}

export interface Order {
  id: number
  listingId: number
  cropNameEn: string
  cropNameKn: string
  variety: string | null
  qualityGrade: QualityGrade
  quantityQuintal: number
  pricePerQuintal: number
  totalAmount: number
  status: 'CONFIRMED' | 'DELIVERED' | 'CANCELLED'
  cancelReason: string | null
  village: string
  districtNameEn: string
  districtNameKn: string
  counterpartRole: 'FARMER' | 'BUYER'
  counterpartName: string
  counterpartPhone: string
  counterpartBusiness: string | null
  createdAt: string
  transport: TransportSummary | null
}

export interface TransportRequestPayload {
  vehicleType: VehicleType
  ratePerKm: number
  dropMarketId?: number
  dropLat?: number
  dropLng?: number
  dropLabel?: string
}

export interface Vehicle {
  id: number
  vehicleType: VehicleType
  registrationNumber: string
  capacityQuintal: number
  active: boolean
}

/** Before accepting, contacts and exact points are null. */
export interface TransportJob {
  id: number
  orderId: number
  status: TransportSummary['status']
  cropNameEn: string
  cropNameKn: string
  quantityQuintal: number
  vehicleType: VehicleType
  trips: number
  distanceKm: number
  distanceMethod: 'OSRM_ROAD' | 'ESTIMATE'
  ratePerKm: number
  fare: number
  pickupLabel: string
  pickupDistrictEn: string
  pickupDistrictKn: string
  dropLabel: string
  createdAt: string
  pickupLat: number | null
  pickupLng: number | null
  dropLat: number | null
  dropLng: number | null
  farmerName: string | null
  farmerPhone: string | null
  buyerName: string | null
  buyerPhone: string | null
  vehicleRegistration: string | null
  directionsUrl: string | null
}

// ---------- Phase 6: forecasts, price checks, matching, assistant ----------

export type ForecastModel = 'NAIVE' | 'MOVING_AVERAGE' | 'LINEAR_TREND'

export interface ForecastDay {
  date: string
  price: number
  low: number
  high: number
}

export interface BacktestScore {
  model: ForecastModel
  mae: number
  mape: number
  tested: number
}

/** ok=false with reason NOT_ENOUGH_DATA when the market has too little history. */
export interface Forecast {
  cropId: number
  cropNameEn: string
  cropNameKn: string
  marketId: number
  marketNameEn: string
  marketNameKn: string
  today: string
  horizon: number
  demoDaysUsed: number
  realDaysUsed: number
  sources: string[]
  history: { date: string; price: number }[]
  ok: boolean
  reason?: 'NOT_ENOUGH_DATA'
  minPoints?: number
  pointsUsed?: number
  model?: ForecastModel
  lastObserved?: { date: string; price: number }
  daysSinceLastObservation?: number
  backtest?: BacktestScore[]
  forecast?: ForecastDay[]
}

export type AnomalyReason = 'FAR_FROM_MARKET_HISTORY' | 'BIG_JUMP_FROM_PREVIOUS' | 'FAR_FROM_OTHER_MARKETS'

export interface FlaggedPrice {
  priceId: number
  priceDate: string
  cropNameEn: string
  cropNameKn: string
  marketNameEn: string
  marketNameKn: string
  variety: string
  modalPrice: number
  sourceCode: string
  demo: boolean
  reasons: AnomalyReason[]
  zHistory: number | null
  zPeers: number | null
  jumpPercent: number | null
}

export interface AnomalyReport {
  days: number
  checked: number
  notChecked: number
  zLimit: number
  jumpLimitPercent: number
  flagged: FlaggedPrice[]
}

export interface MatchReason {
  code: 'CROP_YOU_BUY' | 'NEW_CROP_FOR_YOU' | 'NO_HISTORY' | 'DISTANCE' | 'OPEN_TO_OFFERS' | 'BELOW_MARKET' | 'ABOVE_MARKET' | 'NO_MARKET_PRICE' | 'ENOUGH_QUANTITY' | 'LESS_THAN_USUAL'
  points: number | null
  values: Record<string, number | boolean>
}

export interface Match {
  listingId: number
  cropNameEn: string
  cropNameKn: string
  variety: string | null
  qualityGrade: QualityGrade
  remainingQuintal: number
  askingPrice: number | null
  village: string
  districtNameEn: string
  districtNameKn: string
  farmerName: string
  score: number
  reasons: MatchReason[]
}

export interface MatchResponse {
  hasHistory: boolean
  locationKnown: boolean
  matches: Match[]
}

export type AssistantIntent = 'PRICE' | 'FORECAST' | 'WHERE_TO_SELL' | 'MY_ORDERS' | 'MY_OFFERS' | 'HELP'

export interface AssistantAnswer {
  intent: AssistantIntent
  crop?: { id: number; nameEn: string; nameKn: string }
  district?: { id: number; nameEn: string; nameKn: string }
  needCrop?: boolean
  noData?: boolean
  mlDown?: boolean
  prices?: PriceRow[]
  forecast?: Forecast
  orders?: { status: string; n: number }[]
  waitingForYou?: number | null
  role?: Role
}

export const api = {
  health: (signal?: AbortSignal) => apiRequest<HealthResponse>('GET', '/api/health', undefined, signal),
  districts: (signal?: AbortSignal) => apiRequest<District[]>('GET', '/api/districts', undefined, signal),
  login: (phone: string, password: string) => apiRequest<AuthResponse>('POST', '/api/auth/login', { phone, password }),
  register: (payload: RegisterPayload) => apiRequest<AuthResponse>('POST', '/api/auth/register', payload),
  me: (signal?: AbortSignal) => apiRequest<User>('GET', '/api/auth/me', undefined, signal),
  farmerProfile: (signal?: AbortSignal) => apiRequest<FarmerProfile>('GET', '/api/farmer/profile', undefined, signal),
  buyerProfile: (signal?: AbortSignal) => apiRequest<BuyerProfile>('GET', '/api/buyer/profile', undefined, signal),
  transportProfile: (signal?: AbortSignal) => apiRequest<TransportProfile>('GET', '/api/transport/profile', undefined, signal),
  adminSummary: (signal?: AbortSignal) => apiRequest<AdminSummary>('GET', '/api/admin/summary', undefined, signal),
  adminUsers: (status?: UserStatus, signal?: AbortSignal) =>
    apiRequest<User[]>('GET', `/api/admin/users${status ? `?status=${status}` : ''}`, undefined, signal),
  adminSetStatus: (id: number, status: UserStatus, note?: string) =>
    apiRequest<User>('PATCH', `/api/admin/users/${id}/status`, { status, note }),
  adminAuditLogs: (signal?: AbortSignal) => apiRequest<AuditEntry[]>('GET', '/api/admin/audit-logs', undefined, signal),
  // Phase 3
  crops: (signal?: AbortSignal) => apiRequest<Crop[]>('GET', '/api/crops', undefined, signal),
  markets: (signal?: AbortSignal) => apiRequest<Market[]>('GET', '/api/markets', undefined, signal),
  priceSources: (signal?: AbortSignal) => apiRequest<PriceSource[]>('GET', '/api/prices/sources', undefined, signal),
  latestPrices: (cropId: number, districtId?: number, signal?: AbortSignal) =>
    apiRequest<LatestPrices>('GET', `/api/prices/latest?cropId=${cropId}${districtId ? `&districtId=${districtId}` : ''}`, undefined, signal),
  priceHistory: (cropId: number, marketId: number, days: number, signal?: AbortSignal) =>
    apiRequest<PriceHistory>('GET', `/api/prices/history?cropId=${cropId}&marketId=${marketId}&days=${days}`, undefined, signal),
  adminImportPrices: (file: File, sourceCode: string, sourceReference: string) => {
    const form = new FormData()
    form.append('file', file)
    form.append('sourceCode', sourceCode)
    form.append('sourceReference', sourceReference)
    return apiRequest<ImportResult>('POST', '/api/admin/prices/import', form)
  },
  adminImportBatches: (signal?: AbortSignal) => apiRequest<ImportBatch[]>('GET', '/api/admin/prices/imports', undefined, signal),
  adminUndoImport: (id: number) => apiRequest<{ pricesRemoved: number }>('DELETE', `/api/admin/prices/imports/${id}`),
  // Phase 4
  netReturnDefaults: (signal?: AbortSignal) => apiRequest<NetReturnDefaults>('GET', '/api/net-return/defaults', undefined, signal),
  netReturnEstimate: (req: EstimateRequest) => apiRequest<EstimateResponse>('POST', '/api/net-return/estimate', req),
  saveFarmerLocation: (latitude: number, longitude: number) =>
    apiRequest<{ latitude: number; longitude: number }>('PUT', '/api/farmer/location', { latitude, longitude }),
  // Phase 5
  myListings: (signal?: AbortSignal) => apiRequest<Listing[]>('GET', '/api/farmer/listings', undefined, signal),
  createListing: (p: CreateListingPayload) => apiRequest<Listing>('POST', '/api/farmer/listings', p),
  withdrawListing: (id: number) => apiRequest<Listing>('POST', `/api/farmer/listings/${id}/withdraw`),
  browseListings: (cropId?: number, districtId?: number, signal?: AbortSignal) => {
    const q = new URLSearchParams()
    if (cropId) q.set('cropId', String(cropId))
    if (districtId) q.set('districtId', String(districtId))
    const qs = q.toString()
    return apiRequest<Listing[]>('GET', `/api/buyer/listings${qs ? `?${qs}` : ''}`, undefined, signal)
  },
  makeOffer: (listingId: number, terms: OfferTerms) => apiRequest<Offer>('POST', `/api/buyer/listings/${listingId}/offers`, terms),
  myOffers: (signal?: AbortSignal) => apiRequest<Offer[]>('GET', '/api/offers', undefined, signal),
  counterOffer: (id: number, terms: OfferTerms) => apiRequest<Offer>('POST', `/api/offers/${id}/counter`, terms),
  acceptOffer: (id: number) => apiRequest<Offer>('POST', `/api/offers/${id}/accept`),
  rejectOffer: (id: number) => apiRequest<Offer>('POST', `/api/offers/${id}/reject`),
  withdrawOffer: (id: number) => apiRequest<Offer>('POST', `/api/offers/${id}/withdraw`),
  myOrders: (signal?: AbortSignal) => apiRequest<Order[]>('GET', '/api/orders', undefined, signal),
  cancelOrder: (id: number, reason?: string) => apiRequest<Order>('POST', `/api/orders/${id}/cancel`, { reason }),
  orderDelivered: (id: number) => apiRequest<Order>('POST', `/api/orders/${id}/delivered`),
  requestTransport: (orderId: number, p: TransportRequestPayload) => apiRequest<Order>('POST', `/api/orders/${orderId}/transport`, p),
  cancelTransport: (id: number) => apiRequest<void>('POST', `/api/transport-requests/${id}/cancel`),
  myVehicles: (signal?: AbortSignal) => apiRequest<Vehicle[]>('GET', '/api/transport/vehicles', undefined, signal),
  addVehicle: (v: Omit<Vehicle, 'id' | 'active'>) => apiRequest<Vehicle>('POST', '/api/transport/vehicles', v),
  openTransportRequests: (signal?: AbortSignal) => apiRequest<TransportJob[]>('GET', '/api/transport/requests/open', undefined, signal),
  acceptTransport: (id: number, vehicleId: number) => apiRequest<TransportJob>('POST', `/api/transport/requests/${id}/accept`, { vehicleId }),
  myTransportJobs: (signal?: AbortSignal) => apiRequest<TransportJob[]>('GET', '/api/transport/jobs', undefined, signal),
  jobPickedUp: (id: number) => apiRequest<TransportJob>('POST', `/api/transport/jobs/${id}/picked-up`),
  jobDelivered: (id: number) => apiRequest<TransportJob>('POST', `/api/transport/jobs/${id}/delivered`),
  // Phase 6
  forecast: (cropId: number, marketId: number, horizon: number, signal?: AbortSignal) =>
    apiRequest<Forecast>('GET', `/api/forecast?cropId=${cropId}&marketId=${marketId}&horizon=${horizon}`, undefined, signal),
  adminAnomalies: (days: number, signal?: AbortSignal) => apiRequest<AnomalyReport>('GET', `/api/admin/anomalies?days=${days}`, undefined, signal),
  buyerMatches: (signal?: AbortSignal) => apiRequest<MatchResponse>('GET', '/api/buyer/matches', undefined, signal),
  assistantChat: (message: string) => apiRequest<AssistantAnswer>('POST', '/api/assistant/chat', { message }),
}

/** Where each role lands after logging in. */
export const DASHBOARD_PATH: Record<Role, string> = {
  FARMER: '/farmer',
  BUYER: '/buyer',
  TRANSPORTER: '/transport',
  ADMIN: '/admin',
}
